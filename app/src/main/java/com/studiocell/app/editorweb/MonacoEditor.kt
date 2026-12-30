package com.studiocell.app.editorweb

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayInputStream

/** JSON-quoted string literal, safe to embed as a JS string literal. */
internal fun escapeJs(value: String): String = JSONObject.quote(value)

/**
 * Controller for the Monaco WebView.
 *
 * Holds the WebView reference and queues calls made before the editor page
 * signals readiness (`AndroidEditor.onReady()`), flushing the last pending
 * `setFile` (plus any queued edits) once ready. All JS goes through
 * [escapeJs], so arbitrary file contents / snippets cannot break out.
 *
 * Threading: methods may be called from any thread; evaluation is posted to
 * the WebView's (main) thread.
 */
class MonacoController {

    @Volatile
    var webView: WebView? = null

    @Volatile
    internal var isReady: Boolean = false

    private val lock = Any()
    private var pendingFile: Triple<String, String, String>? = null
    private val pendingScripts = mutableListOf<String>()

    private fun evaluate(script: String, cb: ((String?) -> Unit)? = null) {
        val wv = webView ?: return
        val run = Runnable {
            try {
                wv.evaluateJavascript(script) { result -> cb?.invoke(result) }
            } catch (_: Exception) {
                // WebView gone / page reloading: drop the call.
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) run.run() else wv.post(run)
    }

    private fun dispatch(script: String) {
        val ready = isReady && webView != null
        if (!ready) {
            synchronized(lock) { pendingScripts.add(script) }
            return
        }
        evaluate(script)
    }

    /** Called by the Compose bridge when `window.AndroidEditor.onReady()` fires. */
    internal fun onWebReady() {
        val file: Triple<String, String, String>?
        val scripts: List<String>
        synchronized(lock) {
            file = pendingFile
            scripts = pendingScripts.toList()
            pendingScripts.clear()
        }
        isReady = true
        if (file != null) {
            evaluate(fileScript(file.first, file.second, file.third))
        }
        scripts.forEach { evaluate(it) }
    }

    internal fun onWebGone() {
        isReady = false
        synchronized(lock) { pendingScripts.clear() }
    }

    fun setFile(path: String, content: String, language: String) {
        synchronized(lock) { pendingFile = Triple(path, content, language) }
        if (!isReady || webView == null) return // flushed by onWebReady()
        evaluate(fileScript(path, content, language))
    }

    fun insertText(text: String) {
        dispatch("window.StudioEditor && window.StudioEditor.insertText(${escapeJs(text)});")
    }

    fun replaceSelection(text: String) {
        dispatch("window.StudioEditor && window.StudioEditor.replaceSelection(${escapeJs(text)});")
    }

    fun replaceAll(text: String) {
        dispatch("window.StudioEditor && window.StudioEditor.replaceAll(${escapeJs(text)});")
    }

    fun gotoLine(line: Int) {
        dispatch("window.StudioEditor && window.StudioEditor.gotoLine(${line.coerceAtLeast(1)});")
    }

    fun getSelection(cb: (String) -> Unit) {
        if (!isReady || webView == null) {
            cb("")
            return
        }
        evaluate("window.StudioEditor ? window.StudioEditor.getSelection() : ''") { result ->
            cb(decodeJsString(result))
        }
    }

    fun getContent(cb: (String) -> Unit) {
        if (!isReady || webView == null) {
            cb("")
            return
        }
        evaluate("window.StudioEditor ? window.StudioEditor.getContent() : ''") { result ->
            cb(decodeJsString(result))
        }
    }

    private fun fileScript(path: String, content: String, language: String): String =
        "window.StudioEditor && window.StudioEditor.setFile(" +
            "${escapeJs(path)}, ${escapeJs(content)}, ${escapeJs(language)});"
}

private fun decodeJsString(result: String?): String {
    if (result.isNullOrEmpty() || result == "null") return ""
    return try {
        val value = JSONTokener(result).nextValue()
        value as? String ?: value.toString()
    } catch (_: Exception) {
        result.trim().removeSurrounding("\"")
    }
}

private fun mimeForPath(path: String): Pair<String, String?> {
    val ext = path.substringAfterLast('.', "").lowercase()
    return when (ext) {
        "html", "htm" -> "text/html" to "UTF-8"
        "js", "mjs" -> "application/javascript" to "UTF-8"
        "css" -> "text/css" to "UTF-8"
        "json" -> "application/json" to "UTF-8"
        "ttf" -> "font/ttf" to null
        "woff" -> "font/woff" to null
        "woff2" -> "font/woff2" to null
        "png" -> "image/png" to null
        "gif" -> "image/gif" to null
        "svg" -> "image/svg+xml" to "UTF-8"
        "txt" -> "text/plain" to "UTF-8"
        else -> "application/octet-stream" to null
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun createMonacoWebView(
    context: Context,
    controller: MonacoController,
    onReady: () -> Unit,
    onChange: (String, String) -> Unit,
    onMainFrameError: () -> Unit
): WebView {
    return WebView(context).apply {
        setBackgroundColor(Color.parseColor("#1E1E1E"))
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.builtInZoomControls = false
        settings.displayZoomControls = false

        addJavascriptInterface(
            object {
                @JavascriptInterface
                fun onChange(path: String, content: String) {
                    onChange(path, content)
                }

                @JavascriptInterface
                fun onReady() {
                    onReady()
                }
            },
            "AndroidEditor"
        )

        webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest
            ): WebResourceResponse? {
                val uri = request.url ?: return null
                if (!"app.local".equals(uri.host, ignoreCase = true)) return null

                var assetPath = uri.path?.trimStart('/')?.let { decodePath(it) }.orEmpty()
                if (assetPath.isBlank()) assetPath = "editor.html"

                // Keep requests inside assets.
                if (assetPath.split('/').any { it == ".." }) {
                    return notFound(assetPath)
                }

                return try {
                    val input = context.assets.open(assetPath)
                    val (mime, encoding) = mimeForPath(assetPath)
                    WebResourceResponse(mime, encoding, input)
                } catch (_: Exception) {
                    notFound(assetPath)
                }
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                super.onReceivedError(view, request, error)
                if (request?.isForMainFrame == true) onMainFrameError()
            }

            private fun decodePath(s: String): String =
                try {
                    android.net.Uri.decode(s)
                } catch (_: Exception) {
                    s
                }

            private fun notFound(assetPath: String): WebResourceResponse {
                val body = ByteArrayInputStream("Not found: $assetPath".toByteArray(Charsets.UTF_8))
                return WebResourceResponse("text/plain", "UTF-8", body).apply {
                    try {
                        setStatusCodeAndReasonPhrase(404, "Not Found")
                    } catch (_: Exception) {
                        // Older API levels: the 200-status body still unblocks the loader fail path.
                    }
                }
            }
        }

        controller.webView = this
        loadUrl("https://app.local/editor.html")
    }
}

/**
 * Monaco editor backed by assets (`editor.html` + `monaco/vs/...`), served
 * from the fake host `app.local` so relative loader paths resolve.
 *
 * [onChanged] is invoked (debounced 300 ms in JS) with `(path, content)` on
 * every edit. Changing [path] swaps the file while preserving per-file undo
 * stacks in JS. If the WebView cannot be created (or its main frame fails to
 * load), a plain [BasicTextField] fallback bound to the same callbacks is shown.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MonacoEditor(
    controller: MonacoController,
    path: String,
    initialContent: String,
    language: String,
    onChanged: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val currentOnChanged by rememberUpdatedState(onChanged)

    var ready by remember { mutableStateOf(false) }
    var loadFailed by remember { mutableStateOf(false) }

    val webView: WebView? = remember(context) {
        try {
            createMonacoWebView(
                context = context,
                controller = controller,
                onReady = {
                    mainHandler.post {
                        ready = true
                        controller.onWebReady()
                    }
                },
                onChange = { changedPath, content ->
                    mainHandler.post { currentOnChanged(changedPath, content) }
                },
                onMainFrameError = {
                    mainHandler.post { loadFailed = true }
                }
            )
        } catch (_: Throwable) {
            null
        }
    }

    // (Re)send the current file whenever the path/language changes or the page
    // becomes ready. Keyed without initialContent on purpose: the parent feeds
    // our own onChanged echoes back in, and those must not overwrite typing.
    LaunchedEffect(path, language, ready) {
        if (ready && webView != null && !loadFailed) {
            controller.setFile(path, initialContent, language)
        }
    }

    DisposableEffect(webView) {
        onDispose {
            controller.onWebGone()
            if (controller.webView === webView) controller.webView = null
            webView?.let { wv ->
                try {
                    wv.stopLoading()
                    wv.removeJavascriptInterface("AndroidEditor")
                    wv.loadUrl("about:blank")
                    wv.destroy()
                } catch (_: Exception) {
                    // Already detached/destroyed.
                }
            }
        }
    }

    if (webView == null || loadFailed) {
        var fallbackText by remember(path) { mutableStateOf(initialContent) }
        Box(
            modifier
                .fillMaxSize()
                .background(Color(0xFF1E1E1E))
        ) {
            BasicTextField(
                value = fallbackText,
                onValueChange = { value ->
                    fallbackText = value
                    onChanged(path, value)
                },
                modifier = Modifier.fillMaxSize(),
                textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                cursorBrush = SolidColor(Color.White)
            )
        }
    } else {
        AndroidView(factory = { webView }, modifier = modifier)
    }
}
