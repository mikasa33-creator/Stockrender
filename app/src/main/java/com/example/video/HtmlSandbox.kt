package com.example.video

import android.annotation.SuppressLint
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.ByteArrayInputStream

object HtmlSandbox {
    const val SAFE_BASE_URL = "https://stockrender.invalid/"

    /**
     * Configures a WebView strictly as an offline sandbox for rendering HTML/CSS/JS animations.
     * Blocks file access, content URIs, external network calls, popups, storage, and navigation.
     */
    @SuppressLint("SetJavaScriptEnabled")
    fun applySandboxSettings(webView: WebView) {
        with(webView.settings) {
            javaScriptEnabled = true
            domStorageEnabled = false
            databaseEnabled = false
            allowFileAccess = false
            allowContentAccess = false
            setGeolocationEnabled(false)
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            mediaPlaybackRequiresUserGesture = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            cacheMode = WebSettings.LOAD_NO_CACHE
            blockNetworkLoads = true
            blockNetworkImage = true
            useWideViewPort = false
            loadWithOverviewMode = false
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
        }

        webView.webViewClient = createSandboxClient()

        webView.webChromeClient = object : WebChromeClient() {
            override fun onJsAlert(v: WebView?, u: String?, m: String?, r: JsResult?): Boolean {
                r?.cancel()
                return true
            }

            override fun onJsConfirm(v: WebView?, u: String?, m: String?, r: JsResult?): Boolean {
                r?.cancel()
                return true
            }

            override fun onJsPrompt(
                v: WebView?,
                u: String?,
                m: String?,
                d: String?,
                r: JsPromptResult?
            ): Boolean {
                r?.cancel()
                return true
            }
        }
    }

