package app.webuild;

import android.content.Context;
import dev.ide.embedded.NativeAapt2;
import com.android.tools.r8.D8;
import com.android.tools.r8.D8Command;
import com.android.tools.r8.OutputMode;
import org.eclipse.jdt.core.compiler.batch.BatchCompiler;
import com.android.apksig.ApkSigner;
import com.android.apksig.ApkVerifier;
import com.android.zipflinger.ZipArchive;
import com.android.zipflinger.BytesSource;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.X509Certificate;
import java.math.BigInteger;
import java.util.*;
import java.util.zip.*;
import javax.security.auth.x500.X500Principal;

/** Real on-device Android build pipeline: mergeResources -> aapt2Compile -> aapt2Link -> compileJava -> dexBuilder -> merge*Dex -> packageApk -> sign. */
final class LocalApkBuilder {
    static final class Config {
        String appName, packageName, versionName, sourceUrl;
        int versionCode, minSdk, targetSdk;
        byte[] html;
    }
    interface BuildLogger { void log(String task, String level, String message); }
    private final Context context;
    LocalApkBuilder(Context context) { this.context=context.getApplicationContext(); }

    private void log(BuildLogger l,String task,String level,String message){if(l!=null)l.log(task,level,message);}
    private void info(BuildLogger l,String task,String message){log(l,task,"INFO",message);}
    private void debug(BuildLogger l,String task,String message){log(l,task,"DEBUG",message);}

