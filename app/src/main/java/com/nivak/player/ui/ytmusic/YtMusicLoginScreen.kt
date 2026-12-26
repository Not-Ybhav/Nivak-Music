package com.nivak.player.ui.ytmusic

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.nivak.player.data.ytmusic.YtMusicAuthStore
import com.nivak.player.data.ytmusic.YtMusicSession
import com.nivak.player.ui.theme.NivakThemeTokens
import org.json.JSONObject

private const val MUSIC_ORIGIN = "https://music.youtube.com"
private const val LOGIN_URL =
    "https://accounts.google.com/ServiceLogin?ltmpl=music&service=youtube&prompt=select_account&continue=https%3A%2F%2Fmusic.youtube.com%2F"

/**
 * Optional Google / YouTube Music sign-in screen adapted directly from BitChord's `YtMusicLoginScreen`.
 * Uses the real Google login page so 2FA and passkeys work natively.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YtMusicLoginScreen(
    onCaptured: (YtMusicSession) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = NivakThemeTokens.colors
    var webView by remember { mutableStateOf<WebView?>(null) }
    var pageOnMusic by remember { mutableStateOf(false) }
    var hintText by remember { mutableStateOf("Sign in with Google, then tap Save Account once YouTube Music loads.") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(tokens.iconCircleBg)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = tokens.textPrimary, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("YouTube Music Sign In", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                Text(hintText, style = MaterialTheme.typography.labelSmall, color = tokens.textMuted, maxLines = 2)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = {
                    val view = webView
                    val cookies = CookieManager.getInstance().getCookie(MUSIC_ORIGIN).orEmpty()
                    if (view == null || !YtMusicAuthStore.hasApiSid(cookies)) {
                        hintText = "Finish signing in on music.youtube.com first, then tap Save."
                        return@Button
                    }
                    CookieManager.getInstance().flush()
                    view.evaluateJavascript(YTCFG_PROBE) { raw ->
                        val cfg = runCatching { JSONObject(raw ?: "{}") }.getOrNull()
                        val loggedIn = cfg?.optString("loggedIn") == "true"
                        if (!loggedIn) {
                            hintText = "Page isn't signed in yet — complete login and tap Save."
                            return@evaluateJavascript
                        }
                        val pageId = cfg.optString("pageId").takeIf { it.isNotBlank() && it != "null" }
                        val rawSync = cfg.optString("dataSyncId").takeIf { it.isNotBlank() && it != "null" }
                        val dataSyncId = pageId ?: rawSync?.substringBefore("||")?.takeIf { it.isNotBlank() }
                        onCaptured(
                            YtMusicSession(
                                cookie = cookies,
                                dataSyncId = dataSyncId,
                                pageId = pageId,
                                authUser = cfg.optString("authUser").takeIf { it.isNotBlank() && it != "null" },
                                visitorData = cfg.optString("visitorData").takeIf { it.isNotBlank() && it != "null" },
                                clientVersion = cfg.optString("clientVersion").takeIf { it.isNotBlank() && it != "null" }
                                    ?: "1.20250101.01.00"
                            )
                        )
                    }
                },
                enabled = pageOnMusic,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.primaryButtonBg,
                    contentColor = tokens.primaryButtonFg
                )
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Save")
            }
        }

        AndroidView(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            factory = { ctx ->
                CookieManager.getInstance().setAcceptCookie(true)
                WebView(ctx).apply {
                    clearCache(true)
                    clearHistory()
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webChromeClient = WebChromeClient()
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            val onMusic = url?.startsWith(MUSIC_ORIGIN) == true
                            pageOnMusic = onMusic
                            if (onMusic) {
                                hintText = "Ready! Tap Save to sync your Liked Songs, Playlists & Home feed."
                            }
                        }
                    }
                    webView = this
                    loadUrl(LOGIN_URL)
                }
            }
        )
    }
}

private const val YTCFG_PROBE = """
(function () {
  try {
    if (!window.ytcfg || !window.ytcfg.get) return null;
    var get = function (key) {
      var v = window.ytcfg.get(key);
      return (v === undefined || v === null || v === '') ? null : String(v);
    };
    return {
      loggedIn: String(!!window.ytcfg.get('LOGGED_IN')),
      pageId: get('DELEGATED_SESSION_ID'),
      dataSyncId: get('DATASYNC_ID'),
      authUser: get('SESSION_INDEX'),
      visitorData: get('VISITOR_DATA'),
      clientVersion: get('INNERTUBE_CLIENT_VERSION')
    };
  } catch (e) {
    return null;
  }
})()
"""
