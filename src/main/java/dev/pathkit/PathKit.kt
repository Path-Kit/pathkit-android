// PathKit Android SDK — deferred deep links, attribution, native share sheet.
//
// Usage:
//   PathKit.configure(applicationContext, apiKey = "pk_live_app_...", appId = "app_...")
//   PathKit.onDeepLink { event -> /* event.code, event.data, event.source */ }
//   val match = PathKit.matchInstall()
//   PathKit.share(ShareContent(title = "...", canonicalUrl = "..."))
//   PathKit.track("add_to_cart", mapOf("sku" to "r42"))
//
// In your launcher Activity, forward intents:
//   override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); PathKit.handleIntent(intent) }
//   override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(...); PathKit.handleIntent(intent) }
//
// App Links setup (AndroidManifest.xml on the host app):
//   <intent-filter android:autoVerify="true">
//       <action android:name="android.intent.action.VIEW" />
//       <category android:name="android.intent.category.DEFAULT" />
//       <category android:name="android.intent.category.BROWSABLE" />
//       <data android:scheme="https" android:host="go.pathkit.dev" />
//   </intent-filter>

package dev.pathkit

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.UUID

object PathKit {

    private const val PREFS_NAME = "pk_prefs"
    private const val FIRST_LAUNCH_KEY = "pk_first_launch_done"
    private const val INSTALL_ID_KEY = "pk_install_id"

    private var http: HttpClient? = null
    private var appId: String? = null
    private var appContext: Context? = null
    private val handlers = mutableListOf<(DeepLinkEvent) -> Unit>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @JvmStatic
    @JvmOverloads
    fun configure(
        context: Context,
        apiKey: String,
        appId: String,
        baseUrl: String = "https://pathkit.dev"
    ) {
        synchronized(this) {
            this.appContext = context.applicationContext
            this.appId = appId
            this.http = HttpClient(apiKey, baseUrl)
        }
    }

    /** Subscribe to deep-link events. Returns an unsubscribe lambda. */
    @JvmStatic
    fun onDeepLink(handler: (DeepLinkEvent) -> Unit): () -> Unit {
        synchronized(handlers) { handlers.add(handler) }
        return { synchronized(handlers) { handlers.remove(handler) } }
    }

