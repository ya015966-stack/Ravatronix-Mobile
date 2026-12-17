package com.ravatronix.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalLayoutDirection
import com.ravatronix.mobile.auth.SessionStore
import com.ravatronix.mobile.auth.SupabaseAuthClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val RavaBurgundy = Color(0xFF8F2946)
private val RavaBackground = Color(0xFF101014)
private val RavaSurface = Color(0xFF1B1A20)

class MainActivity : ComponentActivity() {
    private val sessionStore = SessionStore()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            RavatronixApp { email, password, onResult ->
                lifecycleScope.launch {
                    try {
                        val session = withContext(Dispatchers.IO) {
                            SupabaseAuthClient(
                                projectUrl = BuildConfig.SUPABASE_URL,
                                anonKey = BuildConfig.SUPABASE_ANON_KEY
                            ).signIn(email, password)
                        }
                        sessionStore.save(session)
                        onResult("ورود موفق بود. نشست تا زمان اعتبار در حافظه برنامه نگهداری می‌شود.")
                    } catch (error: Exception) {
                        onResult(error.message ?: "ورود انجام نشد؛ دوباره تلاش کنید.")
                    }
                }
            }
        }
    }
}

@Composable
private fun RavatronixApp(
    onSignIn: (String, String, (String) -> Unit) -> Unit
) {
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var deviceUid by rememberSaveable { mutableStateOf("") }
    var isSigningIn by rememberSaveable { mutableStateOf(false) }
    var message by rememberSaveable {
        mutableStateOf("برای شروع، با حساب خود وارد شوید.")
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = RavaBurgundy,
            background = RavaBackground,
            surface = RavaSurface
        )
    ) {
        CompositionLocalProvider(
            LocalLayoutDirection provides LayoutDirection.Rtl
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = RavaBackground
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "راواترونیکس",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "نمای زنده دوربین ربات",
                            color = Color.LightGray,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = RavaSurface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("وضعیت اتصال", fontWeight = FontWeight.SemiBold)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.size(9.dp),
                                    shape = RoundedCornerShape(50),
                                    color = Color(0xFFE0A84B)
                                ) {}
                                Text("هنوز به دوربین وصل نشده", color = Color.LightGray)
                            }
                            Text(
                                text = "پس از ورود، اتصال امن به دوربین فعال می‌شود.",
                                color = Color.Gray,
                                style = MaterialTheme.typography.bodySmall
                            )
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
                                singleLine = true,
                                enabled = !isSigningIn
                            )
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("رمز عبور") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                enabled = !isSigningIn
                            )
                            OutlinedTextField(
                                value = deviceUid,
                                onValueChange = { deviceUid = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("شناسه دستگاه") },
                                singleLine = true,
                                enabled = !isSigningIn
                            )
                            Button(
                                onClick = {
                                    isSigningIn = true
                                    message = "در حال بررسی اطلاعات ورود..."
                                    onSignIn(email.trim(), password) { result ->
                                        message = result
                                        isSigningIn = false
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = email.isNotBlank() &&
                                    password.isNotBlank() &&
                                    !isSigningIn
                            ) {
                                Text(if (isSigningIn) "در حال ورود..." else "ورود امن")
                            }
                            Text(
                                text = message,
                                color = Color.LightGray,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = "ضبط ویدئو فقط روی همین گوشی ذخیره می‌شود.",
                        modifier = Modifier.fillMaxWidth(),
                        color = Color.Gray,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}
