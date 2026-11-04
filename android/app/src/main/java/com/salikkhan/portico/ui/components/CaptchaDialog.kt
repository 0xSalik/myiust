package com.salikkhan.portico.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.salikkhan.portico.AppModel
import com.salikkhan.portico.data.CaptchaChallenge
import kotlinx.coroutines.launch

@Composable
fun CaptchaDialog(model: AppModel) {
    val challenge = model.captchaChallenge
    if (!model.captchaSheetPresented && challenge == null) return

    var code by remember(challenge?.id) { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val busy = model.isLoadingChallenge || model.isSubmittingCaptcha

    Dialog(
        onDismissRequest = {
            if (!busy) model.cancelCaptcha()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                challenge?.purpose?.title?.let { "Enter the $it code" } ?: "Portal code",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                challenge?.contextLabel ?: "The portal requires a human-solved image code.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = { if (!busy) model.cancelCaptcha() },
                            enabled = !busy,
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Close")
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    if (challenge == null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            if (model.isLoadingChallenge) {
                                CircularProgressIndicator()
                                Spacer(Modifier.height(12.dp))
                                Text("Requesting a fresh portal code…", style = MaterialTheme.typography.bodySmall)
                            } else {
                                Text(
                                    model.captchaError ?: "The code could not be loaded. Close this dialog and try again.",
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { model.cancelCaptcha() }) { Text("Close") }
                        }
                        return@Surface
                    }

                    CaptchaImageView(challenge, model.isLoadingChallenge)
                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "A human must read and enter this code. Portico never stores or reuses it.",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(
                            onClick = { scope.launch { model.refreshCaptcha() } },
                            enabled = !busy,
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("New code")
                        }
                    }

                    model.captchaError?.let { error ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    CaptchaCodeField(
                        value = code,
                        onValueChange = { code = it },
                        onDone = {
                            if (!busy && code.isNotEmpty()) scope.launch { model.submitCaptcha(code) }
                        },
                        enabled = !busy,
                    )

                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = { model.cancelCaptcha() },
                            enabled = !busy,
                        ) { Text("Cancel") }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { scope.launch { model.submitCaptcha(code) } },
                            enabled = !busy && code.isNotEmpty(),
                        ) {
                            if (model.isSubmittingCaptcha) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(if (model.isSubmittingCaptcha) "Checking…" else "Continue")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CaptchaImageView(challenge: CaptchaChallenge, refreshing: Boolean) {
    val bitmap = remember(challenge.id) {
        runCatching {
            BitmapFactory.decodeByteArray(challenge.imageData, 0, challenge.imageData.size)?.asImageBitmap()
        }.getOrNull()
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(112.dp),
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
        ),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "Portal captcha image",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(108.dp)
                        .padding(6.dp),
                    contentScale = ContentScale.Fit,
                )
            } else {
                Text(
                    "Portal image unavailable. Tap New code.",
                    modifier = Modifier.padding(16.dp),
                    color = Color(0xFF444444),
                    textAlign = TextAlign.Center,
                )
            }
            if (refreshing) {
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