    /** Forward an Intent that may carry a Universal/App Link or custom-scheme URI. */
    @JvmStatic
    fun handleIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        val code = UniversalLinks.extractCode(uri.toString()) ?: return
        scope.launch { runCatching { resolve(code, DeepLinkSource.DIRECT_DEEPLINK) } }
        notify(DeepLinkEvent(code = code, source = DeepLinkSource.DIRECT_DEEPLINK, data = null, destWeb = null))
    }

    /**
     * First-launch deferred deep-link resolver. Tries clipboard, then IP match.
     * Idempotent across launches via SharedPreferences flag.
     */
    @JvmStatic
    suspend fun matchInstall(force: Boolean = false): MatchResult {
        val ctx = appContext ?: throw IllegalStateException("Call configure() first")
        val http = this.http ?: throw IllegalStateException("Call configure() first")
        val appId = this.appId ?: throw IllegalStateException("Call configure() first")
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        if (!force && prefs.contains(FIRST_LAUNCH_KEY)) {
            return MatchResult(found = false, source = "not_first_launch")
        }

        // 1. Clipboard fallback — PathKit's resolve page seeded the clipboard
        //    with `pkXXXXXXXX://<code>` just before the App Store redirect.
        runCatching {
            val cb = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val text = cb?.primaryClip?.getItemAt(0)?.text?.toString()
            val code = UniversalLinks.extractCode(text)
            if (code != null) {
                runCatching { resolve(code, DeepLinkSource.CLIPBOARD) }
                notify(DeepLinkEvent(code = code, source = DeepLinkSource.CLIPBOARD, data = null, destWeb = null))
                markLaunched(prefs)
                return MatchResult(found = true, source = "clipboard", code = code)
            }
        }

        // 2. IP-based deferred match
        val body = mutableMapOf<String, Any>(
            "app_id" to appId,
            "install_id" to installId(prefs)
        )
        runCatching {
            val resp = http.post("/v1/match", body)
            if (resp.optBoolean("found")) {
                val code = resp.optString("code")
                val data = resp.optJSONObject("data")
                val destWeb = resp.optString("dest_web", null)
                runCatching { resolve(code, DeepLinkSource.FINGERPRINT) }
                notify(DeepLinkEvent(code = code, source = DeepLinkSource.FINGERPRINT, data = data, destWeb = destWeb))
                markLaunched(prefs)
                return MatchResult(found = true, source = "fingerprint", code = code, data = data)
            }
        }
        markLaunched(prefs)
        return MatchResult(found = false, source = "no_match")
    }

    /**
     * Create a shareable link + present the Android share sheet from the
     * supplied Activity. Returns the created link's short URL and code.
     */
    @JvmStatic
    @JvmOverloads
    suspend fun share(content: ShareContent, presenter: Context? = null): ShareResult {
        val http = this.http ?: throw IllegalStateException("Call configure() first")
        val appId = this.appId ?: throw IllegalStateException("Call configure() first")
        val body = mutableMapOf<String, Any>("app_id" to appId, "channel" to "share", "feature" to "share")
        content.title?.let { body["title"] = it }
        content.description?.let { body["description"] = it }
        content.imageUrl?.let { body["image"] = it }
        content.canonicalUrl?.let { body["canonical_url"] = it }
        content.data?.let { body["data"] = it }

        val resp = http.post("/v1/share", body)
        val url = resp.optString("url")
        val code = resp.optString("code")
        val shareObj = resp.optJSONObject("share")
        val shareText = shareObj?.optString("text", url) ?: url
        val shareTitle = shareObj?.optString("title", null)

        // Present the native share sheet.
        if (presenter != null) {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, shareText)
                if (!shareTitle.isNullOrEmpty()) putExtra(Intent.EXTRA_SUBJECT, shareTitle)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            presenter.startActivity(Intent.createChooser(intent, shareTitle ?: "Share"))
        }
        return ShareResult(url = url, code = code, sharedVia = "android_share")
    }

    /** Track a custom analytics event. */
    @JvmStatic
    @JvmOverloads
    suspend fun track(event: String, props: Map<String, Any> = emptyMap()): Boolean {
        val ctx = appContext ?: throw IllegalStateException("Call configure() first")
        val http = this.http ?: throw IllegalStateException("Call configure() first")
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val body = mapOf("name" to event, "props" to props, "install_id" to installId(prefs))
        val resp = http.post("/v1/events", body)
        return resp.optBoolean("ok", false)
    }

    /** Confirm in-app delivery of a deep link. Usually called automatically. */
    @JvmStatic
    suspend fun resolve(code: String, source: DeepLinkSource) {
        val ctx = appContext ?: return
        val http = this.http ?: return
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val body = mapOf("code" to code, "source" to source.value, "install_id" to installId(prefs))
        http.post("/v1/resolve", body)
    }

    // ---------------------------------------------------------------- internals

    private fun notify(evt: DeepLinkEvent) {
        val copy = synchronized(handlers) { handlers.toList() }
        for (h in copy) {
            try { h(evt) } catch (e: Throwable) { /* swallow — user code shouldn't kill the SDK */ }
        }
    }

    private fun markLaunched(prefs: android.content.SharedPreferences) {
        prefs.edit().putLong(FIRST_LAUNCH_KEY, System.currentTimeMillis()).apply()
    }

    /** Stable install ID stored in SharedPreferences. Not a device ID — just a
     *  per-install salt for stitching deep-link events across an install's
     *  lifetime. */
    internal fun installId(prefs: android.content.SharedPreferences): String {
        prefs.getString(INSTALL_ID_KEY, null)?.let { return it }
        val id = "iid_" + UUID.randomUUID().toString().replace("-", "").take(28)
        prefs.edit().putString(INSTALL_ID_KEY, id).apply()
        return id
    }
}

// MARK: - Public types

enum class DeepLinkSource(val value: String) {
    DIRECT_DEEPLINK("direct_deeplink"),
    CLIPBOARD("clipboard"),
    FINGERPRINT("fingerprint"),
    IN_APP("in_app");
}

data class DeepLinkEvent(
    val code: String,
    val source: DeepLinkSource,
    val data: org.json.JSONObject?,
    val destWeb: String?
)

data class MatchResult(
    val found: Boolean,
    val source: String,
    val code: String? = null,
    val data: org.json.JSONObject? = null
)

data class ShareContent(
    val title: String? = null,
    val description: String? = null,
    val imageUrl: String? = null,
    val canonicalUrl: String? = null,
    val data: Map<String, Any>? = null,
    val destIos: String? = null,
    val destAndroid: String? = null,
    val destWeb: String? = null
)

data class ShareResult(
    val url: String,
    val code: String,
    val sharedVia: String
)

class PathKitException(message: String, val status: Int = 0, val errorCode: String? = null) : Exception(message)
