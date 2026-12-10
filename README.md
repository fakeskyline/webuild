# webuild

webuild creates standalone Android website APKs locally on the Android device.

## Local APK build pipeline

The generated app is not a renamed copy of a prebuilt APK template. For every build, webuild:

1. Generates a Java WebView Activity from the selected website configuration.
2. Compiles that Java source on the phone with Eclipse ECJ against the embedded Android API 36 platform.
3. Converts the resulting class file to DEX on the phone with D8.
4. Generates a new Android binary manifest containing the selected package ID, app label, version, Minimum SDK and Target SDK.
5. Packages the DEX and website content into a new APK and signs it with the device's Android Keystore.

GitHub Actions is used only to build and distribute the webuild Builder APK. Website APK generation does not call GitHub Actions or upload the source website.

## Configuration

- Minimum SDK and Target SDK: Android 8.0 through Android 16 (API 26–36).
- Application name and package ID.
- Version Name and Version Code.
- Local HTML file or HTTPS website URL.
- Output APK is signed locally with a per-installation Android Keystore key.

The Target SDK must be equal to or higher than the Minimum SDK. The generated Java wrapper currently uses APIs available from Android 8.0, while D8 is configured with the selected Minimum SDK.

## Current input scope

A selected HTML file is bundled as a single standalone document. Linked local CSS, JavaScript, images, fonts and other files are not imported automatically; embed them in the HTML or use a hosted HTTPS URL. The local HTML input limit is 20 MB.

The generated app uses a WebView with JavaScript and DOM storage enabled. HTTPS websites need internet access. The APK is suitable for sideloading; its signing key is stored in the Builder app's Android Keystore identity. Keep webuild's app data to sign future updates with the same key.

## Build the Builder

Install Android SDK platforms 35 and 36, then run:

```bash
gradle assembleDebug
```

The API 36 `android.jar` is embedded into the Builder APK so generated Java code can be compiled locally without downloading an SDK during website builds.
