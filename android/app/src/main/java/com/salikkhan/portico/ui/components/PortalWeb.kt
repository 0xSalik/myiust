package com.salikkhan.portico.ui.components

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.salikkhan.portico.AppModel
import com.salikkhan.portico.data.PortalSession
import com.salikkhan.portico.ui.theme.Stage
import com.salikkhan.portico.data.StoredCookie
import com.salikkhan.portico.data.WebCookieBridge
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope

@Composable
fun PortalPageDialog(
    model: AppModel,
    title: String,
    path: String,
    destructive: Boolean = false,
    onDismiss: () -> Unit,
) {
    var cookies by remember { mutableStateOf<List<StoredCookie>?>(null) }
    LaunchedEffect(path) {
        cookies = model.portalCookies()
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            if (cookies == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                val url = if (path.startsWith("http")) path else PortalSession.PORTAL_BASE_URL + path.removePrefix("/")
                PortalWebScreen(
                    title = title,
                    initialUrl = url,
                    model = model,
                    cookies = cookies.orEmpty(),
                    freshSession = false,
                    destructive = destructive,
                    onClose = onDismiss,
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PortalWebScreen(
    title: String,
    initialUrl: String,
    model: AppModel,
    cookies: List<StoredCookie>,
    freshSession: Boolean,
    destructive: Boolean,
    onClose: () -> Unit,
    onCookiesAvailable: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentOnCookies = rememberUpdatedState(onCookiesAvailable)
    var webView by remember { mutableStateOf<WebView?>(null) }
    var currentUrl by remember { mutableStateOf(initialUrl) }
    var loading by remember { mutableStateOf(true) }
    var progress by remember { mutableIntStateOf(0) }
    var pageError by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = webView?.canGoBack() == true) {
        webView?.goBack()
    }
    BackHandler(enabled = webView?.canGoBack() != true) {
        onClose()
    }

    DisposableEffect(Unit) {
        onDispose {
            webView?.stopLoading()
            webView?.destroy()
            webView = null
            WebCookieBridge(context).clearTransientCookies()
        }
    }

    Scaffold(
        topBar = {
            androidx.compose.material3.TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Filled.Close, contentDescription = "Close portal page")
                    }
                },
                actions = {
                    TextButton(onClick = onClose) { Text("Done") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (destructive) {
                Box(Modifier.padding(horizontal = Stage.space.gutter, vertical = Stage.space.sm)) {
                    StageCard {
                        StageMessage(
                            title = "Official page · read-only",
                            body = "Portico will not click, submit, or confirm anything on this page. If you choose to submit a destructive request, do it deliberately on the portal page.",
                            tone = StageTone.Bad,
                            icon = Icons.Filled.Warning,
                        )
                    }
                }
            } else {
                Box(Modifier.padding(horizontal = Stage.space.gutter, vertical = Stage.space.sm)) {
                    StageCard {
                        StageMessage(
                            title = "Official portal page",
                            body = "You are using the portal's own page. Portico does not fill in or submit this form.",
                            tone = StageTone.Warn,
                            icon = Icons.Filled.Warning,
                        )
                    }
                }
            }

            val loginPage = currentUrl.contains("/Account/Login", ignoreCase = true) ||
                currentUrl.contains("/login", ignoreCase = true)
            if (loginPage) {
                Box(Modifier.padding(horizontal = Stage.space.gutter)) {
                    StageCard {
                        StageMessage(
                            title = "Portal sign-in required",
                            body = "Sign in on this official page. Your password goes to the portal, not to Portico. After the portal grants a session, return to the native app.",
                            tone = StageTone.Warn,
                            icon = Icons.Filled.Warning,
                        )
                    }
                }
            }

            if (loading) {
                LinearProgressIndicator(
                    progress = { if (progress == 0) 0.08f else progress / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                )
            }
            Box(Modifier.weight(1f)) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { webContext ->
                        WebView(webContext).apply {
                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    super.onPageStarted(view, url, favicon)
                                    if (url != null) currentUrl = url
                                    loading = true
                                    pageError = null
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    loading = false
                                    if (url != null) currentUrl = url
                                    CookieManager.getInstance().flush()
                                    if (url != null) currentOnCookies.value?.invoke(url)
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): Boolean {
                                    val target = request?.url ?: return false
                                    val scheme = target.scheme?.lowercase()
                                    if (scheme == "http" || scheme == "https") return false
                                    runCatching {
                                        webContext.startActivity(Intent(Intent.ACTION_VIEW, target))
                                    }
                                    return true
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?,
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        loading = false
                                        pageError = "The portal page could not be loaded. Check your connection and try again."
                                    }
                                }

                                override fun onReceivedSslError(
                                    view: WebView?,
                                    handler: SslErrorHandler?,
                                    error: android.net.http.SslError?,
                                ) {
                                    // Never bypass a certificate error.
                                    handler?.cancel()
                                }
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    progress = newProgress
                                }
                            }
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                databaseEnabled = true
                                loadsImagesAutomatically = true
                                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                allowFileAccess = false
                                allowContentAccess = false
                                setSupportMultipleWindows(false)
                                javaScriptCanOpenWindowsAutomatically = false
                                userAgentString = PortalSession.USER_AGENT
                                useWideViewPort = true
                                loadWithOverviewMode = true
                                builtInZoomControls = true
                                displayZoomControls = false
                                mediaPlaybackRequiresUserGesture = true
                                cacheMode = WebSettings.LOAD_DEFAULT
                            }
                            val manager = CookieManager.getInstance()
                            manager.setAcceptCookie(true)
                            manager.setAcceptThirdPartyCookies(this, true)
                            var started = false
                            fun startLoad() {
                                if (started) return
                                started = true
                                loadUrl(initialUrl)
                            }
                            if (freshSession) {
                                manager.removeAllCookies {
                                    manager.flush()
                                    post { startLoad() }
                                }
                            } else {
                                WebCookieBridge(webContext).install(cookies)
                                startLoad()
                            }
                            webView = this
                        }
                    },
                )
                pageError?.let { error ->
                    Surface(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        color = MaterialTheme.colorScheme.surface,
                    ) {
                        Column(
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(error, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(12.dp))
                            androidx.compose.material3.Button(
                                onClick = {
                                    pageError = null
                                    webView?.reload()
                                },
                            ) { Text("Reload") }
                        }
                    }
                }
            }
            Text(
                "This page is the university portal. The app keeps a signed-in session but does not read or store the page's contents here.",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
