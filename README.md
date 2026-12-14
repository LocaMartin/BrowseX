<h2 align="center">BrowseX</h2>

**BrowseX is a minimal, intent-only Android browser built with Kotlin and Android WebView.**

It is designed to open web links received from other Android applications without providing the usual browser entry points that encourage aimless browsing.

BrowseX has no conventional launcher screen, homepage, address bar, search bar, tabs, bookmarks interface, or browsing-history interface. Android starts it when a user opens a supported web link and selects BrowseX as the handler.

> **Status:** Early-stage project. The project has been built with Gradle and installed on a device. Further testing across Android versions, WebView providers, redirects, and form navigation is required before production use.

## Concept

> Application workflow diagram:

```mermaid
flowchart TD
    A["Another Android app"] -->|"User taps an HTTP or HTTPS link"| B["Android ACTION_VIEW"]
    B --> C["BrowseX"]
    C --> D["Full-screen WebView"]
    D -->|"Same-origin top-level navigation"| E["Requested website"]

    style C fill:#2563eb,color:#ffffff,stroke:#1d4ed8
    style D fill:#334155,color:#ffffff,stroke:#475569
    style E fill:#15803d,color:#ffffff,stroke:#166534
```
> Architecture Diagram

<img src="LocaMartin-BrowseX-diagram.png" />

## Features

- Handles Android `ACTION_VIEW` intents for HTTP and HTTPS URLs.
- No `MAIN` / `LAUNCHER` intent filter.
- No conventional browser interface: no tabs, address bar, search, homepage, bookmarks, or history screen.
- Full-screen Android WebView.
- Restricts top-level navigation to the initial URL's origin.
- Retains WebView cookies between sessions so website sign-in sessions may persist.
- Disables third-party cookies.
- Disables WebView multiple-window support.
- Disables local file and content access from web content.
- Does not expose a JavaScript-to-native bridge.

## How it works

1. A user receives a link in another Android application.
2. The user taps the link.
3. Android sends an `ACTION_VIEW` intent.
4. BrowseX opens the requested URL in a full-screen WebView.
5. Top-level navigation is restricted to the initial URL's origin.
6. Android Back navigates within the allowed same-origin history; when there is no eligible previous page, the activity closes.

## Strict navigation policy

The initial URL establishes an **origin**, consisting of:

- Scheme (`http` or `https`)
- Hostname
- Effective port

For example, if a session starts at:

```text
https://example.com/article
```

These URLs share the same origin:

```text
https://example.com/
https://example.com/another-page
```

These URLs have different origins and are intended to be blocked as top-level destinations:

```text
https://www.example.com/
http://example.com/
https://other-site.example/
https://example.com:8443/
```

The scheme, hostname, and effective port must all match.

### Subresources are not top-level navigation

The origin restriction applies to top-level page navigation, not every network request. A page may still load images, scripts, fonts, video, or API data from other hosts. Many websites depend on CDNs and external service hosts.

**Security limitation:** WebView navigation callbacks are not a complete network firewall. Redirects, POST form submissions, unusual page behaviour, and WebView implementation differences require additional testing. Treat this as a browsing restriction and not as a security boundary against malicious websites.

## Cookies and sessions

BrowseX uses Android System WebView's cookie store:

- First-party cookies are accepted.
- Third-party cookies are disabled.
- Cookies are flushed when the activity pauses.
- Cookies are not cleared when the activity closes.

Website sign-in sessions may therefore persist when the user opens the same website again. Actual cookie behaviour depends on website cookie attributes, Android version, and the installed WebView provider.

The current implementation uses the app's WebView cookie store. It does not create separate cookie jars per website.

## Technology

- Kotlin
- Android SDK
- Android System WebView
- Gradle Kotlin DSL
- Android `ACTION_VIEW` intents

## Project structure

```text
IntentOnlyBrowser/
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/main/
│       ├── AndroidManifest.xml
│       └── java/dev/intentonly/browser/
│           ├── LinkActivity.kt
│           ├── Origin.kt
│           └── NavigationPolicy.kt
├── gradle/
│   └── wrapper/
├── build.gradle.kts
├── gradle.properties
├── gradlew
├── gradlew.bat
├── settings.gradle.kts
└── README.md
```