    fun createSandboxClient(onPageFinished: (() -> Unit)? = null): WebViewClient =
        object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean = true

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val url = request?.url ?: return emptyResponse()
                val scheme = url.scheme?.lowercase() ?: ""
                if (scheme == "data" || scheme == "about" || url.host == "stockrender.invalid") {
                    return null
                }
                // Block any outbound HTTP/HTTPS/file/content requests inside the render sandbox
                return emptyResponse()
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                onPageFinished?.invoke()
            }
        }

    private fun emptyResponse(): WebResourceResponse = WebResourceResponse(
        "text/plain",
        "UTF-8",
        ByteArrayInputStream(ByteArray(0))
    )

    /**
     * Wraps user HTML so it includes an optional deterministic frame-clock shim for exact
     * frame-by-frame MP4 rendering (steps requestAnimationFrame, performance.now, Date.now,
     * and CSS Web Animations API timestamps deterministically).
     */
    fun wrapHtml(
        rawHtml: String,
        deterministicClock: Boolean,
        colorGrade: com.example.data.model.CinemaColorGrade = com.example.data.model.CinemaColorGrade.NONE,
        vignetteEnabled: Boolean = false
    ): String {
        val cleanHtml = rawHtml.trim().ifEmpty {
            "<!DOCTYPE html><html><body style='margin:0;background:#090b10;'></body></html>"
        }
        val viewportMeta = """<meta name="viewport" content="width=device-width,initial-scale=1.0,user-scalable=no">"""
        val gradingCss = buildGradingStyle(colorGrade, vignetteEnabled)
        val clockShim = if (deterministicClock) {
            """
            <script>
            (function() {
              var _virtualTime = 0;
              var _origPerfNow = (window.performance && performance.now) ? performance.now.bind(performance) : function() { return _virtualTime; };
              var _origDateNow = Date.now.bind(Date);
              var _rafQueue = [];
              var _rafId = 1;
              if (window.performance) {
                try { Object.defineProperty(performance, 'now', { value: function() { return _virtualTime; }, configurable: true }); } catch (e) {}
              }
              try { Date.now = function() { return _virtualTime; }; } catch (e) {}
              window.requestAnimationFrame = function(cb) {
                var id = _rafId++;
                _rafQueue.push({ id: id, cb: cb });
                return id;
              };
              window.cancelAnimationFrame = function(id) {
                _rafQueue = _rafQueue.filter(function(item) { return item.id !== id; });
              };
              window.__srReady = false;
              window.__srDidResize = false;
              window.__srLastError = null;
              window.__srEnsureResize = function(force) {
                var needsResize = !!force || !window.__srDidResize;
                if (!needsResize && document.querySelectorAll) {
                  var canvases = document.querySelectorAll('canvas');
                  for (var c = 0; c < canvases.length; c++) {
                    if (canvases[c].width === 0 || canvases[c].height === 0) {
                      needsResize = true;
                      break;
                    }
                  }
                }
                if (needsResize) {
                  window.__srDidResize = true;
                  try { window.dispatchEvent(new Event('resize')); } catch (e) {}
                }
              };
              window.__srStep = function(timeMs, forceResize) {
                _virtualTime = timeMs;
                window.__srEnsureResize(forceResize || timeMs === 0);
                var pending = _rafQueue.slice();
                _rafQueue = [];
                for (var i = 0; i < pending.length; i++) {
                  try { pending[i].cb(_virtualTime); } catch (e) { window.__srLastError = String(e); }
                }
                if (document.getAnimations) {
                  try {
                    var anims = document.getAnimations({ subtree: true });
                    for (var j = 0; j < anims.length; j++) {
                      anims[j].pause();
                      anims[j].currentTime = _virtualTime;
                    }
                  } catch (e) {}
                }
                window.__srReady = true;
                return _rafQueue.length;
              };
              // Expose fallback orig refs cleanly if needed
              window.__srOrigPerf = _origPerfNow;
              window.__srOrigDate = _origDateNow;
            })();
            </script>
            """.trimIndent()
        } else {
            ""
        }

        val headInjection = listOf(viewportMeta, gradingCss, clockShim)
            .filter { it.isNotBlank() }
            .joinToString("\n")
        val headMatch = Regex("<head[^>]*>", RegexOption.IGNORE_CASE).find(cleanHtml)
        val htmlMatch = Regex("<html[^>]*>", RegexOption.IGNORE_CASE).find(cleanHtml)
        return when {
            headMatch != null ->
                cleanHtml.replaceRange(headMatch.range, "${headMatch.value}\n$headInjection")
            htmlMatch != null ->
                cleanHtml.replaceRange(htmlMatch.range, "${htmlMatch.value}\n<head>$headInjection</head>")
            else ->
                """<!DOCTYPE html><html><head><meta charset="UTF-8">$headInjection<style>html,body{margin:0;padding:0;width:100%;height:100%;overflow:hidden;background:#090b10;}</style></head><body>$cleanHtml</body></html>"""
        }
    }

    private fun buildGradingStyle(
        colorGrade: com.example.data.model.CinemaColorGrade,
        vignetteEnabled: Boolean
    ): String {
        if (colorGrade == com.example.data.model.CinemaColorGrade.NONE && !vignetteEnabled) {
            return ""
        }
        val filterRule = if (colorGrade.cssFilter.isNotBlank()) {
            "html { filter: ${colorGrade.cssFilter}; }"
        } else ""
        val bgLayers = buildList {
            if (vignetteEnabled) {
                add("radial-gradient(ellipse at center, rgba(0,0,0,0) 48%, rgba(0,0,0,0.56) 100%)")
            }
            if (colorGrade.tintRgba.isNotBlank()) {
                add("linear-gradient(${colorGrade.tintRgba}, ${colorGrade.tintRgba})")
            }
        }
        val overlayRule = if (bgLayers.isNotEmpty()) {
            """body::after{content:"";position:fixed;inset:0;pointer-events:none;z-index:2147483647;background:${bgLayers.joinToString(",")};}"""
        } else ""
        return "<style>$filterRule $overlayRule</style>"
    }

    /**
     * Checks whether the pasted HTML references external http/https resources that will be
     * blocked in offline sandbox mode.
     */
    fun detectExternalUrls(html: String): List<String> {
        val pattern = Regex("""(?:src|href|url\s*\()\s*=?\s*['"]?(https?://[^'"\s)]+)""", RegexOption.IGNORE_CASE)
        return pattern.findAll(html).map { it.groupValues[1] }.distinct().take(5).toList()
    }

    fun detectAnimationHint(html: String): Boolean {
        val lower = html.lowercase()
        return lower.contains("requestanimationframe") ||
            lower.contains("@keyframes") ||
            lower.contains("animation:") ||
            lower.contains("<canvas") ||
            lower.contains("<svg")
    }
}
