package io.github.breezewind.mori;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.content.FileProvider;
import androidx.core.widget.NestedScrollView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

public final class MainActivity extends Activity {
    private static final int PICK_APK = 101;
    private static final long MAX_APK_BYTES = 128L * 1024L * 1024L;
    private TextView status;
    private Button importButton;
    private Button retryButton;
    private boolean copying;
    private CountDownTimer timer;
    private Attachments attachments;
    private MobileChat chat;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        SharedPreferences notes = getSharedPreferences("mori-local", MODE_PRIVATE);
        LinearLayout conversation = new LinearLayout(this);
        conversation.setOrientation(LinearLayout.VERTICAL);
        conversation.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xffd9f2ef,0xfff6f9f8,0xffeff4f4}));
        getWindow().setStatusBarColor(0xff302d68);
        getWindow().setNavigationBarColor(0xffeeeefe);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        conversation.setPadding(dp(16), dp(10), dp(16), dp(8));
        conversation.setOnApplyWindowInsetsListener((v, insets) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets b = insets.getInsets(WindowInsets.Type.systemBars() |
                    WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(dp(16)+b.left, dp(8)+b.top, dp(16)+b.right, dp(6)+b.bottom);
            }
            return insets;
        });
        setContentView(conversation);
        PetPortrait portrait = new PetPortrait(this);
        NestedScrollView scroll = new NestedScrollView(this);
        LinearLayout tools = new LinearLayout(this);
        tools.setOrientation(LinearLayout.VERTICAL);
        tools.setPadding(dp(20), dp(12), dp(20), dp(16));
        scroll.addView(tools);
        status = new TextView(this);
        status.setTextColor(0xff4e4266);
        status.setGravity(Gravity.CENTER);
        status.setText("Mori " + installed().versionName);
        tools.addView(status);

        EditText note = new EditText(this);
        note.setHint("写一条备忘");
        note.setText(notes.getString("note", ""));
        tools.addView(note);
        Button save = button(tools, "保存到手机");
        save.setOnClickListener(view -> {
            boolean ok = notes.edit().putString("note", note.getText().toString()).commit();
            status.setText(ok ? "备忘已保存。" : "保存失败。");
        });

        if (BuildConfig.FOCUS_TIMER) {
            Button focus = button(tools, "开始 10 秒专注体验");
            focus.setOnClickListener(view -> {
                focus.setEnabled(false);
                timer = new CountDownTimer(10_000, 1_000) {
                    @Override public void onTick(long remaining) {
                        focus.setText("专注剩余 " + ((remaining + 999) / 1000) + " 秒");
                    }
                    @Override public void onFinish() {
                        timer = null;
                        focus.setText("再来 10 秒");
                        focus.setEnabled(true);
                        status.setText("专注时间到了。");
                        Vibrator vibrator = getSystemService(Vibrator.class);
                        if (vibrator != null && vibrator.hasVibrator()) {
                            vibrator.vibrate(VibrationEffect.createOneShot(220, VibrationEffect.DEFAULT_AMPLITUDE));
                        }
                    }
                };
                timer.start();
            });
        }

        importButton = button(tools, "选择新版 APK");
        importButton.setOnClickListener(view -> {
            Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            picker.addCategory(Intent.CATEGORY_OPENABLE);
            picker.setType("*/*");
            startActivityForResult(picker, PICK_APK);
        });
        retryButton = button(tools, "继续安装已选版本");
        retryButton.setVisibility(pending().isFile() ? View.VISIBLE : View.GONE);
        retryButton.setOnClickListener(view -> offerInstall());
        LinearLayout fileTools = new LinearLayout(this);
        fileTools.setOrientation(LinearLayout.VERTICAL);
        tools.addView(fileTools);
        attachments = new Attachments(this, fileTools);
        chat = new MobileChat(this, conversation, attachments, portrait, scroll);
    }

    @Override protected void onResume() {
        super.onResume();
        if (chat != null) chat.foreground(true);
    }

    @Override protected void onPause() {
        if (chat != null) chat.foreground(false);
        super.onPause();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(requestCode, permissions, grants);
        if (chat != null && requestCode == VoiceChat.MICROPHONE_PERMISSION) {
            chat.microphonePermission(grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED);
        }
    }

    @Override protected void onDestroy() {
        if (timer != null) timer.cancel();
        if (chat != null) chat.close();
        if (attachments != null) attachments.close();
        super.onDestroy();
    }

    int dp(int size) {
        return Math.round(size * getResources().getDisplayMetrics().density);
    }

    private Button button(LinearLayout parent, String label) {
        Button button = new Button(this);
        button.setText(label);
        parent.addView(button);
        return button;
    }

    private PackageInfo installed() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    private File pending() { return new File(new File(getCacheDir(), "mori-updates"), "pending.apk"); }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK_APK || result != RESULT_OK || data == null || data.getData() == null || copying) return;
        Uri uri = data.getData();
        if (!"content".equals(uri.getScheme())) return;
        copying = true;
        importButton.setEnabled(false);
        retryButton.setEnabled(false);
        status.setText("正在核对更新包…");
        new Thread(() -> {
            File target = pending();
            try {
                File directory = target.getParentFile();
                if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("无法建立缓存目录。");
                try (InputStream in = getContentResolver().openInputStream(uri);
                     FileOutputStream out = new FileOutputStream(target)) {
                    if (in == null) throw new IOException("无法读取这个文件。");
                    byte[] buffer = new byte[65536];
                    long total = 0;
                    for (int count; (count = in.read(buffer)) != -1; ) {
                        total += count;
                        if (total > MAX_APK_BYTES) throw new IOException("安装包超过 128 MB。");
                        out.write(buffer, 0, count);
                    }
                }
                validateUpdate(target);
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    finishCopy();
                    offerInstall();
                });
            } catch (IOException | RuntimeException e) {
                target.delete();
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    finishCopy();
                    status.setText(e instanceof IOException ? e.getMessage() : "无法读取安装包。");
                });
            }
        }, "mori-apk-import").start();
    }

    private void finishCopy() {
        copying = false;
        importButton.setEnabled(true);
        retryButton.setEnabled(true);
        retryButton.setVisibility(pending().isFile() ? View.VISIBLE : View.GONE);
    }

    private void validateUpdate(File file) throws IOException {
        PackageInfo current = installed();
        PackageInfo update = getPackageManager().getPackageArchiveInfo(
            file.getAbsolutePath(), PackageManager.GET_SIGNING_CERTIFICATES);
        if (update == null || !getPackageName().equals(update.packageName))
            throw new IOException("这不是 Mori 的安装包。");
        if (update.getLongVersionCode() <= current.getLongVersionCode())
            throw new IOException("请选择版本号更高的安装包。");
        if (update.signingInfo == null || current.signingInfo == null ||
            !Arrays.equals(update.signingInfo.getApkContentsSigners(), current.signingInfo.getApkContentsSigners()))
            throw new IOException("安装包与当前 Mori 的签名不同。");
    }

    void notice(String message){
        if(!isDestroyed() && !isFinishing())
            android.widget.Toast.makeText(this,message,android.widget.Toast.LENGTH_LONG).show();
    }

    void confirmUpdate(java.net.URI file,String version,long code,long size,String digest){
        if(isFinishing() || isDestroyed()) return;
        if(copying){notice("正在处理安装包，请稍候。");return;}
        if(size<=0 || size>MAX_APK_BYTES || !digest.matches("[0-9a-f]{64}")){
            notice("更新信息异常。");return;
        }
        new android.app.AlertDialog.Builder(this).setTitle("发现新版 "+version)
            .setMessage("当前版本 "+BuildConfig.VERSION_NAME+"\n下载大小约 "+((size+999999)/1000000)+" MB。校验通过后将打开系统安装器。")
            .setNegativeButton("稍后",null)
            .setPositiveButton("下载并安装",(d,i)->downloadUpdate(file,code,size,digest)).show();
    }

    private void downloadUpdate(java.net.URI file,long code,long size,String digest){
        if(copying) return;
        copying=true;
        importButton.setEnabled(false);
        retryButton.setEnabled(false);
        android.app.ProgressDialog progress=new android.app.ProgressDialog(this);
        progress.setProgressStyle(android.app.ProgressDialog.STYLE_HORIZONTAL);
        progress.setTitle("正在下载更新");
        progress.setCancelable(false);
        java.util.concurrent.atomic.AtomicBoolean cancel=new java.util.concurrent.atomic.AtomicBoolean();
        progress.setButton(android.app.Dialog.BUTTON_NEGATIVE,"取消",(d,i)->cancel.set(true));
        progress.show();
        new Thread(()->{
            File part=null;
            javax.net.ssl.HttpsURLConnection c=null;
            boolean ok=false;
            try{
                pending().getParentFile().mkdirs();
                part=File.createTempFile("update-", ".apk",pending().getParentFile());
                java.security.MessageDigest sha=java.security.MessageDigest.getInstance("SHA-256");
                c=(javax.net.ssl.HttpsURLConnection)file.toURL().openConnection();
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(10000);
                c.setReadTimeout(25000);
                if(c.getResponseCode()!=200) throw new IOException();
                long total=0;
                int last=-1;
                try(InputStream in=c.getInputStream(); FileOutputStream out=new FileOutputStream(part)){
                    byte[] buf=new byte[65536];
                    for(int n;(n=in.read(buf))!=-1;){
                        total+=n;
                        if(cancel.get() || isDestroyed() || total>size) throw new IOException();
                        sha.update(buf,0,n);
                        out.write(buf,0,n);
                        int percent=(int)(total*100/size);
                        if(percent!=last){
                            last=percent;
                            runOnUiThread(()->progress.setProgress(percent));
                        }
                    }
                }
                String actual=String.format(java.util.Locale.ROOT,"%064x",new java.math.BigInteger(1,sha.digest()));
                if(total!=size || !actual.equals(digest)) throw new IOException();
                PackageInfo pkg=getPackageManager().getPackageArchiveInfo(part.getPath(),0);
                if(pkg==null || pkg.getLongVersionCode()!=code) throw new IOException();
                validateUpdate(part);
                if(cancel.get() || !part.renameTo(pending())) throw new IOException();
                ok=true;
            }catch(Exception ignored){
                if(!cancel.get()) runOnUiThread(()->notice("下载或校验失败，请重新检查更新。"));
            }finally{
                if(c!=null) c.disconnect();
                if(!ok && part!=null) part.delete();
                boolean install=ok;
                runOnUiThread(()->{
                    if(isDestroyed() || isFinishing()) return;
                    progress.dismiss();
                    finishCopy();
                    if(install && !cancel.get()) offerInstall();
                });
            }
        },"mori-download").start();
    }

    private void offerInstall() { offerInstall(pending()); }

    void offerInstall(File apk) {
        if (isFinishing() || isDestroyed()) return;
        try {
            validateUpdate(apk);
            if (!getPackageManager().canRequestPackageInstalls()) {
                notice("授权后返回设置 → 备忘、文件与版本更新 → 继续安装已选版本");
                startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                         Uri.parse("package:" + getPackageName())));
                return;
            }
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".updates", apk);
            Intent install = new Intent(Intent.ACTION_VIEW);
            install.setDataAndType(uri, "application/vnd.android.package-archive");
            install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(install);
        } catch (IOException | RuntimeException e) {
            String message = e instanceof IOException ? e.getMessage() : "系统安装器无法打开。";
            status.setText(message);
            android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_LONG).show();
        }
    }
}