    File build(Config c, BuildLogger logger) throws Exception {
        long started=System.currentTimeMillis();
        validate(c);
        File root=new File(context.getCacheDir(),"webuild-"+System.currentTimeMillis());
        File res=new File(root,"merged/res"), compiled=new File(root,"compiled"), generated=new File(root,"generated");
        File classes=new File(root,"classes"), dexBuilder=new File(root,"dex-builder"), projectDex=new File(root,"project-dex");
        File mergedDex=new File(root,"merged-dex"), assets=new File(root,"assets");
        mkdir(res);mkdir(compiled);mkdir(generated);mkdir(classes);mkdir(dexBuilder);mkdir(projectDex);mkdir(mergedDex);mkdir(assets);
        File androidJar=copyAsset("android-36.jar",new File(context.getCacheDir(),"android-36.jar"));
        File manifest=new File(root,"AndroidManifest.xml");
        File values=new File(res,"values");mkdir(values);
        write(new File(values,"strings.xml"),("<resources><string name=\"app_name\">"+xml(c.appName)+"</string></resources>").getBytes(StandardCharsets.UTF_8));
        write(manifest,manifestXml(c).getBytes(StandardCharsets.UTF_8));
        if(c.html!=null)write(new File(assets,"index.html"),c.html);
        else write(new File(assets,"start-url.txt"),c.sourceUrl.getBytes(StandardCharsets.UTF_8));

        taskStart(logger,":app:mergeResources");
        info(logger,":app:mergeResources","Merged app resources into "+res.getAbsolutePath()+" (0 library resource sets).");
        taskEnd(logger,":app:mergeResources",started);

        long stage=System.currentTimeMillis();
        taskStart(logger,":app:aapt2Compile");
        File compiledZip=new File(compiled,"resources.zip");
        runAapt2(new String[]{"compile","--dir",res.getAbsolutePath(),"-o",compiledZip.getAbsolutePath()},new File(root,"aapt2-compile.log"),logger,":app:aapt2Compile");
        info(logger,":app:aapt2Compile","Compiled resource archive: "+compiledZip.length()+" bytes.");
        taskEnd(logger,":app:aapt2Compile",stage);

        stage=System.currentTimeMillis();
        taskStart(logger,":app:aapt2Link");
        File resourcesAp=new File(root,"resources.ap_");
        runAapt2(new String[]{"link","-o",resourcesAp.getAbsolutePath(),"-I",androidJar.getAbsolutePath(),
                "--manifest",manifest.getAbsolutePath(),"--java",generated.getAbsolutePath(),
                "--custom-package",c.packageName,"--version-code",String.valueOf(c.versionCode),
                "--version-name",c.versionName,"--min-sdk-version",String.valueOf(c.minSdk),
                "--target-sdk-version",String.valueOf(c.targetSdk),"--auto-add-overlay",compiledZip.getAbsolutePath()},
                new File(root,"aapt2-link.log"),logger,":app:aapt2Link");
        info(logger,":app:aapt2Link","Generated binary manifest, resources.arsc and R.java.");
        taskEnd(logger,":app:aapt2Link",stage);

        stage=System.currentTimeMillis();
        taskStart(logger,":app:compileJava");
        File javaSource=new File(root,"MainActivity.java");
        write(javaSource,activitySource(c).getBytes(StandardCharsets.UTF_8));
        List<File> javaFiles=new ArrayList<>();collectFiles(generated,".java",javaFiles);javaFiles.add(javaSource);
        String compilerLog=compile(javaFiles,classes,androidJar);
        info(logger,":app:compileJava","ECJ compiled "+javaFiles.size()+" Java source file(s).");
        if(!compilerLog.trim().isEmpty())for(String line:compilerLog.split("\\r?\\n"))log(logger,":app:compileJava","DEBUG",line);
        taskEnd(logger,":app:compileJava",stage);

        stage=System.currentTimeMillis();
        taskStart(logger,":app:dexBuilder");
        File classJar=new File(root,"project-classes.jar");jarClasses(classes,classJar);
        D8Command command=D8Command.builder().addProgramFiles(classJar.toPath())
                .addLibraryFiles(androidJar.toPath()).setMinApiLevel(c.minSdk)
                .setOutput(dexBuilder.toPath(),OutputMode.DexFilePerClassFile).setIntermediate(true).build();
        D8.run(command);
        List<File> intermediateDex=new ArrayList<>();collectFiles(dexBuilder,".dex",intermediateDex);
        if(intermediateDex.isEmpty())throw new IOException("D8 did not produce intermediate DEX files");
        info(logger,":app:dexBuilder","D8 archived "+intermediateDex.size()+" class DEX file(s).");
        taskEnd(logger,":app:dexBuilder",stage);

        stage=System.currentTimeMillis();
        taskStart(logger,":app:mergeProjectDex");
        D8Command merge=D8Command.builder().addProgramFiles(toPaths(intermediateDex))
                .addLibraryFiles(androidJar.toPath()).setMinApiLevel(c.minSdk)
                .setOutput(projectDex.toPath(),OutputMode.DexIndexed).build();
        D8.run(merge);
        File builtDex=new File(projectDex,"classes.dex");
        if(!builtDex.isFile())throw new IOException("Project DEX merge did not produce classes.dex");
        info(logger,":app:mergeProjectDex","Merged "+intermediateDex.size()+" intermediate class DEX file(s) into classes.dex.");
        taskEnd(logger,":app:mergeProjectDex",stage);

        taskStart(logger,":app:mergeLibDex");
        info(logger,":app:mergeLibDex","NO-SOURCE — no Android library modules.");
        taskEnd(logger,":app:mergeLibDex",System.currentTimeMillis());
        taskStart(logger,":app:mergeExtDex");
        info(logger,":app:mergeExtDex","NO-SOURCE — no external dependency libraries.");
        taskEnd(logger,":app:mergeExtDex",System.currentTimeMillis());

        stage=System.currentTimeMillis();
        taskStart(logger,":app:packageApk");
        File unsigned=new File(root,"unsigned.apk");
        packageApk(resourcesAp,projectDex,assets,unsigned);
        info(logger,":app:packageApk","AAPT2 package extended with classes.dex and "+(c.html==null?"URL configuration":"HTML assets")+"; APK structure verified.");
        taskEnd(logger,":app:packageApk",stage);

        stage=System.currentTimeMillis();
        taskStart(logger,":app:sign");
        File output=new File(context.getCacheDir(),safe(c.appName)+"-"+System.currentTimeMillis()+".apk");
        sign(unsigned,output,c.minSdk);
        ApkVerifier.Result verified=new ApkVerifier.Builder(output).build().verify();
        if(!verified.isVerified())throw new IOException("APK signature verification failed: "+verified.getErrors());
        info(logger,":app:sign","APK signature verified (v1/v2). Output "+output.length()+" bytes.");
        taskEnd(logger,":app:sign",stage);
        info(logger,"BUILD","BUILD SUCCESSFUL in "+((System.currentTimeMillis()-started)/1000.0)+"s");
        deleteTree(root);
        return output;
    }

