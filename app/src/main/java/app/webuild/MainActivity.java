package app.webuild;

import android.app.*;
import android.os.*;
import android.content.*;
import android.net.Uri;
import android.content.ContentValues;
import android.provider.MediaStore;
import android.os.Environment;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.io.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    private static final int REQ_HTML=11, REQ_STORAGE=13, REQ_SPLASH=12;
    private static final int BG=0xFF000000, SURFACE=0xFF080D08, TEXT=0xFFDCE8D8, MUTED=0xFF81917F, ACCENT=0xFF9BE28F;
    private EditText url,name,pkg,versionName,versionCode;
    private Spinner minSdk,targetSdk,virtualSize,orientation;
    private TextView source,status,buildLog;
    private LinearLayout consoleTabs;
    private final java.util.List<String> logLines=new java.util.ArrayList<>(), problemLines=new java.util.ArrayList<>(), stepLines=new java.util.ArrayList<>();
    private String activeConsoleTab="Log";
    private Button buildButton;
    private ProgressBar buildProgress;
    private byte[] html,splashImage;
    private File readyApk;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final int[] apis={26,27,28,29,30,31,32,33,34,35,36};
    private final String[] androidVersions={"Android 8.0 · API 26","Android 8.1 · API 27","Android 9 · API 28","Android 10 · API 29","Android 11 · API 30","Android 12 · API 31","Android 12L · API 32","Android 13 · API 33","Android 14 · API 34","Android 15 · API 35","Android 16 · API 36"};

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(22),dp(28),dp(22),dp(24));root.setBackgroundColor(BG);
        root.addView(text("webuild",30,TEXT,true));
        TextView subtitle=text("Сборка Android APK прямо на устройстве",14,MUTED,false);
        LinearLayout.LayoutParams sub=lp();sub.bottomMargin=dp(18);root.addView(subtitle,sub);

        root.addView(label("ИСТОЧНИК"));
        url=field("https://example.com");root.addView(url);
        Button choose=button("Выбрать HTML-файл");root.addView(choose);
        choose.setOnClickListener(v->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("text/html");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,REQ_HTML);});
        source=text("HTML не выбран · будет собран APK для HTTPS-сайта",12,MUTED,false);
        LinearLayout.LayoutParams sourceLp=lp();sourceLp.bottomMargin=dp(8);root.addView(source,sourceLp);

        root.addView(label("ПРИЛОЖЕНИЕ"));
        name=field("Название приложения");name.setText("My Website");root.addView(name);
        pkg=field("Package ID · app.example.site");pkg.setText("app.example.site");root.addView(pkg);
        versionName=field("Version Name");versionName.setText("1.0.0");root.addView(versionName);
        versionCode=field("Version Code");versionCode.setText("1");root.addView(versionCode);

        root.addView(label("ANDROID SDK"));
        root.addView(text("Минимальная версия Android",13,MUTED,false));
        minSdk=spinner();root.addView(minSdk);
        root.addView(text("Целевая версия Android",13,MUTED,false));
        targetSdk=spinner();root.addView(targetSdk);
        minSdk.setSelection(0);targetSdk.setSelection(10);virtualSize.setSelection(1);
        root.addView(label("ЭКРАН ПРИЛОЖЕНИЯ"));
        root.addView(text("Фиксированный виртуальный размер",13,MUTED,false));
        virtualSize=optionsSpinner(new String[]{"720 × 1280","1080 × 1920","1440 × 2560","1280 × 720","1920 × 1080"});
        root.addView(virtualSize);
        root.addView(text("Ориентация",13,MUTED,false));
        orientation=optionsSpinner(new String[]{"Авто","Портретная","Альбомная"});
        root.addView(orientation);
        root.addView(label("ЗАСТАВКА"));
        Button splashButton=button("Выбрать изображение заставки");
        root.addView(splashButton);
        splashButton.setOnClickListener(v->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,REQ_SPLASH);});
        TextView splashInfo=text("Изображение будет показано во время загрузки сайта.",12,MUTED,false);
        LinearLayout.LayoutParams splashLp=lp();splashLp.bottomMargin=dp(8);root.addView(splashInfo,splashLp);
        minSdk.setOnItemSelectedListener(new SimpleSelection(()->{
            int min=apis[minSdk.getSelectedItemPosition()];
            if(apis[targetSdk.getSelectedItemPosition()]<min)targetSdk.setSelection(minSdk.getSelectedItemPosition());
        }));

        TextView note=text("Java-код WebView-приложения компилируется в DEX на телефоне. Каждый результат получает собственный манифест, Package ID, версии и подпись. Для HTML-файла сейчас используется один автономный документ.",12,MUTED,false);
        LinearLayout.LayoutParams np=lp();np.topMargin=dp(8);np.bottomMargin=dp(18);root.addView(note,np);
        buildButton=button("Собрать APK");root.addView(buildButton);buildButton.setOnClickListener(v->startBuild());
        buildProgress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        buildProgress.setIndeterminate(true);buildProgress.setVisibility(View.GONE);
        LinearLayout.LayoutParams progressLp=lp();progressLp.topMargin=dp(12);root.addView(buildProgress,progressLp);
        status=text("Сборка выполняется локально. Этапы и вывод компилятора появятся ниже.",12,MUTED,false);
        LinearLayout.LayoutParams st=lp();st.topMargin=dp(14);root.addView(status,st);
        root.addView(label("BUILD CONSOLE"));
        consoleTabs=new LinearLayout(this);consoleTabs.setOrientation(0);
        addConsoleTab(consoleTabs,"Problems");addConsoleTab(consoleTabs,"Log");addConsoleTab(consoleTabs,"Steps");
        root.addView(consoleTabs);
        buildLog=text("Ожидание запуска сборки…",12,0xFFC7CBD4,false);
        buildLog.setTypeface(Typeface.create("monospace",Typeface.NORMAL));buildLog.setTextIsSelectable(true);
        buildLog.setPadding(dp(12),dp(12),dp(12),dp(12));
        buildLog.setMinHeight(dp(180));
        GradientDrawable logBg=new GradientDrawable();logBg.setColor(0xFF090B0F);logBg.setCornerRadius(dp(14));buildLog.setBackground(logBg);
        root.addView(buildLog,lp());
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.addView(root);setContentView(scroll);
    }

    private final class SimpleSelection implements AdapterView.OnItemSelectedListener {
        private final Runnable action; SimpleSelection(Runnable r){action=r;}
        public void onItemSelected(AdapterView<?> p,View v,int pos,long id){action.run();}
        public void onNothingSelected(AdapterView<?> p){}
    }
    private Spinner optionsSpinner(String[] values){
        Spinner s=new Spinner(this);
        ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,values);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        s.setAdapter(a);
        LinearLayout.LayoutParams p=lp();p.bottomMargin=dp(10);s.setLayoutParams(p);
        return s;
    }
    private Spinner spinner(){
        Spinner s=new Spinner(this);ArrayAdapter<String>a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,androidVersions);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);
        LinearLayout.LayoutParams p=lp();p.bottomMargin=dp(10);s.setLayoutParams(p);return s;
    }
    private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    private LinearLayout.LayoutParams lp(){return new LinearLayout.LayoutParams(-1,-2);}
    private TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setTypeface(Typeface.create("monospace",bold?Typeface.BOLD:Typeface.NORMAL));return t;}
    private TextView label(String s){TextView t=text("// "+s,11,ACCENT,true);LinearLayout.LayoutParams p=lp();p.topMargin=dp(18);p.bottomMargin=dp(8);t.setLayoutParams(p);return t;}
    private EditText field(String hint){EditText e=new EditText(this);e.setTypeface(Typeface.MONOSPACE);e.setSingleLine(true);e.setTextSize(14);e.setTextColor(TEXT);e.setHintTextColor(MUTED);e.setHint(hint);e.setPadding(dp(15),dp(11),dp(15),dp(11));GradientDrawable d=new GradientDrawable();d.setColor(SURFACE);d.setCornerRadius(dp(5));d.setStroke(dp(1),0xFF293729);e.setBackground(d);LinearLayout.LayoutParams p=lp();p.bottomMargin=dp(10);e.setLayoutParams(p);return e;}
    private Button button(String s){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(14);b.setTextColor(0xFF241A35);b.setTypeface(null,Typeface.BOLD);GradientDrawable d=new GradientDrawable();d.setColor(ACCENT);d.setCornerRadius(dp(5));b.setBackground(d);b.setPadding(dp(18),dp(8),dp(18),dp(8));return b;}

    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null)return;
        if(request==REQ_SPLASH){
            try(InputStream in=getContentResolver().openInputStream(data.getData());ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){out.write(b,0,n);if(out.size()>10*1024*1024)throw new IOException("Заставка превышает 10 МБ");}
                splashImage=out.toByteArray();
                status.setText("Заставка выбрана · "+splashImage.length+" байт");
            }catch(Exception e){showError(e);}
        }
        if(request==REQ_HTML){
            try(InputStream in=getContentResolver().openInputStream(data.getData());ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){out.write(b,0,n);if(out.size()>20*1024*1024)throw new IOException("HTML превышает 20 МБ");}
                html=out.toByteArray();url.setText("");source.setText("HTML выбран · "+html.length+" байт");
            }catch(Exception e){showError(e);}
        }
    }

    private void startBuild(){
        String appName=name.getText().toString().trim(),packageName=pkg.getText().toString().trim();
        String ver=versionName.getText().toString().trim(),urlValue=url.getText().toString().trim();
        int vc,min=apis[minSdk.getSelectedItemPosition()],target=apis[targetSdk.getSelectedItemPosition()];
        try{vc=Integer.parseInt(versionCode.getText().toString().trim());}catch(Exception e){versionCode.setError("Нужно целое число");return;}
        if(appName.isEmpty()){name.setError("Укажи название");return;}
        if(!packageName.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*){1,}")){pkg.setError("Например: app.example.site");return;}
        if(ver.isEmpty()){versionName.setError("Укажи версию");return;}
        if(vc<1){versionCode.setError("Минимум 1");return;}
        if(min>target){status.setText("Target SDK не может быть ниже Minimum SDK");return;}
        if(html==null&&(urlValue.isEmpty()||!urlValue.matches("https://[^\\s]+"))){url.setError("Укажи HTTPS URL или выбери HTML");return;}
        LocalApkBuilder.Config c=new LocalApkBuilder.Config();c.appName=appName;c.packageName=packageName;c.versionName=ver;c.versionCode=vc;c.minSdk=min;c.targetSdk=target;c.sourceUrl=urlValue;c.html=html==null?null:html.clone();c.splashImage=splashImage==null?null:splashImage.clone();String[] dims=virtualSize.getSelectedItem().toString().split(" × ");c.virtualWidth=Integer.parseInt(dims[0].trim());c.virtualHeight=Integer.parseInt(dims[1].trim());c.orientation=orientation.getSelectedItemPosition();
        ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(pkg.getWindowToken(),0);
        logLines.clear();problemLines.clear();stepLines.clear();
        buildLog.setText("");
        appendBuildLog("BUILD","INFO","Starting on-device build for " + c.appName);
        buildButton.setEnabled(false);buildButton.setAlpha(0.55f);buildProgress.setVisibility(View.VISIBLE);
        status.setText("Выполняется сборка на устройстве…");
        if(Build.VERSION.SDK_INT<29 && checkSelfPermission("android.permission.WRITE_EXTERNAL_STORAGE")!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{"android.permission.WRITE_EXTERNAL_STORAGE"},REQ_STORAGE);
            status.setText("Разреши доступ к файлам для сохранения в Downloads.");
            buildButton.setEnabled(true);buildButton.setAlpha(1f);buildProgress.setVisibility(View.GONE);
            return;
        }
        worker.execute(()->{
            try {
                File out=new LocalApkBuilder(this).build(c, (task, level, message) -> appendBuildLog(task, level, message));
                readyApk=out;
                String saved=saveToDownloads(out,safe(appName)+".apk");
                runOnUiThread(()->{
                    status.setText("APK проверен и сохранён: Downloads/"+saved);
                    appendBuildLog("BUILD","SUCCESS","Saved to Downloads/"+saved);
                    buildButton.setEnabled(true);buildButton.setAlpha(1f);buildProgress.setVisibility(View.GONE);
                });
            } catch (Throwable error) {
                // ECJ on Android can fail during class initialization with a
                // LinkageError. Catching Exception does not catch that family,
                // so it used to escape the worker and terminate the app.
                if (error instanceof VirtualMachineError) throw (VirtualMachineError) error;
                if (error instanceof ThreadDeath) throw (ThreadDeath) error;
                runOnUiThread(()->{buildButton.setEnabled(true);buildButton.setAlpha(1f);buildProgress.setVisibility(View.GONE);appendBuildLog("BUILD","ERROR",error.toString());showError(error);});
            }
        });
    }
    private String saveToDownloads(File source,String fileName)throws IOException{
        if(Build.VERSION.SDK_INT>=29){
            ContentValues values=new ContentValues();
            values.put(MediaStore.Downloads.DISPLAY_NAME,fileName);
            values.put(MediaStore.Downloads.MIME_TYPE,"application/vnd.android.package-archive");
            values.put(MediaStore.Downloads.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS);
            values.put(MediaStore.Downloads.IS_PENDING,1);
            Uri uri=getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);
            if(uri==null)throw new IOException("MediaStore could not create Downloads entry");
            boolean complete=false;
            try{
                try(InputStream in=new FileInputStream(source);OutputStream out=getContentResolver().openOutputStream(uri,"w")){
                    if(out==null)throw new IOException("Cannot open Downloads output stream");
                    byte[] buffer=new byte[16384];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
                    out.flush();
                }
                ContentValues done=new ContentValues();done.put(MediaStore.Downloads.IS_PENDING,0);
                getContentResolver().update(uri,done,null,null);
                complete=true;
                return fileName;
            }finally{if(!complete)getContentResolver().delete(uri,null,null);}
        }
        File directory=Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        if(!directory.exists()&&!directory.mkdirs())throw new IOException("Cannot create Downloads directory");
        File destination=new File(directory,fileName);
        try(InputStream in=new FileInputStream(source);OutputStream out=new FileOutputStream(destination)){
            byte[] buffer=new byte[16384];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
        }
        return fileName;
    }
    private void addConsoleTab(LinearLayout row,String title) {
        Button tab=button(title);tab.setTextSize(12);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(2),0,dp(2),dp(6));row.addView(tab,p);
        tab.setOnClickListener(v->{activeConsoleTab=title;renderConsole();});
    }
    private void appendBuildLog(String task,String level,String message) {
        runOnUiThread(() -> {
            String line="["+level+"] "+task+"  "+message;
            logLines.add(line);
            if("ERROR".equals(level)||"WARN".equals(level))problemLines.add(line);
            if(message.startsWith("> Task")||message.startsWith("< "))stepLines.add(line);
            renderConsole();
        });
    }
    private void renderConsole() {
        if(buildLog==null)return;
        java.util.List<String> source="Problems".equals(activeConsoleTab)?problemLines:"Steps".equals(activeConsoleTab)?stepLines:logLines;
        StringBuilder output=new StringBuilder();
        for(String line:source)output.append(line).append("\n");
        buildLog.setText(output.length()==0?("Problems".equals(activeConsoleTab)?"No problems.":"Steps".equals(activeConsoleTab)?"Waiting for build…":"Build log is empty."):output.toString());
    }
    private String safe(String s){return s.replaceAll("[^A-Za-z0-9._-]","_");}
    private void showError(Throwable error) {
        StringWriter trace = new StringWriter();
        error.printStackTrace(new PrintWriter(trace));
        String details = trace.toString();
        Throwable root = error;
        while (root.getCause() != null && root.getCause() != root) root = root.getCause();
        String message = root.getClass().getSimpleName()
                + (root.getMessage() == null ? "" : ": " + root.getMessage());
        status.setText("Сборка остановлена: " + message + " · нажми для подробностей");
        status.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Диагностика webuild")
                .setMessage(details)
                .setPositiveButton("Закрыть", null)
                .setNeutralButton("Копировать", (dialog, which) -> {
                    ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (clipboard != null) clipboard.setPrimaryClip(ClipData.newPlainText("webuild error", details));
                })
                .show());
        try (FileOutputStream out = new FileOutputStream(new File(getFilesDir(), "last-build-error.txt"))) {
            out.write(details.getBytes("UTF-8"));
        } catch (IOException ignored) { }
    }
    @Override protected void onDestroy(){worker.shutdownNow();super.onDestroy();}
}
