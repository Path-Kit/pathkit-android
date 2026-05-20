# PathKit Android SDK

Deferred deep links and mobile attribution for Android. The Branch replacement that lets you sign up with a credit card and ship today.

## Install

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

// app/build.gradle.kts
dependencies {
    implementation("dev.pathkit:pathkit-android:0.1.0")
}
```

Min SDK: 24 (Android 7.0).

## Configure

In `Application.onCreate`:

```kotlin
class MyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PathKit.configure(
            context = this,
            apiKey = BuildConfig.PATHKIT_KEY,
            appId = "app_xxx"
        )
        PathKit.onDeepLink { event ->
            // route to the right Activity/Fragment using event.code / event.data
        }
    }
}
```

In your launcher Activity:

```kotlin
override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    PathKit.handleIntent(intent)
    lifecycleScope.launch { PathKit.matchInstall() }
}

override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    PathKit.handleIntent(intent)
}
```

## App Links setup

PathKit hosts the verified-link statements at `https://go.pathkit.dev/.well-known/assetlinks.json`. Add to your `AndroidManifest.xml`:

```xml
<activity android:name=".MainActivity" android:exported="true">
    <intent-filter android:autoVerify="true">
        <action android:name="android.intent.action.VIEW" />
        <category android:name="android.intent.category.DEFAULT" />
        <category android:name="android.intent.category.BROWSABLE" />
        <data android:scheme="https" android:host="go.pathkit.dev" />
    </intent-filter>
</activity>
```

Then visit `https://pathkit.dev/diagnose`, paste your package name + SHA256 cert fingerprint, and we'll probe assetlinks live and tell you if anything's broken.

## Share content (Branch Universal Object equivalent)

```kotlin
lifecycleScope.launch {
    PathKit.share(
        ShareContent(
            title = "Margherita Pizza",
            description = "Joe shared a recipe",
            imageUrl = "https://example.com/pizza.jpg",
            canonicalUrl = "https://recipes.example/pizza",
            data = mapOf("recipe_id" to "r42")
        ),
        presenter = this@MainActivity
    )
}
```

The SDK creates the link and presents `Intent.createChooser` for the native share sheet.

## API

- `PathKit.configure(context, apiKey, appId, baseUrl)` — call once at app startup
- `PathKit.onDeepLink { event -> }` — register a handler (returns unsubscribe lambda)
- `PathKit.handleIntent(intent)` — forward incoming Activity intents
- `suspend PathKit.matchInstall()` — first-launch deferred match (clipboard → IP)
- `suspend PathKit.share(content, presenter)` — create + present native share sheet
- `suspend PathKit.track(name, props)` — custom event tracking
- `suspend PathKit.resolve(code, source)` — manual delivery confirmation

## License

MIT
