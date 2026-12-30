package com.nivak.player.ui.settings

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nivak.player.data.ytmusic.PoTokenUiState
import com.nivak.player.ui.theme.NivakSwitch
import com.nivak.player.ui.theme.NivakThemeTokens

data class PoTokenSettingsActions(
    val onEnabledChange: (Boolean) -> Unit = {},
    val onGenerateNow: () -> Unit = {},
    val onSaveManualToken: (poToken: String, visitorData: String) -> Unit = { _, _ -> },
    val onClearManualToken: () -> Unit = {}
)

private const val GOOGLE_YTM_LOGIN_URL =
    "https://accounts.google.com/ServiceLogin?ltmpl=music&service=youtube&passive=true&prompt=select_account&continue=https%3A%2F%2Fmusic.youtube.com%2F"

@Composable
fun PoTokenGeneratorSubPage(
    state: PoTokenUiState,
    actions: PoTokenSettingsActions,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit = {}
) {
    val tokens = NivakThemeTokens.colors
    val context = LocalContext.current
    var manualTokenInput by remember(state.manualPoToken) { mutableStateOf(state.manualPoToken) }
    var manualVisitorInput by remember(state.manualVisitorData) { mutableStateOf(state.manualVisitorData) }
    var showGoogleBrowser by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = tokens.textPrimary
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "PO Token",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 148.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Enable toggle
            item(key = "po_enable_toggle") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { actions.onEnabledChange(!state.enabled) }
                        .padding(vertical = 10.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Key,
                        contentDescription = null,
                        tint = tokens.accent,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Use PO Token",
                            style = MaterialTheme.typography.titleSmall,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = state.statusSummary(),
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textMuted
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    NivakSwitch(
                        checked = state.enabled,
                        onCheckedChange = actions.onEnabledChange
                    )
                }
            }

            // 1-Tap Generate PO Token button (auto-fills both PO Token & Visitor Data boxes)
            item(key = "po_generate_btn") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = actions.onGenerateNow,
                        enabled = !state.isGenerating,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        if (state.isGenerating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = tokens.onAccent
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Generating PO Token…", fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Generate PO Token", fontWeight = FontWeight.Bold)
                        }
                    }
                    if (!state.lastError.isNullOrBlank()) {
                        Text(
                            text = "Last error: ${state.lastError}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // Box button to open Google / YouTube Music website to obtain / copy PO Token
            item(key = "po_google_box") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(tokens.surfaceElevated)
                        .border(0.75.dp, tokens.divider, RoundedCornerShape(18.dp))
                        .clickable { showGoogleBrowser = true }
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = null,
                            tint = tokens.accent,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Get PO Token from Google",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = "Opens Google / YouTube Music so you can sign in, play any song, and copy or apply your PO Token & Visitor Data.",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textMuted
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = "Open",
                            tint = tokens.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Paste fields for PO Token & Visitor Data
            item(key = "po_fields") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = manualTokenInput,
                        onValueChange = { manualTokenInput = it },
                        label = { Text("PO Token") },
                        placeholder = { Text("Paste po_token here") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Key, null, modifier = Modifier.size(18.dp)) },
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = tokens.accent,
                            unfocusedBorderColor = tokens.divider,
                            focusedTextColor = tokens.textPrimary,
                            unfocusedTextColor = tokens.textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = manualVisitorInput,
                        onValueChange = { manualVisitorInput = it },
                        label = { Text("Visitor Data") },
                        placeholder = { Text("Paste visitor_data here") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = tokens.accent,
                            unfocusedBorderColor = tokens.divider,
                            focusedTextColor = tokens.textPrimary,
                            unfocusedTextColor = tokens.textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { actions.onSaveManualToken(manualTokenInput, manualVisitorInput) },
                            enabled = manualTokenInput.isNotBlank() || manualVisitorInput.isNotBlank(),
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent),
                            modifier = Modifier.weight(1.75f).height(54.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Save Token", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                manualTokenInput = ""
                                manualVisitorInput = ""
                                actions.onClearManualToken()
                            },
                            enabled = state.hasToken || manualTokenInput.isNotBlank() || manualVisitorInput.isNotBlank(),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.weight(1f).height(54.dp)
                        ) {
                            Text("Clear", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            if (state.hasToken) {
                item(key = "po_saved_preview") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(tokens.surfaceElevated)
                            .border(0.75.dp, tokens.divider, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = tokens.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Saved PO Token: ${state.tokenPreview}",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (state.visitorPreview.isNotBlank()) {
                                Text(
                                    text = "Visitor Data: ${state.visitorPreview}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showGoogleBrowser) {
        GooglePoTokenBrowserDialog(
            onOpenExternal = {
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(GOOGLE_YTM_LOGIN_URL))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            },
            onTokenCaptured = { capturedPo, capturedVisitor ->
                val nextPo = if (capturedPo.isNotBlank()) capturedPo else manualTokenInput
                val nextVd = if (capturedVisitor.isNotBlank()) capturedVisitor else manualVisitorInput
                manualTokenInput = nextPo
                manualVisitorInput = nextVd
                actions.onSaveManualToken(nextPo, nextVd)
                onShowMessage(if (capturedPo.isNotBlank()) "PO Token captured & saved" else "Visitor Data applied")
                showGoogleBrowser = false
            },
            onCopyMessage = onShowMessage,
            onDismiss = { showGoogleBrowser = false }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
private fun GooglePoTokenBrowserDialog(
    onOpenExternal: () -> Unit,
    onTokenCaptured: (poToken: String, visitorData: String) -> Unit,
    onCopyMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = NivakThemeTokens.colors
    val clipboard = LocalClipboardManager.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var capturedToken by remember { mutableStateOf("") }
    var capturedVisitor by remember { mutableStateOf("") }
    var playerRequestsSeen by remember { mutableStateOf(0) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                webViewRef?.stopLoading()
                webViewRef?.destroy()
            }
            webViewRef = null
        }
    }

    val hookJs = remember {
        """
        (function() {
          function decodeBody(raw) {
            try {
              if (!raw) return '';
              if (typeof raw === 'string') return raw;
              if (raw instanceof ArrayBuffer || ArrayBuffer.isView(raw)) {
                return new TextDecoder().decode(raw);
              }
            } catch (_) {}
            return '';
          }
          function inspectText(txt, url) {
            try {
              if (url && url.indexOf('youtubei/v1/player') >= 0 && window.NivakPoCapture) {
                window.NivakPoCapture.onPlayerRequest();
              }
              if (!txt || txt.indexOf('{') < 0) return;
              const obj = JSON.parse(txt);
              if (!obj || typeof obj !== 'object') return;
              const po = (obj.serviceIntegrityDimensions && obj.serviceIntegrityDimensions.poToken)
                || obj.poToken
                || '';
              const vd = (obj.context && obj.context.client && obj.context.client.visitorData) || '';
              if (po && window.NivakPoCapture) {
                window.NivakPoCapture.onCaptured(String(po), vd ? String(vd) : '');
              } else if (vd && window.NivakPoCapture) {
                window.NivakPoCapture.onVisitor(String(vd));
              }
            } catch (_) {}
          }
          if (!window.__nivakPoHooked) {
            window.__nivakPoHooked = true;
            const origFetch = window.fetch;
            if (origFetch) {
              window.fetch = function(input, init) {
                try {
                  const url = typeof input === 'string' ? input : (input && input.url) || '';
                  if (init && init.body) {
                    const txt = decodeBody(init.body);
                    if (txt) inspectText(txt, url);
                  } else if (typeof Request !== 'undefined' && input instanceof Request && input.method === 'POST') {
                    input.clone().text().then(function(txt) {
                      inspectText(txt, url);
                    }).catch(function(){});
                  }
                } catch (_) {}
                return origFetch.apply(this, arguments);
              };
            }
            const origOpen = XMLHttpRequest.prototype.open;
            XMLHttpRequest.prototype.open = function(method, url) {
              this.__nivakUrl = url ? String(url) : '';
              return origOpen.apply(this, arguments);
            };
            const origSend = XMLHttpRequest.prototype.send;
            XMLHttpRequest.prototype.send = function(body) {
              try {
                const txt = decodeBody(body);
                if (txt) inspectText(txt, this.__nivakUrl || '');
              } catch (_) {}
              return origSend.apply(this, arguments);
            };
          }
          try {
            if (window.ytcfg && window.ytcfg.get) {
              const vd = window.ytcfg.get('VISITOR_DATA');
              if (vd && window.NivakPoCapture) window.NivakPoCapture.onVisitor(String(vd));
            }
          } catch (_) {}
        })();
        """.trimIndent()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(tokens.background)
                .statusBarsPadding()
                .navigationBarsPadding(),
            color = tokens.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Close", tint = tokens.textPrimary)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Google · YouTube Music",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = "Sign in & play any song to generate PO Token",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onOpenExternal) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, "Open in browser", tint = tokens.textPrimary)
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            val cm = CookieManager.getInstance()
                            cm.setAcceptCookie(true)
                            WebView(ctx).apply {
                                clearCache(true)
                                clearHistory()
                                cm.setAcceptThirdPartyCookies(this, true)
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.mediaPlaybackRequiresUserGesture = false
                                webChromeClient = WebChromeClient()
                                addJavascriptInterface(
                                    object {
                                        @JavascriptInterface
                                        fun onCaptured(po: String?, vd: String?) {
                                            val cleanPo = po?.trim().orEmpty()
                                            val cleanVd = vd?.trim().orEmpty()
                                            mainHandler.post {
                                                if (cleanPo.isNotBlank()) capturedToken = cleanPo
                                                if (cleanVd.isNotBlank()) capturedVisitor = cleanVd
                                            }
                                        }

                                        @JavascriptInterface
                                        fun onVisitor(vd: String?) {
                                            val cleanVd = vd?.trim().orEmpty()
                                            if (cleanVd.isNotBlank()) {
                                                mainHandler.post {
                                                    if (capturedVisitor.isBlank()) capturedVisitor = cleanVd
                                                }
                                            }
                                        }

                                        @JavascriptInterface
                                        fun onPlayerRequest() {
                                            mainHandler.post {
                                                playerRequestsSeen++
                                            }
                                        }
                                    },
                                    "NivakPoCapture"
                                )
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = false
                                    override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                        super.onPageStarted(view, url, favicon)
                                        view?.evaluateJavascript(hookJs, null)
                                    }
                                    override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                        super.doUpdateVisitedHistory(view, url, isReload)
                                        view?.evaluateJavascript(hookJs, null)
                                    }
                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        super.onPageFinished(view, url)
                                        view?.evaluateJavascript(hookJs, null)
                                    }
                                }
                                cm.removeAllCookies {
                                    cm.flush()
                                    post { loadUrl(GOOGLE_YTM_LOGIN_URL) }
                                }
                                webViewRef = this
                            }
                        }
                    )
                }

                // Bottom bar displaying captured token so user can Copy or Apply immediately
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(tokens.surfaceElevated)
                        .border(0.75.dp, tokens.divider)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (capturedToken.isNotBlank() || capturedVisitor.isNotBlank()) {
                        Text(
                            text = when {
                                capturedToken.isNotBlank() -> "PO Token ready: ${capturedToken.take(18)}…"
                                playerRequestsSeen > 0 -> "Visitor Data captured ($playerRequestsSeen player call${if (playerRequestsSeen == 1) "" else "s"} — YouTube didn't require a PO Token for this play yet)"
                                else -> "Visitor Data ready — tap play on any song above to capture PO Token"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = tokens.accent
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (capturedToken.isNotBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(capturedToken))
                                        onCopyMessage("Copied PO Token")
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier.weight(1f).height(40.dp)
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Copy Token", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            } else if (capturedVisitor.isNotBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(capturedVisitor))
                                        onCopyMessage("Copied Visitor Data")
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier.weight(1f).height(40.dp)
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Copy Visitor", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Button(
                                onClick = { onTokenCaptured(capturedToken, capturedVisitor) },
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent),
                                modifier = Modifier.weight(1.6f).height(52.dp)
                            ) {
                                Text(
                                    text = if (capturedToken.isNotBlank()) "Apply & Save" else "Apply Visitor",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "Sign in with Google above and tap play on any song — the generated PO Token & Visitor Data will appear here to copy or apply.",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textMuted
                        )
                    }
                }
            }
        }
    }
}