    private void taskStart(BuildLogger l,String t){info(l,t,"> Task "+t);}
    private void taskEnd(BuildLogger l,String t,long started){info(l,t,"< "+t+" COMPLETED in "+(System.currentTimeMillis()-started)+" ms");}
    private void runAapt2(String[] args,File output,BuildLogger logger,String task)throws Exception{
        StringBuilder captured=new StringBuilder();int code;
        try{
            code=NativeAapt2.run(context,args,output.getAbsolutePath());
            if(output.isFile())captured.append(readText(output));
        }catch(UnsatisfiedLinkError e){throw new IOException("Native AAPT2 is unavailable for this device ABI. "+e,e);}
        String text=captured.toString().trim();
        if(!text.isEmpty())for(String line:text.split("\\r?\\n"))log(logger,task,line.toLowerCase(Locale.ROOT).contains("warning")?"WARN":"DEBUG",line);
        if(code!=0)throw new IOException("aapt2 exited with code "+code+(text.isEmpty()?"":":\\n"+text));
    }
    private String compile(List<File> sources,File output,File androidJar)throws Exception{
        StringWriter sw=new StringWriter();PrintWriter pw=new PrintWriter(sw);
        StringBuilder cmd=new StringBuilder("-proc:none -source 1.8 -target 1.8 -encoding UTF-8 -bootclasspath ")
                .append(quote(androidJar.getAbsolutePath())).append(" -classpath ").append(quote(androidJar.getAbsolutePath()))
                .append(" -d ").append(quote(output.getAbsolutePath()));
        for(File f:sources)cmd.append(' ').append(quote(f.getAbsolutePath()));
        boolean ok=BatchCompiler.compile(cmd.toString(),pw,pw,null);pw.flush();
        if(!ok)throw new IOException("Java compilation failed:\\n"+sw);
        return sw.toString();
    }
    private String activitySource(Config c){
        return "package "+c.packageName+";\n"+
          "import android.app.Activity;import android.os.Bundle;import android.webkit.*;\n"+
          "public final class MainActivity extends Activity { private WebView web;\n"+
          "public void onCreate(Bundle b){super.onCreate(b);web=new WebView(this);web.setWebViewClient(new WebViewClient());web.setWebChromeClient(new WebChromeClient());web.getSettings().setJavaScriptEnabled(true);web.getSettings().setDomStorageEnabled(true);setContentView(web);"+
          (c.html!=null?"web.loadUrl(\"file:///android_asset/index.html\");":"web.loadUrl(\""+javaString(c.sourceUrl)+"\");")+
          "} public void onBackPressed(){if(web!=null&&web.canGoBack())web.goBack();else super.onBackPressed();}}";
    }
    private String manifestXml(Config c){
        return "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"+
          "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\" package=\""+xml(c.packageName)+"\">"+
          "<uses-sdk android:minSdkVersion=\""+c.minSdk+"\" android:targetSdkVersion=\""+c.targetSdk+"\"/>"+
          "<uses-permission android:name=\"android.permission.INTERNET\"/>"+
          "<application android:label=\"@string/app_name\" android:theme=\"@android:style/Theme.Material.Light.NoActionBar\" android:usesCleartextTraffic=\"false\" android:allowBackup=\"false\">"+
          "<activity android:name=\".MainActivity\" android:exported=\"true\"><intent-filter><action android:name=\"android.intent.action.MAIN\"/><category android:name=\"android.intent.category.LAUNCHER\"/></intent-filter></activity>"+
          "</application></manifest>";
    }
    private void packageApk(File resourcesAp,File dexDir,File assets,File output)throws IOException{
        if(!resourcesAp.isFile()||resourcesAp.length()==0)throw new IOException("AAPT2 did not create a resource APK");
        copyFile(resourcesAp,output);
        ZipArchive archive=null;
        try{
            archive=new ZipArchive(output.getAbsolutePath());
            File dex=new File(dexDir,"classes.dex");
            if(!dex.isFile()||dex.length()<8)throw new IOException("classes.dex is missing or empty");
            archive.add(new BytesSource(dex,"classes.dex",Deflater.BEST_SPEED));
            List<File> files=new ArrayList<>();collectAllFiles(assets,files);
            for(File file:files){
                String name="assets/"+assets.toPath().relativize(file.toPath()).toString().replace(File.separatorChar,'/');
                archive.add(new BytesSource(file,name,Deflater.BEST_SPEED));
            }
        }catch(Exception e){
            if(e instanceof IOException)throw (IOException)e;
            throw new IOException("Could not append DEX and assets to AAPT2 package",e);
        }finally{if(archive!=null)archive.close();}
        verifyPackageContents(output);
    }
    private void verifyPackageContents(File apk)throws IOException{
        try(ZipFile zip=new ZipFile(apk)){
            ZipEntry manifestEntry=zip.getEntry("AndroidManifest.xml");
            ZipEntry resourcesEntry=zip.getEntry("resources.arsc");
            ZipEntry dexEntry=zip.getEntry("classes.dex");
            if(manifestEntry==null||resourcesEntry==null||dexEntry==null)
                throw new IOException("Invalid APK: AndroidManifest.xml, resources.arsc or classes.dex is missing");
            try(InputStream in=zip.getInputStream(manifestEntry)){
                byte[] h=new byte[4];if(in.read(h)!=4||h[0]!=3||h[1]!=0||h[2]!=8||h[3]!=0)
                    throw new IOException("Invalid APK: manifest is not compiled binary XML");
            }
            try(InputStream in=zip.getInputStream(dexEntry)){
                byte[] h=new byte[8];if(in.read(h)!=8||h[0]!='d'||h[1]!='e'||h[2]!='x'||h[3]!='\\n')
                    throw new IOException("Invalid APK: classes.dex has an invalid DEX header");
            }
            if(apk.length()<8192)throw new IOException("APK is unexpectedly small; refusing to report success");
        }catch(ZipException e){throw new IOException("Output is not a valid APK ZIP container",e);}
    }
    private void sign(File input,File output,int minSdk)throws Exception{
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);String alias="webuild-local-apk-signing";
        if(!store.containsAlias(alias)){
            KeyPairGenerator gen=KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA,"AndroidKeyStore");
            KeyGenParameterSpec spec=new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_SIGN).setKeySize(2048)
                .setDigests(KeyProperties.DIGEST_SHA256,KeyProperties.DIGEST_SHA512).setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                .setCertificateSubject(new X500Principal("CN=webuild local signer")).setCertificateSerialNumber(BigInteger.ONE)
                .setCertificateNotBefore(new Date(System.currentTimeMillis()-86400000L))
                .setCertificateNotAfter(new Date(System.currentTimeMillis()+315360000000L)).build();
            gen.initialize(spec);gen.generateKeyPair();
        }
        PrivateKey key=(PrivateKey)store.getKey(alias,null);X509Certificate cert=(X509Certificate)store.getCertificate(alias);
        ApkSigner.SignerConfig signer=new ApkSigner.SignerConfig.Builder("webuild-local",key,Collections.singletonList(cert)).build();
        new ApkSigner.Builder(Collections.singletonList(signer)).setInputApk(input).setOutputApk(output)
            .setMinSdkVersion(minSdk).setV1SigningEnabled(true).setV2SigningEnabled(true).build().sign();
    }
    private File copyAsset(String asset,File out)throws IOException{
        if(!out.isFile())try(InputStream in=context.getAssets().open(asset);OutputStream os=new FileOutputStream(out)){copy(in,os);}
        return out;
    }
    private static void jarClasses(File dir,File jar)throws IOException{
        try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(jar))){List<File> files=new ArrayList<>();collectFiles(dir,".class",files);for(File f:files){String n=dir.toPath().relativize(f.toPath()).toString().replace(File.separatorChar,'/');z.putNextEntry(new ZipEntry(n));try(InputStream in=new FileInputStream(f)){copy(in,z);}z.closeEntry();}}
    }
    private static java.nio.file.Path[] toPaths(List<File> files){java.nio.file.Path[] paths=new java.nio.file.Path[files.size()];for(int i=0;i<files.size();i++)paths[i]=files.get(i).toPath();return paths;}
    private static void collectFiles(File dir,String suffix,List<File> out){File[] list=dir.listFiles();if(list==null)return;for(File f:list){if(f.isDirectory())collectFiles(f,suffix,out);else if(f.getName().endsWith(suffix))out.add(f);}}
    private static void collectAllFiles(File dir,List<File> out){File[] list=dir.listFiles();if(list==null)return;for(File f:list){if(f.isDirectory())collectAllFiles(f,out);else out.add(f);}}
    private static void putFile(ZipOutputStream z,String name,File file)throws IOException{z.putNextEntry(new ZipEntry(name));try(InputStream in=new FileInputStream(file)){copy(in,z);}z.closeEntry();}
    private static void copyFile(File a,File b)throws IOException{try(InputStream in=new FileInputStream(a);OutputStream out=new FileOutputStream(b)){copy(in,out);}}
    private static void copy(InputStream in,OutputStream out)throws IOException{byte[] b=new byte[16384];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}
    private static void write(File f,byte[] b)throws IOException{try(FileOutputStream out=new FileOutputStream(f)){out.write(b);}}
    private static String readText(File f)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();try(InputStream in=new FileInputStream(f)){copy(in,b);}return b.toString("UTF-8");}
    private static void mkdir(File f)throws IOException{if(!f.isDirectory()&&!f.mkdirs())throw new IOException("Cannot create "+f);}
    private static String quote(String s){return "\""+s.replace("\\","\\\\").replace("\"","\\\"")+"\"";}
    private static String xml(String s){return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;").replace("'","&apos;");}
    private static String javaString(String s){return s.replace("\\","\\\\").replace("\"","\\\"").replace("\n","").replace("\r","");}
    private static String safe(String s){return s.replaceAll("[^A-Za-z0-9._-]","_");}
    private static void deleteTree(File f){if(f.isDirectory()){File[] a=f.listFiles();if(a!=null)for(File x:a)deleteTree(x);}f.delete();}
    private static void validate(Config c)throws IOException{
        if(c.appName==null||c.appName.trim().isEmpty())throw new IOException("App name is required");
        if(c.packageName==null||!c.packageName.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*){1,}"))throw new IOException("Invalid Package ID");
        if(c.versionName==null||c.versionName.trim().isEmpty()||c.versionCode<1)throw new IOException("Invalid application version");
        if(c.minSdk<26||c.minSdk>36||c.targetSdk<c.minSdk||c.targetSdk>36)throw new IOException("SDK range must be Android 8.0–16");
        if(c.html==null&&(c.sourceUrl==null||!c.sourceUrl.matches("https://[^\\s]+")))throw new IOException("Enter an HTTPS URL or choose an HTML file");
    }
}