| File | Responsibility |
|---|---|
| `AndroidManifest.xml` | Declares HTTP/HTTPS link handling; deliberately has no launcher filter |
| `LinkActivity.kt` | Receives URL intents, configures WebView, and manages the activity lifecycle |
| `Origin.kt` | Parses and represents a web origin |
| `NavigationPolicy.kt` | Checks whether a top-level destination matches the session origin |

## Build requirements

- JDK 17
- Android SDK Platform 36 (as configured in this project)
- Android Gradle Plugin 8.13.2
- Gradle Wrapper included in the repository

You do not need to install Gradle globally. Use the included wrapper.

### Development build

```bash
./gradlew assembleDebug
```

APK output:

```text
app/build/outputs/apk/debug/app-debug.apk
```

The current Gradle configuration adds `.debug` to the development application ID, so the installed package is:

```text
dev.intentonly.browser.debug
```

### Release build

```bash
./gradlew assembleRelease
```

The release application ID is:

```text
dev.intentonly.browser
```

The release APK is normally generated at:

```text
app/build/outputs/apk/release/app-release-unsigned.apk
```

The release build is not ready for distribution until it is signed. Configure release signing with your own keystore. Do not commit keystores, passwords, or signing credentials to Git.

## Install and test

Install the development APK:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Open a test URL through Android's intent system:

```bash
adb shell am start \
  -a android.intent.action.VIEW \
  -d "https://example.com"
```

You can also tap a link in another app. Android may show a chooser the first time. Select BrowseX and, if desired, set it as the default browser through Android's default-app settings.

Check the installed package:

```bash
adb shell pm list packages | grep intentonly
```

Resolve the activity for a URL:

```bash
adb shell cmd package resolve-activity \
  -a android.intent.action.VIEW \
  -d "https://example.com"
```

## Default browser and launcher visibility

BrowseX deliberately has no `MAIN` / `LAUNCHER` intent filter, so it is not intended to appear as a normal app-drawer launcher.

Android versions and device manufacturers differ in how they list apps under **Settings → Apps → Default apps → Browser app**. If BrowseX is not offered there, test link handling through Android's chooser and review the device's default-app behaviour.

No launcher entry does not hide the installed package from Android settings, app-management tools, or ADB.

## HTTP and HTTPS

The current manifest declares both HTTP and HTTPS link handling and permits cleartext traffic. This supports HTTP links in the prototype, but plain HTTP is not encrypted.

For an HTTPS-only configuration:

1. Remove the HTTP `<data android:scheme="http" />` declaration from the intent filter.
2. Set `android:usesCleartextTraffic="false"` or use an appropriate network security configuration.
3. Test that HTTP links are no longer offered to BrowseX.

## Known limitations

- This is an early prototype, not a hardened security browser.
- Same-origin checks are a browsing restriction, not full network isolation.
- External subresources can still be requested by a page.
- JavaScript is enabled for website compatibility, but no JavaScript-to-native bridge is exposed.
- Web content can still be deceptive or harmful. Keep Android and the System WebView provider updated.
- Downloads, file uploads, external-app hand-offs, pop-up windows, and multi-window browsing are not implemented as browser features.
- Persistent cookies mean login state can remain on the device. To clear it, clear BrowseX's app storage through Android settings.
- There is no private-browsing mode, per-site cookie isolation, content filtering, parental-control system, or usage-limit system.
- Navigation behaviour should be tested on physical devices and representative websites before publishing a release.

## Contributing

Issues and pull requests are welcome.

When reporting a navigation issue, include:

- Android version
- Android System WebView provider and version
- Whether navigation was a link, redirect, form submission, or script-triggered
- Initial and destination origins

Do not include private URLs, passwords, cookies, access tokens, or other private browsing data in bug reports.

## License

This project is licensed under the MIT License. See [LICENSE](LICENSE).
