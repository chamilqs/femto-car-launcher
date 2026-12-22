package io.github.seijikohara.femto.ui.home.components

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewClientCompat
import io.github.seijikohara.femto.data.common.femtoUserAgent
import io.github.seijikohara.femto.data.display.MapBackend
import io.github.seijikohara.femto.data.map.OfflineTileCache
import java.io.ByteArrayInputStream

// The live map's WebView for one page, and the only way one is built, so
// every page, a rebuilt one included, gets the same layer and settings.
// [client] serves the bundled page and contains a renderer death; [bridge]
// makes the page's `femtoBridge` for the view it is registered on; the page
// at [pageUrl] starts loading last.
@SuppressLint("SetJavaScriptEnabled")
internal fun createLiveMapWebView(
    context: Context,
    client: LiveMapWebViewClient,
    pageUrl: String,
    bridge: LiveMapBridgeFactory,
): WebView =
    WebView(context).apply {
        // Identify the launcher to the tile hosts the way the weather and
        // geocoding clients already do — appended to the stock WebView
        // agent, so hosts that sniff for Chrome keep serving.
        settings.userAgentString = settings.userAgentString + " " + femtoUserAgent
        // MapLibre requires a modern WebView. Leave newer devices on the original page.
        val chromium =
            Regex("Chrome/([0-9]+)")
                .find(settings.userAgentString)
                ?.groupValues
                ?.get(1)
                ?.toIntOrNull()
        val legacy = chromium != null && chromium < 101 && pageUrl == mapPageUrl(MapBackend.OSM)
        // The map is the dashboard's Haze blur source on API 31+, where a hardware layer
        // avoids re-running the WebView draw functor per glass panel (#456). On pre-31
        // legacy raster pages Haze uses a plain scrim and LAYER_TYPE_HARDWARE breaks
        // <canvas> compositing on Chromium 52 WebView inside Compose AndroidView.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S || !legacy) {
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            // Keep rasterizing while attached but not yet visible (the Compose
            // AndroidView attach window) so the GL surface is not evicted —
            // surface eviction dropped the WebGL context a few seconds in on the
            // head unit. Costs some memory; fine for the single foreground map.
            settings.offscreenPreRaster = true
        }
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        webViewClient = client
        // JS -> Kotlin error channel; registered per WebView instance so a
        // post-crash rebuild (rendererGeneration bump) re-registers it on
        // the fresh view. Kept minimal on purpose: one method, primitive
        // params, and the only page that can call it is our bundled asset
        // served through the client's WebViewAssetLoader.
        addJavascriptInterface(bridge.bridgeFor(this), "femtoBridge")
        loadUrl(if (legacy) appAssetsUrl("map/legacy.html") else pageUrl)
    }

// Makes the bridge of one page for the view it is registered on. A named
// interface, not a function type: Lint's JavascriptInterface check reads the
// registered object's static type, which a function type's call erases.
internal fun interface LiveMapBridgeFactory {
    fun bridgeFor(page: WebView): LiveMapBridge
}

