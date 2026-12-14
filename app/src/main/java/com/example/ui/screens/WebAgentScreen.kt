package com.example.ui.screens

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.components.WorkspaceTopBar
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OledBorder
import com.example.ui.theme.OledSurface
import com.example.ui.theme.OledSurfaceElevated
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import org.json.JSONTokener

private class ManagedWebViewHolder {
    var view: WebView? = null
    var destroyed: Boolean = false

    fun destroyOnce(target: WebView?) {
        val wv = target ?: view ?: return
        if (destroyed && view == null) return
        if (view === wv) {
            destroyed = true
            view = null
        }
        try {
            wv.stopLoading()
            wv.webChromeClient = null
            wv.webViewClient = WebViewClient()
            wv.onPause()
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.removeAllViews()
            wv.destroy()
        } catch (_: Exception) {
            // Ignore teardown errors if the renderer subprocess already terminated
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebAgentScreen(
    onHomeClick: () -> Unit,
    onIngestToRag: (String, String, String) -> Unit,
    onStatusMessage: (String) -> Unit
) {
    BackHandler(onBack = onHomeClick)

    var urlInput by remember { mutableStateOf("https://example.com") }
    var currentUrl by remember { mutableStateOf("https://example.com") }
    var marksEnabled by remember { mutableStateOf(false) }
    var rendererCrashed by remember { mutableStateOf(false) }
    var crashMessage by remember { mutableStateOf<String?>(null) }
    var webViewGeneration by remember { mutableIntStateOf(0) }
    val holder = remember(webViewGeneration) { ManagedWebViewHolder() }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, holder) {
        val observer = LifecycleEventObserver { _, event ->
            val wv = holder.view ?: return@LifecycleEventObserver
            if (holder.destroyed) return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_PAUSE -> runCatching { wv.onPause() }
                Lifecycle.Event.ON_RESUME -> runCatching { wv.onResume() }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    fun loadSafeUrl(raw: String) {
        val candidate = if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "https://$raw"
        val parsed = Uri.parse(candidate)
        if (parsed.scheme != "https") {
            onStatusMessage("HTTPS required (cleartext http:// is blocked by policy).")
            return
        }
        currentUrl = candidate
        urlInput = candidate
        if (rendererCrashed) {
            rendererCrashed = false
            crashMessage = null
            marksEnabled = false
            webViewGeneration++
        } else if (!holder.destroyed) {
            holder.view?.loadUrl(candidate)
        }
    }

    fun toggleSetOfMark() {
        val wv = holder.view
        if (wv == null || holder.destroyed || rendererCrashed) return
        val next = !marksEnabled
        marksEnabled = next
        val js = if (next) {
            """
            (function(){
              var old = document.querySelectorAll('.hydra-som-badge');
              old.forEach(function(e){ e.remove(); });
              var els = document.querySelectorAll('a,button,[role="button"],input');
              var idx = 1;
              els.forEach(function(el){
                if (idx > 40) return;
                var r = el.getBoundingClientRect();
                if (r.width < 12 || r.height < 12) return;
                var b = document.createElement('span');
                b.className = 'hydra-som-badge';
                b.textContent = '[' + (idx++) + ']';
                b.style.cssText = 'position:fixed;z-index:2147483647;background:#FFB526;color:#000;font-family:monospace;font-size:10px;font-weight:bold;padding:1px 3px;border-radius:3px;pointer-events:none;left:' + Math.max(0,r.left) + 'px;top:' + Math.max(0,r.top) + 'px;';
                document.body.appendChild(b);
              });
            })();
            """.trimIndent()
        } else {
            "document.querySelectorAll('.hydra-som-badge').forEach(function(e){ e.remove(); });"
        }
        try {
            wv.evaluateJavascript(js, null)
        } catch (_: Exception) {
            onStatusMessage("Could not update page markers right now.")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        WorkspaceTopBar(
            title = "Web Agent",
            subtitle = "HTTPS-enforced • Set-of-Mark DOM • RAG Ingest",
            accent = AccentAmber,
            onHomeClick = onHomeClick
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                singleLine = true,
                textStyle = TextStyle(fontFamily = JetBrainsMono, fontSize = 11.sp, color = TextPrimary),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentAmber,
                    unfocusedBorderColor = OledBorder,
                    focusedContainerColor = OledSurface,
                    unfocusedContainerColor = OledSurface
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("web_url_input")
            )
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(AccentAmber)
                    .clickable { loadSafeUrl(urlInput) }
                    .testTag("web_go_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Load URL", tint = OledBlack, modifier = Modifier.size(19.dp))
            }
        }

        // Quick lightweight bookmarks
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "example.com" to "https://example.com",
                "kotlinlang.org" to "https://kotlinlang.org",
                "android/compose" to "https://developer.android.com/compose"
            ).forEach { (label, target) ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(OledSurface)
                        .border(1.dp, AccentAmber.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                        .clickable { loadSafeUrl(target) }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(label, fontFamily = JetBrainsMono, fontSize = 10.sp, color = AccentAmber)
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (rendererCrashed) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(OledSurfaceElevated)
                    .border(1.dp, StatusWarning.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = "Browser renderer recovered",
                        tint = StatusWarning,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = "Browser Renderer Reset",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = crashMessage ?: "The embedded browser renderer exited unexpectedly and was isolated so Hydra.exe stays running.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Button(
                        onClick = {
                            rendererCrashed = false
                            crashMessage = null
                            marksEnabled = false
                            webViewGeneration++
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentAmber, contentColor = OledBlack),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("web_restart_button")
                    ) {
                        Text("Restart Browser")
                    }
                }
            }
        } else {
            key(webViewGeneration) {
                AndroidView(
                    factory = { context ->
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.cacheMode = WebSettings.LOAD_DEFAULT
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.mediaPlaybackRequiresUserGesture = true
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                settings.safeBrowsingEnabled = true
                                // Keep renderer alive while visible so Android doesn't eagerly SIGKILL it (code -1)
                                setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                    val scheme = request?.url?.scheme
                                    if (scheme != "https") {
                                        onStatusMessage("Blocked non-HTTPS navigation.")
                                        return true
                                    }
                                    return false
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    if (!url.isNullOrBlank() && !holder.destroyed) {
                                        currentUrl = url
                                        urlInput = url
                                    }
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        val desc = error?.description?.toString() ?: "Connection error"
                                        onStatusMessage("Page load error: $desc")
                                    }
                                }

                                override fun onRenderProcessGone(
                                    view: WebView?,
                                    detail: RenderProcessGoneDetail?
                                ): Boolean {
                                    val crashed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        detail?.didCrash() == true
                                    } else {
                                        false
                                    }
                                    // Defer state swap so AndroidView.onRelease destroys the WebView exactly once
                                    mainHandler.post {
                                        marksEnabled = false
                                        crashMessage = if (crashed) {
                                            "The page renderer crashed and was safely isolated. Tap Restart Browser to continue."
                                        } else {
                                            "The system reclaimed the browser renderer to free memory. Tap Restart Browser to continue."
                                        }
                                        rendererCrashed = true
                                    }
                                    // Return true so Chromium does not terminate the host app process
                                    return true
                                }
                            }
                            holder.view = this
                            loadUrl(currentUrl)
                        }
                    },
                    onRelease = { releasedView ->
                        holder.destroyOnce(releasedView)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, OledBorder, RoundedCornerShape(10.dp))
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { toggleSetOfMark() },
                enabled = !rendererCrashed,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
                    .testTag("web_som_button")
            ) {
                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (marksEnabled) "Hide [1][2]" else "Mark [1][2]", color = AccentAmber, fontSize = 12.sp)
            }
            Button(
                onClick = {
                    val wv = holder.view
                    if (wv == null || holder.destroyed || rendererCrashed) return@Button
                    val title = wv.title ?: "Web Page"
                    try {
                        wv.evaluateJavascript("(document.body ? document.body.innerText.slice(0, 2000) : '')") { result ->
                            val parsedText = try {
                                JSONTokener(result ?: "\"\"").nextValue()?.toString().orEmpty()
                            } catch (_: Exception) {
                                result.orEmpty().trim('"')
                            }
                            onIngestToRag(currentUrl, title, parsedText)
                        }
                    } catch (_: Exception) {
                        onStatusMessage("Could not read page content right now.")
                    }
                },
                enabled = !rendererCrashed,
                colors = ButtonDefaults.buttonColors(containerColor = AccentAmber, contentColor = OledBlack),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
                    .testTag("web_ingest_button")
            ) {
                Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Ingest RAG", fontSize = 12.sp)
            }
        }
    }
}
