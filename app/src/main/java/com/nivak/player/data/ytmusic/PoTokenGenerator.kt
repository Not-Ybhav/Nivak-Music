package com.nivak.player.data.ytmusic

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.nivak.player.util.AppLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

data class PoTokenBundle(
    val poToken: String,
    val visitorData: String,
    val source: String = "manual",
    val generatedAtMs: Long = 0L,
    val expiresAtMs: Long = 0L
) {
    fun isValid(nowMs: Long = System.currentTimeMillis()): Boolean = poToken.isNotBlank()
}

data class PoTokenUiState(
    val enabled: Boolean = false,
    val isGenerating: Boolean = false,
    val manualPoToken: String = "",
    val manualVisitorData: String = "",
    val tokenPreview: String = "",
    val visitorPreview: String = "",
    val updatedAtMs: Long = 0L,
    val lastError: String? = null
) {
    val hasToken: Boolean get() = manualPoToken.isNotBlank()

    fun statusSummary(): String = when {
        isGenerating -> "Generating PO Token…"
        !enabled -> "Off"
        hasToken -> "Active · Token saved"
        !lastError.isNullOrBlank() -> "Error · tap to retry or paste manually"
        else -> "Enabled · Tap Generate PO Token below"
    }
}

/**
 * PO Token generator & store modeled after ArchiveTune / BgUtils.
 *
 * - 1-tap generation via `youtube.com`'s own first-party `/api/jnn/v1/Create` + `/api/jnn/v1/GenerateIT`
 *   endpoints inside a temporary WebView (auto-fills both `PO Token` and `Visitor Data` fields).
 * - Also supports Google/YouTube Music web sign-in capture and manual paste (including ArchiveTune export blocks).
 */
