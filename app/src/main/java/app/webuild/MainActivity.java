package app.webuild;

import android.app.*;
import android.os.*;
import android.content.*;
import android.net.Uri;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import android.content.res.ColorStateList;
import com.android.apksig.ApkSigner;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.KeyStore;
import java.security.spec.AlgorithmParameterSpec;
import java.math.BigInteger;
import java.security.cert.X509Certificate;
import javax.security.auth.x500.X500Principal;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.security.cert.CertificateFactory;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;

public class MainActivity extends Activity {
    private static final int REQ_HTML=11, REQ_SAVE=12;
    private static final int BG=0xFF111318, SURFACE=0xFF20242B, TEXT=0xFFE2E2E9, MUTED=0xFFAEB3BE, ACCENT=0xFFD0BCFF;
    private EditText url,name,pkg;
    private TextView source,status;
    private byte[] html;
    private File readyApk;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();



    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(BG); getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(0);
        LinearLayout root=new LinearLayout(this); root.setOrientation(1); root.setPadding(dp(22),dp(28),dp(22),dp(22)); root.setBackgroundColor(BG);
        TextView title=text("webuild",30,TEXT,true); root.addView(title);
        TextView subtitle=text("Локальная сборка Android-приложений",14,MUTED,false);
        LinearLayout.LayoutParams sp=lp(); sp.bottomMargin=dp(24); root.addView(subtitle,sp);
        root.addView(label("ИСТОЧНИК"));
        url=field("https://example.com");
        root.addView(url);
        Button choose=button("Выбрать HTML-файл");
        LinearLayout.LayoutParams cp=lp(); cp.topMargin=dp(4); cp.bottomMargin=dp(18); root.addView(choose,cp);
        choose.setOnClickListener(v->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("text/html");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,REQ_HTML);});
        source=text("Файл не выбран · будет использован URL",12,MUTED,false); root.addView(source);
        root.addView(label("ПРИЛОЖЕНИЕ"));
        name=field("Название приложения"); name.setText("My Website"); root.addView(name);
        pkg=field("Package ID · app.example.site"); pkg.setText("app.example.site"); root.addView(pkg);
        TextView note=text("HTML и URL обрабатываются на устройстве. Для локального HTML сейчас поддерживается один файл; внешние CSS/JS/изображения должны быть встроены в него или доступны по URL.",12,MUTED,false);
        LinearLayout.LayoutParams np=lp(); np.topMargin=dp(8); np.bottomMargin=dp(20); root.addView(note,np);
        Button build=button("Собрать APK"); root.addView(build); build.setOnClickListener(v->startBuild());
        status=text("APK будет подписан локально и сохранён через системный диалог.",12,MUTED,false);
        LinearLayout.LayoutParams st=lp(); st.topMargin=dp(14); root.addView(status,st);
        ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true); scroll.addView(root); setContentView(scroll);
    }

    private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    private LinearLayout.LayoutParams lp(){return new LinearLayout.LayoutParams(-1,-2);}
    private TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));return t;}
    private TextView label(String s){TextView t=text(s,11,ACCENT,true);LinearLayout.LayoutParams p=lp();p.topMargin=dp(20);p.bottomMargin=dp(8);t.setLayoutParams(p);return t;}
    private EditText field(String hint){EditText e=new EditText(this);e.setSingleLine(true);e.setTextSize(14);e.setTextColor(TEXT);e.setHintTextColor(MUTED);e.setHint(hint);e.setPadding(dp(15),dp(11),dp(15),dp(11));GradientDrawable d=new GradientDrawable();d.setColor(SURFACE);d.setCornerRadius(dp(18));e.setBackground(d);LinearLayout.LayoutParams p=lp();p.bottomMargin=dp(10);e.setLayoutParams(p);return e;}
    private Button button(String s){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(14);b.setTextColor(0xFF241A35);b.setTypeface(null,Typeface.BOLD);GradientDrawable d=new GradientDrawable();d.setColor(ACCENT);d.setCornerRadius(dp(24));b.setBackground(d);b.setPadding(dp(18),dp(8),dp(18),dp(8));return b;}

    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null)return;
        if(request==REQ_HTML){try(InputStream in=getContentResolver().openInputStream(data.getData());ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){out.write(buf,0,n);if(out.size()>20*1024*1024)throw new IOException("HTML превышает 20 МБ");}
            html=out.toByteArray();url.setText("");source.setText("HTML выбран · "+html.length+" байт");
        }catch(Exception e){showError(e);}}
        else if(request==REQ_SAVE&&readyApk!=null){try(InputStream in=new FileInputStream(readyApk);OutputStream out=getContentResolver().openOutputStream(data.getData())){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);status.setText("APK сохранён. Его можно установить через файловый менеджер.");}catch(Exception e){showError(e);}}
    }
    private void startBuild(){
        final String appName=name.getText().toString().trim(), packageName=pkg.getText().toString().trim(), site=url.getText().toString().trim();
        if(appName.isEmpty()){name.setError("Укажи название");return;}
        if(!packageName.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*){2,}")){pkg.setError("Например: app.example.site");return;}
        if(html==null&&(site.isEmpty()||!site.matches("https://[^\\s]+"))){url.setError("Укажи HTTPS URL или выбери HTML");return;}
        final byte[] page=html==null?null:html.clone();
        ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(pkg.getWindowToken(),0);
        status.setText("Создаю и подписываю APK локально…");
        worker.execute(()->{try{File out=new File(getCacheDir(),"webuild-"+System.currentTimeMillis()+".apk");buildApk(out,appName,packageName,site,page);readyApk=out;runOnUiThread(()->{status.setText("APK готов · выбери место сохранения");Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("application/vnd.android.package-archive");i.putExtra(Intent.EXTRA_TITLE,safeFile(appName)+".apk");startActivityForResult(i,REQ_SAVE);});}catch(Exception e){runOnUiThread(()->showError(e));}});
    }
    private String safeFile(String s){return s.replaceAll("[^A-Za-z0-9._-]","_");}
    private void buildApk(File output,String appName,String packageName,String site,byte[] page)throws Exception{
        File template=new File(getCacheDir(),"site-template.apk");
        try(InputStream in=getAssets().open("site-template.apk");OutputStream out=new FileOutputStream(template)){copy(in,out);}
        File unsigned=new File(getCacheDir(),"unsigned.apk");
        try(ZipInputStream zin=new ZipInputStream(new FileInputStream(template));ZipOutputStream zout=new ZipOutputStream(new FileOutputStream(unsigned))){
            ZipEntry entry;while((entry=zin.getNextEntry())!=null){String n=entry.getName();if(n.equals("META-INF/MANIFEST.MF")||n.startsWith("META-INF/"))continue;
                ZipEntry ne=new ZipEntry(n);zout.putNextEntry(ne);
                if(n.equals("AndroidManifest.xml")){byte[] raw=readAll(zin);byte[] changed=BinaryManifest.replace(raw,packageName,appName);zout.write(changed);}
                else if(n.equals("resources.arsc")){zout.write(BinaryManifest.replaceResourcePackage(readAll(zin),packageName));}
                else if(n.equals("assets/index.html")){if(page!=null)zout.write(page);else zout.write("<!doctype html><html><head><meta charset=\"utf-8\"></head><body></body></html>".getBytes(StandardCharsets.UTF_8));}
                else if(n.equals("assets/start-url.txt")){if(page==null)zout.write(site.getBytes(StandardCharsets.UTF_8));}
                else copy(zin,zout);
                zout.closeEntry();zin.closeEntry();
            }
        }
        KeyStore store=KeyStore.getInstance("AndroidKeyStore"); store.load(null);
        String alias="webuild-local-apk-signing";
        if(!store.containsAlias(alias)) {
            KeyPairGenerator generator=KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA,"AndroidKeyStore");
            KeyGenParameterSpec spec=new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_SIGN)
                .setKeySize(2048)
                .setDigests(KeyProperties.DIGEST_SHA256,KeyProperties.DIGEST_SHA512)
                .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                .setCertificateSubject(new X500Principal("CN=webuild local signer"))
                .setCertificateSerialNumber(BigInteger.ONE)
                .setCertificateNotBefore(new Date(System.currentTimeMillis()-86400000L))
                .setCertificateNotAfter(new Date(System.currentTimeMillis()+315360000000L))
                .build();
            generator.initialize(spec); generator.generateKeyPair();
        }
        PrivateKey key=(PrivateKey)store.getKey(alias,null);
        X509Certificate cert=(X509Certificate)store.getCertificate(alias);
        ApkSigner.SignerConfig signer=new ApkSigner.SignerConfig.Builder("webuild-local",key,Collections.singletonList(cert)).build();
        new ApkSigner.Builder(Collections.singletonList(signer)).setInputApk(unsigned).setOutputApk(output).setMinSdkVersion(26).setV1SigningEnabled(true).setV2SigningEnabled(true).build().sign();
        unsigned.delete();template.delete();
    }
    private byte[] readAll(InputStream in)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();copy(in,out);return out.toByteArray();}
    private void copy(InputStream in,OutputStream out)throws IOException{byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}
    private void showError(Exception e){status.setText("Ошибка сборки: "+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage()));}
    @Override protected void onDestroy(){worker.shutdownNow();super.onDestroy();}
}