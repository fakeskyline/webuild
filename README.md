# webuild

Android website-to-APK builder with on-device packaging.

## How it works
- The Builder APK contains a separately compiled WebView template APK.
- At runtime, webuild copies that template, replaces its binary Android manifest and website assets, then signs the resulting APK locally.
- No GitHub token, GitHub Actions dispatch, upload, or remote build service is used when creating website APKs.
- GitHub Actions is used only to compile and distribute the webuild Builder application itself.

## Requirements and limitations
- Android 8.0 (API 26) or newer.
- The output is a sideloadable APK signed with webuild's embedded local signing key. It is not suitable for Google Play publishing.
- A selected HTML file is bundled locally. A single-file HTML document is supported; linked local files (CSS, JavaScript, images) are not imported automatically.
- HTTPS websites are loaded in the generated WebView app and therefore require internet access.
- The local HTML input limit is 20 MB.

## Build
Run `gradle assembleDebug`. The build first compiles the WebView template and embeds it into the Builder APK.
