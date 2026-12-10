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
import android.util.Base64;
import com.android.apksig.ApkSigner;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.Certificate;\nimport java.security.cert.X509Certificate;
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

    private static final String PRIVATE_KEY="MIIEvgIBADANBgkqhkiG9w0BAQEFAASCBKgwggSkAgEAAoIBAQDCpLdlBhwYYEMv2RJrrntjd7cIHoWoyFpUw5tI3/W4qTu0Kl+jIVHxHAo/Vy9Y5Dx5MYVi4tmybT9ZhQ2PA4ufIOH/x99oOIKaNm6wOe16OkXXT/xTfEVDq1BYWSa5iUP367gvJHj7SSdwSjXWkBeOzDqZCFNPxcq1gwi/pTu6XYcsgSGRk7C48pBbMeU8AYW5hDtDF7o16e8Dn5s0Nm2KwJ9suQ+X8swDqWTDINtJtlxLXnjH44ovogtFO7Cd/4zb6BDefs4GmriozuelFMjGWctwY0aMRbkHk4VabnxZqB4KwACoyDWJL4wALIPdZ1uDuhlKN2n0EeLteLL8Nqd7AgMBAAECggEABAr15L+B4CfrsyZnUAtaUY79Oni3dbdqhxUwGxjkIHRFOg5EKomnaF+Blm/ZYN1UXvPeUeK2zJJyyIlyWpppNAsoH0ZB6p5NIrIKSG59xL8D7PyLdQLSugVoljgYjTlcyxdWhp08RprLJlKFAMDvst92b5LUGrWR9m4B6I6Uz1P6ABZwS51mbBJfq1LJfVXo+9A/jBbcxH0LDNpvvTxMSbIYyeE9HE/Zvt9obkqjYsjQPKsIAJDB8poR6EVNjp06AAMjF95P0XSxYNpx5dUzAifJijFkCdUwyyeDI3bMUkuwe3raieTF6lZ6NijZxaUTtpk5t3/+IGwkYJ+qUzCS2QKBgQD+Kvy4cWA/yDWe7eid dyYSkYitPJOGFGGtSO8bML6sPQda5GQSEd1xhWIKm1CRdz4L7hNxhJaHjZUuhUephH0KGOiL6lWXr3PW1VF2Ib88W5/kFBOxOHk8Iws2nk/yo6PTAGYGoPRU+G8o47DEj3bOqQjyQn2srZ0ng03YgoxswKBgQDEC+OwF+gJebSN8iVNC8J8+qHfqvz8Wtel uQIGtFy0FJLNfc3BgSEN+q7PI09cDbgmlHB4CTSWJU0VEWPTk4HxEHJ8h8bdo7cBK3OO45LccWk4it4npps7luGksB1aGhHYjf0bksPMjiJBRzMBKgbfWGP0mUvIKnCF+T5bUzB/GQKBgQC9fZcEe6JiawVvA7gVDauY1F+tqCfkInXgFywMfX7qMmW1Yekp f5cWHCQZbGggrK1da1ZgxXcRMM0YxdLREsb33NTLKfV5qxCf81vTwuaA1g6nlBQLZcV0RdJ77jXPVViLhQL7P2lfOsZlORtKW+M5+rI867k972cP8nWwAKvQ+QKBgBv1HhlEr4B6bLc5avxbyvaLv33oIn/SbKJjidhu7DF6JZ1MbYVE5vPZZgiAHpcgFbzauldD6M3or99rRXMsvAEmuUztB/0flb+C9M3RwmXRfpHjq963sbeDwtX7j5QD17usNAY0nduUAWqRvsJRvf0n28lL+zSmaLmSW8QmTuoxAoGBAN687RAVaWsnROR12r0fIoFVuSN5pezKOps4J4dQ5vyCCjVLVKLHEjXI+a1yNUTN1g4UKaTVNfixx7d5lYilbH1Eb3lqyk3qj5/vCKPjoUhufyibNpGhRA0l5ygAA7vc6a68jK6k96wvZtWJke6VDg+IQZzwWVUvqFJqURcqfKjm";
    private static final String CERT="MIIDITCCAgmgAwIBAgIUC7LNphYUq58JJZqnVKXyoTtL8sUwDQYJKoZIhvcNAQELBQAwHzEdMBsGA1UEAwwUd2VidWlsZCBsb2NhbCBzaWduZXIwIBcNMjYxMjEwMDkxNzA5WhgPMjEyNjExMTYwOTE3MDlaMB8xHTAbBgNVBAMMFHdlYnVpbGQgbG9jYWwgc2lnbmVyMIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEAwqS3ZQYcGGBDL9kSa657Y3e3CB6FqMhaVMObSN/1uKk7tCpfoyFR8RwKP1cvWOQ8eTGFYuLZsm0/WYUNjwOLnyDh/8ffaDiCmjZusDntejpF10/8U3xFQ6tQWFkmuYlD9+u4LyR4+0kncEo11pAXjsw6mQhTT8XKtYMIv6U7ul2HLIEhkZOwuPKQWzHlPAGFuYQ7Qxe6NenvA5+bNDZtisCfbLkPl/LMA6lkwyDbSbZcS154x+OKL6ILRTuwnf+M2+gQ3n7OBpq4qM7npRTIxlnLcGNGjEW5B5OFWm58WageCsAAqMg1iS+MACyD3Wdbg7oZSjdp9BHi7Xiy/DanewIDAQABo1MwUTAdBgNVHQ4EFgQUjKnUuL2lSSbWVRIy6GLCUTqHDnswHwYDVR0jBBgwFoAUjKnUuL2lSSbWVRIy6GLCUTqHDnswDwYDVR0TAQH/BAUwAwEB/zANBgkqhkiG9w0BAQsFAAOCAQEAtHcq+SZgbver6dKq9jKuA1ycuGyzG/WJqylpOdDQGybgJTbE8ZxLQ1nDK6OGKrZeQukDZuvnUXrkP4+fPVglzI1lSxrkbLtcXRhB/gxhP7uJJ7F45kcsNbj6VNUQ3bC0TiDAFTXeOlucSgx4iydc5o0yLpOWCU//aEyIi4pYG2ib/piScML0yCpa3PUKQYfpShLcHMg/vmnsk5bf00eUW8Y8FYZFM6rwdq6TpFLn4gR/89IOY7ImvP+oQr847WsEbshOipEI/+Zt+hwRH8CiWuMMJhCWOS1n3rtG2+FU5XuJJCO2isO73Qk/EdiIC77zLiO+yz6GqiXMbgnSQDhIuw==";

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
                else if(n.equals("resources.arsc")){zout.write(BinaryManifest.replaceResourcePackage(readAll(zin),packageName));}\n                else if(n.equals("assets/index.html")){if(page!=null)zout.write(page);else zout.write("<!doctype html><html><head><meta charset=\"utf-8\"></head><body></body></html>".getBytes(StandardCharsets.UTF_8));}
                else if(n.equals("assets/start-url.txt")){if(page==null)zout.write(site.getBytes(StandardCharsets.UTF_8));}
                else copy(zin,zout);
                zout.closeEntry();zin.closeEntry();
            }
        }
        PrivateKey key=KeyFactory.getInstance("RSA").generatePrivate(new java.security.spec.PKCS8EncodedKeySpec(Base64.decode(PRIVATE_KEY,Base64.DEFAULT)));
        X509Certificate cert=(X509Certificate)CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(Base64.decode(CERT,Base64.DEFAULT)));
        ApkSigner.SignerConfig signer=new ApkSigner.SignerConfig.Builder("webuild-local",key,Collections.singletonList(cert)).build();
        new ApkSigner.Builder(Collections.singletonList(signer)).setInputApk(unsigned).setOutputApk(output).setMinSdkVersion(26).setV1SigningEnabled(true).setV2SigningEnabled(true).build().sign();
        unsigned.delete();template.delete();
    }
    private byte[] readAll(InputStream in)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();copy(in,out);return out.toByteArray();}
    private void copy(InputStream in,OutputStream out)throws IOException{byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}
    private void showError(Exception e){status.setText("Ошибка сборки: "+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage()));}
    @Override protected void onDestroy(){worker.shutdownNow();super.onDestroy();}
}