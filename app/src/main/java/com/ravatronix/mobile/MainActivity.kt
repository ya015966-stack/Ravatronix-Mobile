package com.ravatronix.mobile

import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.CompositionLocalProvider
import com.ravatronix.mobile.auth.AuthSession
import com.ravatronix.mobile.auth.SessionStore
import com.ravatronix.mobile.auth.SupabaseAuthClient
import com.ravatronix.mobile.camera.CameraGatewayClient
import com.ravatronix.mobile.recording.LocalMp4Recorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.WebSocket
import java.util.concurrent.atomic.AtomicReference

private val RavaBurgundy = Color(0xFF8F2946)
private val RavaBackground = Color(0xFF101014)
private val RavaSurface = Color(0xFF1B1A20)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { RavatronixApp() }
    }
}

@Composable
private fun RavatronixApp() {
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var deviceUid by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("برای شروع وارد حساب خود شوید.") }
    var session by remember { mutableStateOf<AuthSession?>(null) }
    var socket by remember { mutableStateOf<WebSocket?>(null) }
    var connected by remember { mutableStateOf(false) }
    var connecting by remember { mutableStateOf(false) }
    var frameBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    val recorderRef = remember { AtomicReference<LocalMp4Recorder?>(null) }
    val sessionStore = remember { SessionStore() }
    val scope = rememberCoroutineScope()
    val activity = LocalContext.current as ComponentActivity

    DisposableEffect(Unit) {
        onDispose {
            socket?.close(1000, "صفحه بسته شد")
            runCatching { recorderRef.getAndSet(null)?.close() }
            sessionStore.clear()
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = RavaBurgundy,
            background = RavaBackground,
            surface = RavaSurface
        )
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(modifier = Modifier.fillMaxSize(), color = RavaBackground) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "راواترونیکس",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text("نمای زنده دوربین ربات", color = Color.LightGray)
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = RavaSurface)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    modifier = Modifier.size(9.dp),
                                    shape = RoundedCornerShape(50),
                                    color = if (connected) Color(0xFF48C78E) else Color(0xFFE0A84B)
                                ) {}
                                Text(
                                    text = when {
                                        connected -> " متصل به دوربین"
                                        connecting -> " در حال اتصال..."
                                        else -> " قطع است"
                                    },
                                    color = Color.LightGray
                                )
                            }
                            if (frameBitmap != null) {
                                Image(
                                    bitmap = frameBitmap!!.asImageBitmap(),
                                    contentDescription = "تصویر زنده دوربین راواترونیکس",
                                    modifier = Modifier.fillMaxWidth().height(220.dp),
                                    contentScale = ContentScale.Fit
                                )
                            } else {
                                Surface(
                                    modifier = Modifier.fillMaxWidth().height(180.dp),
                                    color = Color(0xFF09090C),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text("تصویر دوربین هنوز دریافت نشده است", color = Color.Gray)
                                    }
                                }
                            }
                            Button(
                                onClick = {
                                    socket?.close(1000, "درخواست قطع اتصال")
                                    socket = null
                                    connected = false
                                    connecting = false
                                    frameBitmap = null
                                    recorderRef.getAndSet(null)?.let { active -> scope.launch(Dispatchers.IO) { runCatching { active.stop() } } }
                                    isRecording = false
                                    message = "اتصال دوربین قطع شد."
                                },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = socket != null
                            ) { Text("قطع اتصال دوربین") }
                        }
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = RavaSurface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("ورود به حساب", fontWeight = FontWeight.SemiBold)
                            OutlinedTextField(
                                value = email,
                                onValueChange = { email = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("ایمیل") },
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("رمز عبور") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true
                            )
                            Button(
                                onClick = {
                                    scope.launch {
                                        message = "در حال ورود امن..."
                                        val result = runCatching {
                                            withContext(Dispatchers.IO) {
                                                SupabaseAuthClient(
                                                    BuildConfig.SUPABASE_URL,
                                                    BuildConfig.SUPABASE_ANON_KEY
                                                ).signIn(email.trim(), password)
                                            }
                                        }
                                        result.onSuccess {
                                            sessionStore.save(it)
                                            session = it
                                            password = ""
                                            message = "ورود موفق بود. شناسه دستگاه را وارد کنید."
                                        }.onFailure {
                                            message = it.message ?: "ورود ناموفق بود."
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = email.isNotBlank() && password.isNotBlank() && session == null
                            ) { Text("ورود امن") }

                            OutlinedTextField(
                                value = deviceUid,
                                onValueChange = { deviceUid = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("شناسه دستگاه") },
                                singleLine = true
                            )
                            Button(
                                onClick = {
                                    val signedInSession = session
                                    if (signedInSession == null) {
                                        message = "ابتدا وارد حساب شوید."
                                    } else {
                                        connecting = true
                                        message = "در حال بررسی اعتبار نشست و برقراری ارتباط امن..."
                                        scope.launch {
                                            val freshSessionResult = runCatching {
                                                withContext(Dispatchers.IO) {
                                                    val now = System.currentTimeMillis() / 1000L
                                                    if (com.ravatronix.mobile.auth.SessionFreshnessPolicy.shouldRefresh(
                                                            signedInSession,
                                                            nowEpochSeconds = now
                                                        )
                                                    ) {
                                                        SupabaseAuthClient(
                                                            BuildConfig.SUPABASE_URL,
                                                            BuildConfig.SUPABASE_ANON_KEY
                                                        ).refresh(signedInSession.refreshToken)
                                                    } else {
                                                        signedInSession
                                                    }
                                                }
                                            }
                                            freshSessionResult.onSuccess { activeSession ->
                                                if (session != signedInSession) {
                                                    connecting = false
                                                    return@onSuccess
                                                }
                                                if (activeSession != signedInSession) {
                                                    sessionStore.save(activeSession)
                                                    session = activeSession
                                                }
                                                val gateway = CameraGatewayClient(BuildConfig.GATEWAY_BASE_URL)
                                                socket = gateway.connect(
                                                    deviceUid.trim(),
                                                    activeSession.accessToken,
                                                    object : CameraGatewayClient.Listener {
                                                        override fun onConnected() {
                                                            activity.runOnUiThread {
                                                                connected = true
                                                                connecting = false
                                                                message = "ارتباط برقرار شد؛ منتظر تصویر هستیم."
                                                            }
                                                        }

                                                        override fun onJpegFrame(frame: ByteArray) {
                                                            val bitmap = BitmapFactory.decodeByteArray(frame, 0, frame.size)
                                                            if (bitmap != null) {
                                                                val activeRecorder = recorderRef.get()
                                                                if (activeRecorder != null) {
                                                                    runCatching { activeRecorder.writeFrame(bitmap, System.nanoTime()) }
                                                                        .onFailure { error ->
                                                                            if (recorderRef.compareAndSet(activeRecorder, null)) {
                                                                                scope.launch(Dispatchers.IO) { runCatching { activeRecorder.stop() } }
                                                                                activity.runOnUiThread {
                                                                                    isRecording = false
                                                                                    message = "ضبط متوقف شد: ${error.message ?: "خطای رمزگذاری"}"
                                                                                }
                                                                            }
                                                                        }
                                                                }
                                                                activity.runOnUiThread { frameBitmap = bitmap }
                                                            }
                                                        }

                                                        override fun onClosed() {
                                                            recorderRef.getAndSet(null)?.let { active -> scope.launch(Dispatchers.IO) { runCatching { active.stop() } } }
                                                            activity.runOnUiThread {
                                                                isRecording = false
                                                                connected = false
                                                                connecting = false
                                                                message = "ارتباط دوربین بسته شد."
                                                            }
                                                        }

                                                        override fun onFailure(messageText: String) {
                                                            recorderRef.getAndSet(null)?.let { active -> scope.launch(Dispatchers.IO) { runCatching { active.stop() } } }
                                                            activity.runOnUiThread {
                                                                isRecording = false
                                                                connected = false
                                                                connecting = false
                                                                message = messageText
                                                            }
                                                        }
                                                    }
                                                )
                                            }.onFailure { error ->
                                                connecting = false
                                                message = error.message ?: "تمدید نشست انجام نشد؛ اتصال دوربین برقرار نشد."
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = session != null && deviceUid.isNotBlank() && !connecting && !connected
                            ) { Text("اتصال به دوربین") }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        val currentFrame = frameBitmap
                                        if (currentFrame == null) {
                                            message = "ابتدا منتظر دریافت تصویر دوربین بمانید."
                                        } else {
                                            scope.launch {
                                                message = "در حال آماده‌سازی ضبط..."
                                                runCatching {
                                                    withContext(Dispatchers.IO) {
                                                        LocalMp4Recorder(
                                                            activity,
                                                            currentFrame.width,
                                                            currentFrame.height
                                                        ).start()
                                                    }
                                                }.onSuccess { recorder ->
                                                    recorderRef.set(recorder)
                                                    isRecording = true
                                                    message = "ضبط ویدئو روی حافظه گوشی آغاز شد."
                                                }.onFailure { error ->
                                                    message = error.message ?: "شروع ضبط ممکن نشد."
                                                }
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    enabled = connected && !isRecording && frameBitmap != null
                                ) { Text("شروع ضبط") }

                                Button(
                                    onClick = {
                                        val active = recorderRef.getAndSet(null)
                                        scope.launch {
                                            val savedUri = withContext(Dispatchers.IO) {
                                                runCatching { active?.stop() }.getOrNull()
                                            }
                                            isRecording = false
                                            message = if (savedUri != null) {
                                                "ویدئو در حافظه گوشی ذخیره شد."
                                            } else {
                                                "ضبط متوقف شد."
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    enabled = isRecording
                                ) { Text("پایان ضبط") }
                            }

                            if (isRecording) {
                                Text("● در حال ضبط و ذخیره محلی", color = Color(0xFF48C78E))
                            }

                            if (session != null) {
                                Button(
                                    onClick = {
                                        socket?.close(1000, "خروج از حساب")
                                        socket = null
                                        connected = false
                                        recorderRef.getAndSet(null)?.let { active -> scope.launch(Dispatchers.IO) { runCatching { active.stop() } } }
                                        isRecording = false
                                        sessionStore.clear()
                                        session = null
                                        frameBitmap = null
                                        message = "از حساب خارج شدید."
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("خروج از حساب") }
                            }
                            Text(message, color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = "ضبط ویدئو فقط روی همین گوشی ذخیره خواهد شد.",
                        modifier = Modifier.fillMaxWidth(),
                        color = Color.Gray,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}
