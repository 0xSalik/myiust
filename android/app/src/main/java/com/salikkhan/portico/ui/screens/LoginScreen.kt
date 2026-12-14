package com.salikkhan.portico.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.salikkhan.portico.AppModel
import com.salikkhan.portico.data.CookieJar
import com.salikkhan.portico.data.LoginChallenge
import com.salikkhan.portico.ui.components.CaptchaCodeField
import com.salikkhan.portico.ui.components.HiddenLoginTokenWebView
import com.salikkhan.portico.ui.components.LoginTokenHarvester
import com.salikkhan.portico.ui.components.PortalWebScreen
import com.salikkhan.portico.ui.components.StageButton
import com.salikkhan.portico.ui.components.StageCard
import com.salikkhan.portico.ui.components.StageMessage
import com.salikkhan.portico.ui.components.StageQuietButton
import com.salikkhan.portico.ui.components.StageTone
import com.salikkhan.portico.ui.theme.Stage
import kotlinx.coroutines.launch

/**
 * Sign in. The portal's own image stays untouched; the code is typed on the
 * regular keyboard locked to ASCII so keyboard language or autocorrect
 * cannot change it. Right before posting, a hidden web view runs the
 * portal page's own invisible Google check and supplies its token; the
 * password and image code never enter that page.
 */
