package com.ravatronix.mobile.camera

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ravatronix.mobile.BuildConfig
import com.ravatronix.mobile.auth.SessionStore
import com.ravatronix.mobile.auth.SupabaseAuthClient
import com.ravatronix.mobile.recording.LocalMp4Recorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.WebSocket
import java.util.concurrent.atomic.AtomicBoolean

data class CameraUiState(
    val connectionStatus: ConnectionStatus = ConnectionStatus.DISCONNECTED,
    val statusMessage: String = "برای شروع وارد حساب شوید.",
    val isAuthenticated: Boolean = false,
    val isRecording: Boolean = false,
    val latestFrame: Bitmap? = null
)

enum class ConnectionStatus { DISCONNECTED, CONNECTING, CONNECTED, ERROR }

class CameraViewModel(application: Application) : AndroidViewModel(application) {
    private val auth = SupabaseAuthClient(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_ANON_KEY)
    private val sessions = SessionStore()
    private val gateway = CameraGatewayClient(BuildConfig.GATEWAY_BASE_URL)
    private val recorder = LocalMp4Recorder(application)
    private var socket: WebSocket? = null
    private val recordRequested = AtomicBoolean(false)
    private var recorderStarted = false

    private val mutableState = MutableStateFlow(CameraUiState())
    val state: StateFlow<CameraUiState> = mutableState.asStateFlow()

    fun signIn(email: String, password: String) {
        mutableState.value = mutableState.value.copy(statusMessage = "در حال ورود امن...")
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val session = auth.signIn(email.trim(), password)
                sessions.save(session)
                mutableState.value = mutableState.value.copy(
                    isAuthenticated = true,
                    statusMessage = "ورود موفق بود. شناسه دستگاه را وارد کنید."
                )
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(
                    statusMessage = error.message ?: "ورود انجام نشد."
                )
            }
        }
    }

    fun connect(deviceUid: String) {
        val session = sessions.current()
        if (session == null) {
            mutableState.value = mutableState.value.copy(statusMessage = "ابتدا وارد حساب شوید.")
            return
        }
        if (deviceUid.isBlank()) {
            mutableState.value = mutableState.value.copy(statusMessage = "شناسه دستگاه را وارد کنید.")
            return
        }
        disconnect()
        mutableState.value = mutableState.value.copy(
            connectionStatus = ConnectionStatus.CONNECTING,
            statusMessage = "در حال اتصال به دوربین..."
        )
        try {
            socket = gateway.connect(deviceUid.trim(), session.accessToken, object : CameraGatewayClient.Listener {
                override fun onConnected() {
                    mutableState.value = mutableState.value.copy(
                        connectionStatus = ConnectionStatus.CONNECTED,
                        statusMessage = "اتصال دوربین برقرار شد."
                    )
                }
                override fun onJpegFrame(frame: ByteArray) {
                    val bitmap = BitmapFactory.decodeByteArray(frame, 0, frame.size) ?: return
                    mutableState.value = mutableState.value.copy(latestFrame = bitmap)
                    if (recordRequested.get()) {
                        try {
                            if (!recorderStarted) {
                                recorder.start(bitmap.width, bitmap.height)
                                recorderStarted = true
                            }
                            recorder.offerFrame(bitmap, System.nanoTime() / 1_000L)
                        } catch (error: Exception) {
                            recordRequested.set(false)
                            recorderStarted = false
                            recorder.cancel()
                            mutableState.value = mutableState.value.copy(
                                isRecording = false,
                                statusMessage = error.message ?: "ضبط ویدئو شروع نشد."
                            )
                        }
                    }
                }
                override fun onClosed() {
                    mutableState.value = mutableState.value.copy(
                        connectionStatus = ConnectionStatus.DISCONNECTED,
                        statusMessage = "ارتباط دوربین بسته شد."
                    )
                }
                override fun onFailure(message: String) {
                    mutableState.value = mutableState.value.copy(
                        connectionStatus = ConnectionStatus.ERROR,
                        statusMessage = message
                    )
                }
            })
        } catch (error: Exception) {
            mutableState.value = mutableState.value.copy(
                connectionStatus = ConnectionStatus.ERROR,
                statusMessage = error.message ?: "اتصال برقرار نشد."
            )
        }
    }

    fun toggleRecording() {
        if (recordRequested.get()) {
            recordRequested.set(false)
            if (recorderStarted) {
                try {
                    val uri = recorder.stop()
                    mutableState.value = mutableState.value.copy(
                        isRecording = false,
                        statusMessage = if (uri != null) "ویدئو در حافظه گوشی ذخیره شد." else "فایلی برای ذخیره وجود نداشت."
                    )
                } catch (error: Exception) {
                    recorder.cancel()
                    mutableState.value = mutableState.value.copy(
                        isRecording = false,
                        statusMessage = error.message ?: "ذخیره ویدئو ناموفق بود."
                    )
                } finally {
                    recorderStarted = false
                }
            } else {
                mutableState.value = mutableState.value.copy(
                    isRecording = false,
                    statusMessage = "هنوز فریمی از دوربین دریافت نشده است."
                )
            }
        } else if (mutableState.value.connectionStatus == ConnectionStatus.CONNECTED) {
            recordRequested.set(true)
            mutableState.value = mutableState.value.copy(
                isRecording = true,
                statusMessage = "ضبط محلی فعال شد؛ منتظر فریم دوربین..."
            )
        } else {
            mutableState.value = mutableState.value.copy(statusMessage = "ابتدا به دوربین متصل شوید.")
        }
    }

    fun disconnect() {
        recordRequested.set(false)
        if (recorderStarted) {
            recorder.cancel()
            recorderStarted = false
        }
        socket?.close(1000, "User disconnected")
        socket = null
        mutableState.value = mutableState.value.copy(
            connectionStatus = ConnectionStatus.DISCONNECTED,
            isRecording = false
        )
    }

    override fun onCleared() {
        disconnect()
        super.onCleared()
    }
}
