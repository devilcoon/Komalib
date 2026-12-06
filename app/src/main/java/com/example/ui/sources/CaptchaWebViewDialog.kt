package com.example.ui.sources

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.network.CaptchaChallenge
import com.example.data.network.WebViewChallengeMode
import kotlinx.coroutines.delay

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaptchaWebViewDialog(
    challenge: CaptchaChallenge,
    onSolved: () -> Unit,
    onCancel: () -> Unit
) {
    var progress by remember { mutableIntStateOf(0) }

    // Poll for __guard_trust (or any watchCookieName) every 250ms, max 30 seconds
    LaunchedEffect(challenge) {
        val cookieName = challenge.watchCookieName
        if (challenge.mode == WebViewChallengeMode.GUARD_COOKIE && !cookieName.isNullOrBlank()) {
            val deadlineMs = System.currentTimeMillis() + 30_000L
            val cm = runCatching { CookieManager.getInstance() }.getOrNull()
            while (System.currentTimeMillis() < deadlineMs) {
                val rawCookies = cm?.getCookie(challenge.url).orEmpty()
                val hasCookie = rawCookies.split(';').any { part ->
                    val trimmed = part.trim()
                    trimmed.startsWith("$cookieName=") && trimmed.length > cookieName.length + 1
                }
                if (hasCookie) {
                    runCatching { cm?.flush() }
                    onSolved()
                    return@LaunchedEffect
                }
                delay(250L)
            }
            onCancel()
        }
    }

    val subtitleText = when (challenge.mode) {
        WebViewChallengeMode.GUARD_COOKIE -> "Ожидание проверки браузера…"
        WebViewChallengeMode.LOGIN_OR_BROWSE -> "Выполните вход или проверку и нажмите «Готово»"
        WebViewChallengeMode.CAPTCHA_MANUAL -> stringResource(R.string.captcha_subtitle)
    }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = stringResource(R.string.captcha_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onCancel) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.btn_cancel)
                            )
                        }
                    },
                    actions = {
                        Button(
                            onClick = {
                                runCatching { CookieManager.getInstance().flush() }
                                onSolved()
                            },
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Text(stringResource(R.string.captcha_done))
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            val cm = CookieManager.getInstance()
                            cm.setAcceptCookie(true)
                            cm.setAcceptThirdPartyCookies(this, true)

                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.userAgentString = challenge.userAgent

                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    cm.flush()
                                }
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    progress = newProgress
                                }
                            }
                            loadUrl(challenge.url)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