@Composable
fun LoginScreen(model: AppModel) {
    var registration by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var captcha by remember { mutableStateOf("") }
    var remember by remember { mutableStateOf(false) }
    var passwordVisible by remember { mutableStateOf(false) }
    var showWebSignIn by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val challenge = model.loginChallenge
    val tokenHarvester = remember { LoginTokenHarvester() }
    val tokenContext = LocalContext.current
    // Wire the browser-check provider before prepareLogin runs, so the
    // challenge load can harvest its token before fetching the code image.
    DisposableEffect(Unit) {
        model.loginBrowserTokenProvider = {
            tokenHarvester.fetchToken(
                tokenContext,
                model.portalCookies(),
                model.portalLoginURL,
            )
        }
        onDispose {
            model.loginBrowserTokenProvider = null
            tokenHarvester.destroy()
        }
    }
    LaunchedEffect(Unit) { model.prepareLogin() }

    LaunchedEffect(model.rememberedRegistration, model.hasRememberedCredentials) {
        if (model.hasRememberedCredentials) {
            registration = model.rememberedRegistration
            password = model.rememberedPassword
            remember = true
        }
    }
    LaunchedEffect(model.loginChallengeGeneration) { captcha = "" }

    if (showWebSignIn) {
        WebSignInScreen(model = model, onClose = { showWebSignIn = false })
        return
    }

    Box(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = Stage.space.gutter,
                vertical = Stage.space.xxl,
            ),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Spacer(Modifier.height(Stage.space.lg))

            // One mark, one wordmark, one line of explanation.
            StageCard {
                Row(
                    Modifier.padding(Stage.space.row),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    com.salikkhan.portico.ui.components.StageIconTile(
                        icon = Icons.Filled.Lock,
                        tone = StageTone.Accent,
                        size = 40,
                    )
                    Spacer(Modifier.width(Stage.space.md))
                    Column {
                        Text("MyIUST", style = Stage.type.headline, color = Stage.colors.textStrong)
                        Text(
                            "Your IUST student portal, with fewer detours.",
                            style = Stage.type.caption,
                            color = Stage.colors.text,
                        )
                    }
                }
            }

            Spacer(Modifier.height(Stage.space.lg))

            StageCard {
                Column(Modifier.padding(Stage.space.row)) {
                    Text("Sign in", style = Stage.type.title, color = Stage.colors.textStrong)
                    Spacer(Modifier.height(Stage.space.xxs))
                    Text(
                        "Use your university registration number and portal password.",
                        style = Stage.type.caption,
                        color = Stage.colors.text,
                    )
                    Spacer(Modifier.height(Stage.space.lg))

                    StageField(
                        value = registration,
                        onChange = { value -> registration = value.filter { !it.isWhitespace() } },
                        label = "Registration number",
                        icon = Icons.Filled.Badge,
                        keyboard = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Characters,
                            keyboardType = KeyboardType.Ascii,
                            imeAction = ImeAction.Next,
                        ),
                    )
                    Spacer(Modifier.height(Stage.space.md))

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Password", style = Stage.type.label) },
                        leadingIcon = {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = Stage.colors.icon)
                        },
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                    tint = Stage.colors.icon,
                                )
                            }
                        },
                        singleLine = true,
                        shape = Stage.shape.md,
                        visualTransformation = if (passwordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                    )

                    Spacer(Modifier.height(Stage.space.lg))
                    Text("Portal image code", style = Stage.type.label, color = Stage.colors.text)
                    Spacer(Modifier.height(Stage.space.sm))

                    val bitmap = remember(challenge) {
                        challenge?.let {
                            runCatching {
                                BitmapFactory.decodeByteArray(
                                    it.captchaImageData, 0, it.captchaImageData.size,
                                )?.asImageBitmap()
                            }.getOrNull()
                        }
                    }
                    StageCard {
                        Box(Modifier.fillMaxWidth().height(104.dp)) {
                            when {
                                bitmap != null -> Image(
                                    bitmap = bitmap!!,
                                    contentDescription = "Portal captcha image",
                                    modifier = Modifier.fillMaxWidth().height(100.dp).padding(Stage.space.sm),
                                )
                                model.isLoadingChallenge -> CircularProgressIndicator(
                                    modifier = Modifier.align(Alignment.Center).size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = Stage.colors.accent,
                                )
                                else -> Text(
                                    "Portal image unavailable",
                                    style = Stage.type.caption,
                                    color = Stage.colors.text,
                                    modifier = Modifier.align(Alignment.Center),
                                )
                            }
                            IconButton(
                                onClick = { scope.launch { model.refreshLoginChallenge() } },
                                modifier = Modifier.align(Alignment.BottomEnd),
                                enabled = !model.isLoadingChallenge,
                            ) {
                                Icon(
                                    Icons.Filled.Refresh,
                                    contentDescription = "Get a new portal image code",
                                    tint = Stage.colors.accent,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(Stage.space.md))
                    CaptchaCodeField(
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

                    Spacer(Modifier.height(Stage.space.md))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = remember,
                            onCheckedChange = { remember = it },
                        )
                        Spacer(Modifier.width(Stage.space.sm))
                        Column {
                            Text(
                                "Stay signed in on this device",
                                style = Stage.type.body,
                                color = Stage.colors.textStrong,
                            )
                            Text(
                                "Keeps the portal session active and saves your sign-in details encrypted.",
                                style = Stage.type.caption,
                                color = Stage.colors.text,
                            )
                        }
                    }

                    if (challenge?.hasBrowserVerification == true) {
                        Spacer(Modifier.height(Stage.space.md))
                        StageMessage(
                            title = "Browser check included",
                            body = "The portal includes an invisible Google check. MyIUST runs that check in the portal page inside this app right before signing in; your password is not entered there. If sign-in keeps failing, the official portal page below is the other reliable path.",
                            tone = StageTone.Warn,
                            icon = Icons.Filled.Lock,
                        )
                    }

                    model.loginError?.let { error ->
                        Spacer(Modifier.height(Stage.space.md))
                        StageMessage(
                            title = "Sign-in did not succeed",
                            body = error,
                            tone = StageTone.Bad,
                        )
                    }

                    Spacer(Modifier.height(Stage.space.lg))
                    StageButton(
                        text = if (model.isLoadingLogin) "Signing in…" else "Sign in",
                        busy = model.isLoadingLogin,
                        enabled = !model.isLoadingLogin && !model.isLoadingChallenge &&
                            challenge != null && captcha.isNotEmpty(),
                        onClick = {
                            scope.launch {
                                val accepted = model.signIn(registration, password, captcha, remember)
                                if (!accepted) captcha = ""
                            }
                        },
                    )
                    Spacer(Modifier.height(Stage.space.sm))
                    StageQuietButton(
                        text = "Use the official portal sign-in page",
                        onClick = { showWebSignIn = true },
                    )
                }
            }

            Spacer(Modifier.height(Stage.space.lg))
            Text(
                "Captchas are for humans only. MyIUST never reads, solves, stores, or reuses the code. Your password goes directly to the university portal over HTTPS.",
                style = Stage.type.caption,
                color = Stage.colors.textFaint,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = Stage.space.md),
            )
        }

        // Runs the portal page's own invisible Google check at sign-in
        // time, seeded with the native session cookies. Only the token
        // that script generates leaves this web view; credentials and the
        // image code stay in the native fields above.
        HiddenLoginTokenWebView(
            harvester = tokenHarvester,
            modifier = Modifier.size(1.dp).align(Alignment.TopStart),
        )
    }
}

@Composable
private fun StageField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    keyboard: KeyboardOptions,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label, style = Stage.type.label) },
        leadingIcon = { Icon(icon, contentDescription = null, tint = Stage.colors.icon) },
        singleLine = true,
        shape = Stage.shape.md,
        keyboardOptions = keyboard,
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
