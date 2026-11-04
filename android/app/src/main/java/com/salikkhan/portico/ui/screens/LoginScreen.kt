package com.salikkhan.portico.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.salikkhan.portico.AppModel
import com.salikkhan.portico.data.CookieJar
import com.salikkhan.portico.data.LoginChallenge
import com.salikkhan.portico.ui.components.NoticeCard
import com.salikkhan.portico.ui.components.PortalWebScreen
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(model: AppModel) {
    LaunchedEffect(Unit) { model.prepareLogin() }

    var registration by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var captcha by remember { mutableStateOf("") }
    var remember by remember { mutableStateOf(false) }
    var passwordVisible by remember { mutableStateOf(false) }
    var showWebSignIn by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val challenge = model.loginChallenge

    LaunchedEffect(model.rememberedRegistration, model.hasRememberedCredentials) {
        if (model.hasRememberedCredentials) {
            registration = model.rememberedRegistration
            password = model.rememberedPassword
            remember = true
        }
    }
    LaunchedEffect(model.loginChallengeGeneration) {
        captcha = ""
    }

    if (showWebSignIn) {
        WebSignInScreen(model = model, onClose = { showWebSignIn = false })
        return
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(22.dp))
                Box(
                    modifier = Modifier
                        .size(78.dp)
                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(24.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.School,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(42.dp),
                    )
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    "Portico",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-1).sp,
                )
                Text(
                    "Your IUST student portal, with fewer detours.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(26.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Text(
                            "Sign in",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Use your university registration number and portal password.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(18.dp))

                        OutlinedTextField(
                            value = registration,
                            onValueChange = { registration = it.filter { char -> !char.isWhitespace() } },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Registration number") },
                            leadingIcon = { Icon(Icons.Filled.Badge, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Characters,
                                keyboardType = KeyboardType.Ascii,
                                imeAction = ImeAction.Next,
                            ),
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Password") },
                            leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                            trailingIcon = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(
                                        if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                    )
                                }
                            },
                            singleLine = true,
                            visualTransformation = if (passwordVisible) VisualTransformation.None
                            else PasswordVisualTransformation(),
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done,
                            ),
                        )

                        Spacer(Modifier.height(18.dp))
                        Text(
                            "Portal image code",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(8.dp))
                        LoginCaptchaCard(
                            challenge = challenge,
                            isLoading = model.isLoadingChallenge,
                            onRefresh = { scope.launch { model.refreshLoginChallenge() } },
                        )
                        Spacer(Modifier.height(10.dp))
                        CaptchaInputForLogin(
                            value = captcha,
                            onValueChange = { captcha = it },
                            onDone = {
                                if (!model.isLoadingLogin && !model.isLoadingChallenge) {
                                    scope.launch {
                                        val accepted = model.signIn(registration, password, captcha, remember)
                                        if (!accepted) captcha = ""
                                    }
                                }
                            },
                            enabled = !model.isLoadingLogin && !model.isLoadingChallenge,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = remember,
                                onCheckedChange = { remember = it },
                            )
                            Column {
                                Text(
                                    "Remember on this device",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    "Stores your registration number and password in Android Keystore encryption.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        challenge?.takeIf { it.hasBrowserVerification }?.let {
                            Spacer(Modifier.height(8.dp))
                            NoticeCard(
                                icon = Icons.Filled.Lock,
                                title = "Browser check may be required",
                                message = "The portal includes Google reCAPTCHA. If it refuses the image code, use the portal sign-in page so the browser check can run.",
                            )
                        }

                        model.loginError?.let { error ->
                            Spacer(Modifier.height(12.dp))
                            Text(
                                error,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }

                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = {
                                scope.launch {
                                    val accepted = model.signIn(registration, password, captcha, remember)
                                    if (!accepted) captcha = ""
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            enabled = !model.isLoadingLogin && !model.isLoadingChallenge &&
                                challenge != null && captcha.isNotEmpty(),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            if (model.isLoadingLogin) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(if (model.isLoadingLogin) "Signing in…" else "Sign in")
                        }
                        Spacer(Modifier.height(4.dp))
                        TextButton(
                            onClick = { showWebSignIn = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Use the official portal sign-in page")
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))
                Text(
                    "Captchas are for humans only. Portico never reads, solves, stores, or reuses the code. Your password goes directly to the university portal over HTTPS.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun LoginCaptchaCard(
    challenge: LoginChallenge?,
    isLoading: Boolean,
    onRefresh: () -> Unit,
) {
    val bitmap = remember(challenge) {
        challenge?.let {
            runCatching {
                BitmapFactory.decodeByteArray(it.captchaImageData, 0, it.captchaImageData.size)?.asImageBitmap()
            }.getOrNull()
        }
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(108.dp),
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
        ),
    ) {
        Box(contentAlignment = Alignment.Center) {
            when {
                bitmap != null -> Image(
                    bitmap = bitmap,
                    contentDescription = "Portal captcha image",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                        .padding(6.dp),
                    contentScale = ContentScale.Fit,
                )
                isLoading -> CircularProgressIndicator()
                else -> Text(
                    "Portal image unavailable",
                    color = Color(0xFF444444),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            IconButton(
                onClick = onRefresh,
                modifier = Modifier.align(Alignment.BottomEnd),
                enabled = !isLoading,
            ) {
                Icon(
                    Icons.Filled.Refresh,
                    contentDescription = "Get a new portal image code",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            if (isLoading) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp),
                )
            }
        }
    }
}

@Composable
private fun CaptchaInputForLogin(
    value: String,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit,
    enabled: Boolean,
) {
    com.salikkhan.portico.ui.components.CaptchaCodeField(
        value = value,
        onValueChange = onValueChange,
        onDone = onDone,
        enabled = enabled,
    )
}

@Composable
private fun WebSignInScreen(model: AppModel, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var adopting by remember { mutableStateOf(false) }
    PortalWebScreen(
        title = "Portal sign-in",
        initialUrl = model.portalLoginURL,
        model = model,
        cookies = emptyList(),
        freshSession = true,
        destructive = false,
        onClose = onClose,
        onCookiesAvailable = { url ->
            val loginPage = url.contains("/Account/Login", ignoreCase = true) ||
                url.contains("/login", ignoreCase = true)
            if (!loginPage && !adopting) {
                val cookies = model.currentWebCookies()
                if (CookieJar(cookies.toMutableList()).hasAuthCookie) {
                    adopting = true
                    scope.launch {
                        model.signInWithWebCookies(cookies)
                        adopting = false
                    }
                }
            }
        },
    )
}
