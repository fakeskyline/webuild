webuild
======

Android APK builder for local HTML files and HTTPS websites.

1. Download the webuild-builder artifact from the Build webuild builder workflow.
2. Enter an app name and Android package ID.
3. Paste an HTTPS URL or select an HTML file (maximum 45 KB).
4. Create a fine-grained GitHub token for this repository with Actions: Read and write permission.
5. Tap Build APK. Download website-apk from the Build website APK workflow run.

The generated app is a Java Android WebView application with a large fixed webuild watermark at the bottom. URL-based apps need internet access; selected HTML is bundled into the APK. The builder keeps the token in memory only. Revoke the token in GitHub when no longer needed.
