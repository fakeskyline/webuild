package app.webuild;

import android.content.Context;
import com.android.tools.r8.D8;
import com.android.tools.r8.D8Command;
import com.android.tools.r8.OutputMode;
import org.eclipse.jdt.core.compiler.batch.BatchCompiler;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.math.BigInteger;
import java.util.*;
import java.util.zip.*;
import javax.security.auth.x500.X500Principal;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import com.android.apksig.ApkSigner;

/**
 * Builds a standalone WebView APK on the device:
 * Java source -> class files (ECJ) -> DEX (D8) -> binary manifest + assets -> signed APK.
 * No prebuilt application APK is used as an output template.
 */
final class LocalApkBuilder {
    static final class Config {
        String appName, packageName, versionName, sourceUrl;
        int versionCode, minSdk, targetSdk;
        byte[] html;
    }

    private final Context context;
    LocalApkBuilder(Context context) { this.context = context.getApplicationContext(); }

    File build(Config c) throws Exception {
        validate(c);
        File work = new File(context.getCacheDir(), "compile-" + System.currentTimeMillis());
        if (!work.mkdirs()) throw new IOException("Не удалось создать каталог сборки");
        File source = new File(work, "MainActivity.java");
        File classes = new File(work, "classes");
        File dex = new File(work, "dex");
        classes.mkdirs(); dex.mkdirs();
        write(source, activitySource(c).getBytes(StandardCharsets.UTF_8));

        File androidJar = new File(context.getCacheDir(), "android-36.jar");
        if (!androidJar.isFile()) {
            try (InputStream in = context.getAssets().open("android-36.jar");
                 OutputStream out = new FileOutputStream(androidJar)) { copy(in, out); }
        }
        String compilerOutput = compile(source, classes, androidJar);
        File classFile = new File(classes, c.packageName.replace('.', File.separatorChar) + File.separator + "MainActivity.class");
        if (!classFile.isFile()) throw new IOException("ECJ не создал MainActivity.class. " + compilerOutput);
        D8Command command = D8Command.builder()
                .addProgramFiles(classFile.toPath())
                // Android framework classes are provided by the platform, not
                // emitted into the generated application's DEX.
                .addLibraryFiles(androidJar.toPath())
                .setMinApiLevel(c.minSdk)
                .setOutput(dex.toPath(), OutputMode.DexIndexed)
                .build();
        D8.run(command);
        File classesDex = new File(dex, "classes.dex");
        if (!classesDex.isFile()) throw new IOException("D8 не создал classes.dex");

        File unsigned = new File(work, "unsigned.apk");
        try (ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(unsigned)))) {
            put(zip, "AndroidManifest.xml", BinaryManifestWriter.create(c));
            put(zip, "classes.dex", read(classesDex));
            if (c.html != null) put(zip, "assets/index.html", c.html);
            else put(zip, "assets/start-url.txt", c.sourceUrl.getBytes(StandardCharsets.UTF_8));
        }
        File output = new File(context.getCacheDir(), safe(c.appName) + "-" + System.currentTimeMillis() + ".apk");
        sign(unsigned, output, c.minSdk);
        deleteTree(work);
        return output;
    }

    private String compile(File source, File output, File androidJar) throws Exception {
        StringWriter log = new StringWriter();
        PrintWriter writer = new PrintWriter(log);
        String cmd = "-proc:none -source 1.8 -target 1.8 -encoding UTF-8 -bootclasspath "
                + quote(androidJar.getAbsolutePath()) + " -classpath " + quote(androidJar.getAbsolutePath())
                + " -d " + quote(output.getAbsolutePath()) + " " + quote(source.getAbsolutePath());
        boolean ok = BatchCompiler.compile(cmd, writer, writer, null);
        writer.flush();
        if (!ok) throw new IOException("Ошибка компиляции Java: " + log);
        return log.toString();
    }

    private String activitySource(Config c) {
        return "package " + c.packageName + ";\n"
          + "import android.app.Activity;import android.os.Bundle;import android.webkit.*;import android.view.*;import android.widget.*;\n"
          + "public final class MainActivity extends Activity { private WebView web;\n"
          + "public void onCreate(Bundle b){super.onCreate(b);web=new WebView(this);"
          + "web.setWebViewClient(new WebViewClient());web.setWebChromeClient(new WebChromeClient());"
          + "web.getSettings().setJavaScriptEnabled(true);web.getSettings().setDomStorageEnabled(true);"
          + "setContentView(web);"
          + (c.html != null ? "web.loadUrl(\"file:///android_asset/index.html\");"
                            : "web.loadUrl(\""+javaString(c.sourceUrl)+"\");")
          + "} public void onBackPressed(){if(web!=null&&web.canGoBack())web.goBack();else super.onBackPressed();}}";
    }

    private void sign(File input, File output, int minSdk) throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore"); store.load(null);
        String alias = "webuild-local-apk-signing";
        if (!store.containsAlias(alias)) {
            KeyPairGenerator gen = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, "AndroidKeyStore");
            KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
                    .setKeySize(2048).setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA512)
                    .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                    .setCertificateSubject(new X500Principal("CN=webuild local signer"))
                    .setCertificateSerialNumber(BigInteger.ONE)
                    .setCertificateNotBefore(new Date(System.currentTimeMillis()-86400000L))
                    .setCertificateNotAfter(new Date(System.currentTimeMillis()+315360000000L)).build();
            gen.initialize(spec); gen.generateKeyPair();
        }
        PrivateKey key=(PrivateKey)store.getKey(alias,null);
        X509Certificate cert=(X509Certificate)store.getCertificate(alias);
        ApkSigner.SignerConfig signer = new ApkSigner.SignerConfig.Builder("webuild-local", key, Collections.singletonList(cert)).build();
        new ApkSigner.Builder(Collections.singletonList(signer)).setInputApk(input).setOutputApk(output)
                .setMinSdkVersion(minSdk).setV1SigningEnabled(true).setV2SigningEnabled(true).build().sign();
        input.delete();
    }

    private static void validate(Config c) throws IOException {
        if (c.appName == null || c.appName.trim().isEmpty()) throw new IOException("Укажи название приложения");
        if (c.packageName == null || !c.packageName.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*){1,}"))
            throw new IOException("Некорректный Package ID");
        if (c.versionName == null || c.versionName.trim().isEmpty()) throw new IOException("Укажи Version Name");
        if (c.versionCode < 1) throw new IOException("Version Code должен быть больше нуля");
        if (c.minSdk < 26 || c.minSdk > 36 || c.targetSdk < c.minSdk || c.targetSdk > 36)
            throw new IOException("SDK должен быть в диапазоне Android 8.0–16, Target SDK не ниже Minimum SDK");
        if (c.html == null && (c.sourceUrl == null || !c.sourceUrl.matches("https://[^\\s]+")))
            throw new IOException("Укажи HTTPS URL или выбери HTML-файл");
    }

    private static String javaString(String s) {
        return s.replace("\\","\\\\").replace("\"","\\\"").replace("\n","").replace("\r","");
    }
    private static String quote(String s) { return "\"" + s.replace("\\","\\\\").replace("\"","\\\"") + "\""; }
    private static String safe(String s) { return s.replaceAll("[^A-Za-z0-9._-]", "_"); }
    private static void put(ZipOutputStream z, String name, byte[] data) throws IOException {
        ZipEntry e=new ZipEntry(name); e.setTime(0); z.putNextEntry(e); z.write(data); z.closeEntry();
    }
    private static byte[] read(File f) throws IOException {
        try (InputStream in=new FileInputStream(f); ByteArrayOutputStream out=new ByteArrayOutputStream()) { copy(in,out); return out.toByteArray(); }
    }
    private static void write(File f, byte[] b) throws IOException { try(FileOutputStream o=new FileOutputStream(f)){o.write(b);} }
    private static void copy(InputStream in, OutputStream out) throws IOException { byte[] b=new byte[16384]; int n; while((n=in.read(b))!=-1)out.write(b,0,n); }
    private static void deleteTree(File f) { if(f.isDirectory()){File[] a=f.listFiles();if(a!=null)for(File x:a)deleteTree(x);} f.delete(); }
}
