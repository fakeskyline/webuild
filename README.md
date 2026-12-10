# webuild

Android website-to-APK builder with on-device packaging.

## How it works
- The Builder APK contains a separately compiled WebView template APK.
- At runtime, webuild copies that template, rewrites the binary Android manifest and resource package name, replaces the website assets, and signs the result on the device.
- Creating website APKs does not use GitHub Actions, a GitHub token, a remote build service, or a network upload.
- GitHub Actions is used only to compile and distribute the webuild Builder application itself.

## Requirements and limitations
- Android 8.0 (API 26) or newer.
- Output APKs are signed with a per-device Android Keystore identity. They are suitable for sideloading, not Google Play publishing.
- Keep webuild installed and its app data intact if you need to sign later updates with the same key. Reinstalling webuild or clearing its data can create a new signing identity, so an existing generated app may no longer accept updates signed by the new identity.
- A selected HTML file is bundled locally. A single HTML file is supported; linked local CSS, JavaScript, fonts, and images are not imported automatically.
- HTTPS websites are loaded in the generated WebView app and therefore require internet access.
- The local HTML input limit is 20 MB.
- Package IDs must contain at least three dot-separated segments.

## Build
Run `gradle assembleDebug`. The build first compiles the WebView template and embeds it into the Builder APK.