// The live map page's WebView client. [onPageLoaded] runs once the page script
// has run (module scripts execute before the load event, so the bridge
// functions are registered by then); [onRendererDeath] receives a renderer
// death after the dead view has been detached and destroyed.
internal class LiveMapWebViewClient(
    private val context: Context,
    private val assetLoader: WebViewAssetLoader,
    private val onPageLoaded: () -> Unit,
    private val onRendererDeath: (view: WebView, crashed: Boolean) -> Unit,
    private val offlineTileCache: OfflineTileCache? = null,
) : WebViewClientCompat() {
    // A tap on an attribution link (MapLibre's control under a custom style,
    // or Google's in-page credits) must not navigate this WebView off the map
    // page — it would sit on a web page until the next reload. Anything that
    // is not the page's own appassets origin goes to the system browser; a
    // device without one simply ignores the tap.
    override fun shouldOverrideUrlLoading(
        view: WebView,
        request: WebResourceRequest,
    ): Boolean {
        if (request.url.host == APPASSETS_HOST) return false
        // Only a person's tap on a web link in the main frame reaches the
        // browser; a navigation a page script starts on its own, a subframe,
        // or any other scheme is dropped.
        if (request.isForMainFrame && request.hasGesture() && request.url.scheme in BROWSER_SCHEMES) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, request.url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure { Log.w(TAG, "No activity for ${request.url.scheme}: link") }
        }
        return true
    }

    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest,
    ): WebResourceResponse? {
        if (request.url.host == APPASSETS_HOST) {
            parseOfflineTilePath(request.url.path)?.let { (z, x, y) ->
                val bytes = offlineTileCache?.openTile(z, x, y)
                return if (bytes != null) {
                    WebResourceResponse(
                        "image/png",
                        null,
                        200,
                        "OK",
                        mapOf("Cache-Control" to "max-age=86400"),
                        ByteArrayInputStream(bytes),
                    )
                } else {
                    WebResourceResponse(
                        "text/plain",
                        "utf-8",
                        404,
                        "Not Found",
                        emptyMap(),
                        ByteArrayInputStream(ByteArray(0)),
                    )
                }
            }
        }
        return assetLoader.shouldInterceptRequest(request.url)
    }

    override fun onPageFinished(
        view: WebView,
        url: String,
    ) = onPageLoaded()

    // Returning true claims the renderer death; the default kills the whole
    // launcher process.
    @androidx.annotation.RequiresApi(26)
    override fun onRenderProcessGone(
        view: WebView,
        detail: RenderProcessGoneDetail,
    ): Boolean = onRendererGone(view, crashed = detail.didCrash())

    // The containment itself, apart from the platform's detail object (which
    // apps may not construct), so tests can report a death. The dead view must
    // be detached and destroyed here — any other call on it can crash.
    internal fun onRendererGone(
        view: WebView,
        crashed: Boolean,
    ): Boolean {
        (view.parent as? ViewGroup)?.removeView(view)
        view.destroy()
        onRendererDeath(view, crashed)
        return true
    }
}

// Single origin literal for the WebViewAssetLoader https scheme. Both the map
// page base URL and all asset references derive from this constant so the
// origin string appears in exactly one place.
private const val APPASSETS_HOST = "appassets.androidplatform.net"
private val OFFLINE_TILE_PATH_REGEX = Regex("^/offline-tiles/([0-9]+)/([0-9]+)/([0-9]+)\\.png$")

internal fun parseOfflineTilePath(path: String?): Triple<Int, Int, Int>? {
    val match = path?.let(OFFLINE_TILE_PATH_REGEX::matchEntire) ?: return null
    val z = match.groupValues[1].toIntOrNull() ?: return null
    val x = match.groupValues[2].toIntOrNull() ?: return null
    val y = match.groupValues[3].toIntOrNull() ?: return null
    return Triple(z, x, y)
}

private val BROWSER_SCHEMES = setOf("http", "https")
private const val APPASSETS_ORIGIN = "https://$APPASSETS_HOST"
private const val WEB_BASE = "$APPASSETS_ORIGIN/assets/web/"

// A bundled asset served to the WebView over the WebViewAssetLoader https origin so
// MapLibre's tile Worker can fetch it (and the asset's OpenFreeMap sources) cross-origin.
private fun appAssetsUrl(asset: String): String = "$APPASSETS_ORIGIN/assets/$asset"

// A scheme's style ref as a URL the page can load: hosted directly, or the
// bundled base served over appassets. The page re-points the upstream tile
// origin inside either at the configured host (see tileHost()).
internal fun styleUrl(styleRef: MapStyleRef): String =
    when (styleRef) {
        is MapStyleRef.Hosted -> styleRef.url
        is MapStyleRef.Bundled -> appAssetsUrl(styleRef.asset)
        is MapStyleRef.Accent -> appAssetsUrl(styleRef.baseAsset)
    }

// Page URL for the active map backend: one entry page, selected by the
// ?backend= query parameter (the value set mirrors webmap/src/backend-name.ts,
// a compatibility contract). Distinct URLs per backend keep a backend switch a
// full page load.
internal fun mapPageUrl(backend: MapBackend) =
    WEB_BASE + "index.html?backend=" + when (backend) {
        MapBackend.GOOGLEMAPS -> "googlemaps"
        MapBackend.OSM -> "osm"
    }