@Singleton
class PoTokenGenerator @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    private val generationMutex = Mutex()
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _uiState = MutableStateFlow(loadUiStateFromPrefs())
    val uiState: StateFlow<PoTokenUiState> = _uiState.asStateFlow()

    val isEnabled: Boolean get() = _uiState.value.enabled && _uiState.value.hasToken

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        _uiState.update { it.copy(enabled = enabled, lastError = if (!enabled) null else it.lastError) }
        AppLogger.log(TAG, "PO Token ${if (enabled) "enabled" else "disabled"}")
    }

    fun saveManualToken(poToken: String, visitorData: String) {
        var cleanToken = poToken.trim()
        var cleanVisitor = visitorData.trim()
        if (cleanToken.contains("*PO TOKEN*", ignoreCase = true) || cleanToken.contains("*VISITOR DATA*", ignoreCase = true)) {
            Regex("""\*PO TOKEN\*\s*=\s*([^\r\n]*)""", RegexOption.IGNORE_CASE).find(cleanToken)?.let { m ->
                cleanToken = m.groupValues[1].trim()
            } ?: run { cleanToken = "" }
            if (cleanVisitor.isBlank()) {
                Regex("""\*VISITOR DATA\*\s*=\s*([^\r\n]*)""", RegexOption.IGNORE_CASE).find(poToken)?.let { m ->
                    cleanVisitor = m.groupValues[1].trim()
                }
            }
        }
        val now = System.currentTimeMillis()
        val nextEnabled = if (cleanToken.isNotBlank()) true else _uiState.value.enabled
        prefs.edit()
            .putBoolean(KEY_ENABLED, nextEnabled)
            .putString(KEY_MANUAL_TOKEN, cleanToken)
            .putString(KEY_MANUAL_VISITOR, cleanVisitor)
            .putLong(KEY_UPDATED_AT_MS, if (cleanToken.isNotBlank()) now else 0L)
            .remove(KEY_LAST_ERROR)
            .apply()
        _uiState.update {
            it.copy(
                enabled = nextEnabled,
                manualPoToken = cleanToken,
                manualVisitorData = cleanVisitor,
                tokenPreview = maskToken(cleanToken),
                visitorPreview = maskToken(cleanVisitor),
                updatedAtMs = if (cleanToken.isNotBlank()) now else 0L,
                lastError = null
            )
        }
        AppLogger.log(
            TAG,
            if (cleanToken.isNotBlank()) "Saved PO Token (${maskToken(cleanToken)})"
            else "Saved Visitor Data (${maskToken(cleanVisitor)})"
        )
    }

    fun clearToken() {
        prefs.edit()
            .putBoolean(KEY_ENABLED, false)
            .remove(KEY_MANUAL_TOKEN)
            .remove(KEY_MANUAL_VISITOR)
            .remove(KEY_UPDATED_AT_MS)
            .remove(KEY_LAST_ERROR)
            .apply()
        _uiState.update {
            PoTokenUiState(enabled = false)
        }
        AppLogger.log(TAG, "Cleared PO Token")
    }

    fun getCachedBundle(): PoTokenBundle? {
        val state = _uiState.value
        if (!state.enabled) return null
        val token = state.manualPoToken.trim()
        if (token.isBlank()) return null
        return PoTokenBundle(
            poToken = token,
            visitorData = state.manualVisitorData.trim(),
            source = "manual",
            generatedAtMs = state.updatedAtMs
        )
    }

    suspend fun generateWithWebView(
        visitorDataProvider: suspend () -> String?
    ): Result<PoTokenBundle> = generationMutex.withLock {
        _uiState.update { it.copy(isGenerating = true, lastError = null) }
        try {
            val visitorData = visitorDataProvider()?.trim().orEmpty()
            if (visitorData.isBlank()) {
                val msg = "Could not obtain Visitor Data from YouTube"
                recordError(msg)
                return@withLock Result.failure(IllegalStateException(msg))
            }
            AppLogger.log(TAG, "Starting 1-tap PO Token generation (visitor=${maskToken(visitorData)})")
            val minted = withTimeoutOrNull(20_000L) {
                mintViaYouTubeWebView(visitorData)
            }
            if (minted == null) {
                val msg = "Timed out while generating PO Token"
                recordError(msg)
                return@withLock Result.failure(IllegalStateException(msg))
            }
            if (minted.isFailure) {
                val msg = minted.exceptionOrNull()?.message ?: "PO Token generation failed"
                recordError(msg)
                return@withLock Result.failure(minted.exceptionOrNull() ?: IllegalStateException(msg))
            }
            val token = minted.getOrNull()?.trim().orEmpty()
            if (token.isBlank()) {
                val msg = "BotGuard returned an empty PO Token"
                recordError(msg)
                return@withLock Result.failure(IllegalStateException(msg))
            }
            saveManualToken(token, visitorData)
            AppLogger.log(TAG, "Generated & saved PO Token (${maskToken(token)})")
            Result.success(
                PoTokenBundle(
                    poToken = token,
                    visitorData = visitorData,
                    source = "webview",
                    generatedAtMs = System.currentTimeMillis()
                )
            )
        } catch (e: Throwable) {
            val msg = e.message ?: e.javaClass.simpleName
            recordError(msg)
            Result.failure(e)
        } finally {
            _uiState.update { if (it.isGenerating) it.copy(isGenerating = false) else it }
        }
    }

    private fun recordError(message: String) {
        prefs.edit().putString(KEY_LAST_ERROR, message).apply()
        _uiState.update { it.copy(isGenerating = false, lastError = message) }
        AppLogger.error(TAG, message)
    }

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    private suspend fun mintViaYouTubeWebView(visitorData: String): Result<String> =
        withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine { cont ->
                val done = AtomicBoolean(false)
                var webView: WebView? = null

                fun finish(result: Result<String>) {
                    if (!done.compareAndSet(false, true)) return
                    mainHandler.post {
                        runCatching {
                            webView?.stopLoading()
                            webView?.removeJavascriptInterface(JS_BRIDGE)
                            webView?.destroy()
                        }
                        webView = null
                        if (cont.isActive) cont.resume(result)
                    }
                }

                cont.invokeOnCancellation {
                    mainHandler.post {
                        runCatching {
                            webView?.stopLoading()
                            webView?.removeJavascriptInterface(JS_BRIDGE)
                            webView?.destroy()
                        }
                        webView = null
                    }
                }

                try {
                    val wv = WebView(context).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.loadsImagesAutomatically = false
                        settings.blockNetworkImage = true
                        settings.userAgentString = WEB_USER_AGENT
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean = true
                        }
                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun onToken(token: String?) {
                                    val clean = token?.trim().orEmpty()
                                    if (clean.isNotBlank()) finish(Result.success(clean))
                                    else finish(Result.failure(IllegalStateException("Empty PO Token returned")))
                                }

                                @JavascriptInterface
                                fun onError(msg: String?) {
                                    finish(Result.failure(IllegalStateException(msg?.takeIf { it.isNotBlank() } ?: "PO Token generation error")))
                                }
                            },
                            JS_BRIDGE
                        )
                    }
                    webView = wv

                    val safeVisitor = JSONObject.quote(visitorData)
                    val html = """
                        <!doctype html>
                        <html>
                        <head><meta charset="utf-8"></head>
                        <body>
                        <script>
                        (async function() {
                          try {
                            const visitorData = $safeVisitor;
                            const PUBLIC_WAA_KEY = 'O43z0dpjhgX20SCx4KAo';

                            // Step 1: Fetch BotGuard challenge from YouTube's first-party endpoint
                            let scriptUrl = '';
                            let program = '';
                            let globalName = 'botguard';
                            let requestKey = PUBLIC_WAA_KEY;

                            const createResp = await fetch('https://www.youtube.com/api/jnn/v1/Create', {
                              method: 'POST',
                              headers: { 'Content-Type': 'application/json+protobuf' },
                              body: JSON.stringify([PUBLIC_WAA_KEY])
                            });
                            if (createResp.ok) {
                              const arr = await createResp.json();
                              if (Array.isArray(arr)) {
                                if (Array.isArray(arr[1])) {
                                  const raw = String(arr[1][4] || arr[1][1] || '');
                                  if (raw) scriptUrl = raw.startsWith('//') ? 'https:' + raw : raw;
                                }
                                if (typeof arr[2] === 'string' && arr[2].length > 20) program = arr[2];
                                if (typeof arr[3] === 'string' && arr[3]) globalName = arr[3];
                                if (typeof arr[4] === 'string' && arr[4]) requestKey = arr[4];
                              }
                            }

                            if (!scriptUrl || !program) {
                              const attResp = await fetch('https://www.youtube.com/youtubei/v1/att/get?prettyPrint=false', {
                                method: 'POST',
                                headers: { 'Content-Type': 'application/json' },
                                body: JSON.stringify({
                                  context: {
                                    client: {
                                      clientName: 'WEB',
                                      clientVersion: '2.20260708.00.00',
                                      hl: 'en',
                                      gl: 'US',
                                      visitorData: visitorData
                                    }
                                  },
                                  engagementType: 'ENGAGEMENT_TYPE_UNBOUND'
                                })
                              });
                              if (!attResp.ok) {
                                window.$JS_BRIDGE.onError('att/get HTTP ' + attResp.status);
                                return;
                              }
                              const att = await attResp.json();
                              const bg = att && att.bgChallenge;
                              if (!bg || !bg.interpreterUrl || !bg.program) {
                                window.$JS_BRIDGE.onError('Missing BotGuard challenge payload');
                                return;
                              }
                              const rawUrl = (bg.interpreterUrl.privateDoNotAccessOrElseTrustedResourceUrlWrappedValue || '').toString();
                              scriptUrl = rawUrl.startsWith('//') ? 'https:' + rawUrl : rawUrl;
                              program = bg.program;
                              globalName = bg.globalName || 'botguard';
                              requestKey = bg.requestKey || PUBLIC_WAA_KEY;
                            }

                            if (!scriptUrl || !program) {
                              window.$JS_BRIDGE.onError('BotGuard script URL or program missing');
                              return;
                            }

                            // Step 2: Execute BotGuard VM script
                            await new Promise((resolve, reject) => {
                              const s = document.createElement('script');
                              s.src = scriptUrl;
                              s.onload = resolve;
                              s.onerror = () => reject(new Error('Failed to load BotGuard script'));
                              document.head.appendChild(s);
                            });

                            const vm = window[globalName];
                            if (!vm || typeof vm.a !== 'function') {
                              window.$JS_BRIDGE.onError('BotGuard VM unavailable');
                              return;
                            }

                            const asyncSnapshot = await new Promise((resolve, reject) => {
                              vm.a(program, (snap) => resolve(snap), true, undefined, () => {}, [ [], [] ]);
                              setTimeout(() => reject(new Error('BotGuard VM snapshot timeout')), 8000);
                            });
                            if (typeof asyncSnapshot !== 'function') {
                              window.$JS_BRIDGE.onError('BotGuard snapshot invalid');
                              return;
                            }

                            const botguardResponse = await new Promise((resolve, reject) => {
                              asyncSnapshot((res) => resolve(res), [ [], undefined, [], true ]);
                              setTimeout(() => reject(new Error('BotGuard response timeout')), 6000);
                            });
                            if (!botguardResponse) {
                              window.$JS_BRIDGE.onError('Empty BotGuard response');
                              return;
                            }

                            // Step 3: Call YouTube's own first-party GenerateIT endpoint (same origin, no 403 ACCESS_DENIED)
                            const genResp = await fetch('https://www.youtube.com/api/jnn/v1/GenerateIT', {
                              method: 'POST',
                              headers: { 'Content-Type': 'application/json+protobuf' },
                              credentials: 'include',
                              body: JSON.stringify([requestKey, botguardResponse])
                            });
                            if (!genResp.ok) {
                              const errTxt = (await genResp.text().catch(() => '')).slice(0, 120);
                              window.$JS_BRIDGE.onError('YouTube GenerateIT HTTP ' + genResp.status + (errTxt ? ': ' + errTxt : ''));
                              return;
                            }
                            const genJson = await genResp.json();
                            const integrityToken = Array.isArray(genJson) ? genJson[0] : (genJson && genJson.integrityToken);
                            if (typeof integrityToken !== 'string' || integrityToken.length < 10) {
                              window.$JS_BRIDGE.onError('Empty integrityToken from YouTube');
                              return;
                            }

                            // Step 4: Bind integrityToken -> visitorData PO Token via VM webpo minter if exposed
                            try {
                              const minter = vm.c || (vm.webpo && vm.webpo.mint);
                              if (typeof minter === 'function') {
                                const enc = new TextEncoder().encode(visitorData);
                                const minted = await minter(integrityToken, enc);
                                if (minted && String(minted).length > 10) {
                                  window.$JS_BRIDGE.onToken(String(minted));
                                  return;
                                }
                              }
                            } catch (_) {}
                            window.$JS_BRIDGE.onToken(integrityToken);
                          } catch (e) {
                            window.$JS_BRIDGE.onError(String((e && e.message) || e || 'Unknown error'));
                          }
                        })();
                        </script>
                        </body>
                        </html>
                    """.trimIndent()

                    wv.loadDataWithBaseURL("https://www.youtube.com", html, "text/html", "UTF-8", null)
                } catch (e: Throwable) {
                    finish(Result.failure(e))
                }
            }
        }

    private fun loadUiStateFromPrefs(): PoTokenUiState {
        val enabled = prefs.getBoolean(KEY_ENABLED, false)
        val manualToken = prefs.getString(KEY_MANUAL_TOKEN, "").orEmpty()
        val manualVisitor = prefs.getString(KEY_MANUAL_VISITOR, "").orEmpty()
        val updatedAt = prefs.getLong(KEY_UPDATED_AT_MS, 0L)
        val lastErr = prefs.getString(KEY_LAST_ERROR, null)
        return PoTokenUiState(
            enabled = enabled,
            manualPoToken = manualToken,
            manualVisitorData = manualVisitor,
            tokenPreview = maskToken(manualToken),
            visitorPreview = maskToken(manualVisitor),
            updatedAtMs = updatedAt,
            lastError = lastErr
        )
    }

    private fun maskToken(raw: String): String {
        val clean = raw.trim()
        if (clean.isBlank()) return ""
        return if (clean.length <= 12) clean.take(4) + "…"
        else "${clean.take(6)}…${clean.takeLast(5)}"
    }

    companion object {
        private const val TAG = "PoToken"
        private const val PREFS_NAME = "nivak_po_token_cache"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_MANUAL_TOKEN = "manual_token"
        private const val KEY_MANUAL_VISITOR = "manual_visitor"
        private const val KEY_UPDATED_AT_MS = "updated_at_ms"
        private const val KEY_LAST_ERROR = "last_error"
        private const val JS_BRIDGE = "NivakPoBridge"
        private const val WEB_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"
    }
}
