package io.github.breezewind.mori;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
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
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.core.content.FileProvider;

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
        ScrollView scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(24), dp(36), dp(24), dp(24));
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                content.setPadding(dp(24) + bars.left, dp(20) + bars.top,
                                   dp(24) + bars.right, dp(24) + bars.bottom);
            }
            return insets;
        });
        content.setBackgroundColor(0xfff3effa);
        scroll.addView(content);
        setContentView(scroll);

        TextView title = new TextView(this);
        title.setText("Mori · 大肥鱼");
        title.setTextSize(30);
        title.setTextColor(0xff2f2341);
        content.addView(title);
        ImageView art = new ImageView(this);
        try (InputStream stream = getAssets().open("mori.webp")) {
            art.setImageDrawable(Drawable.createFromStream(stream, null));
        } catch (IOException ignored) { }
        art.setScaleType(ImageView.ScaleType.FIT_CENTER);
        art.setContentDescription("Mori，点一下打招呼");
        content.addView(art, new LinearLayout.LayoutParams(-1, dp(250)));
        art.setOnClickListener(view -> status.setText("嗨，我在。"));

        status = new TextView(this);
        status.setTextColor(0xff4e4266);
        status.setGravity(Gravity.CENTER);
        status.setText("手机离线原型 · 版本 " + installed().versionName);
        content.addView(status);

        EditText note = new EditText(this);
        note.setHint("写一条备忘");
        note.setText(notes.getString("note", ""));
        content.addView(note);
        Button save = button(content, "保存到手机");
        save.setOnClickListener(view -> {
            boolean ok = notes.edit().putString("note", note.getText().toString()).commit();
            status.setText(ok ? "备忘已保存。" : "保存失败。");
        });

        if (BuildConfig.FOCUS_TIMER) {
            Button focus = button(content, "开始 10 秒专注体验");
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

        importButton = button(content, "选择新版 APK");
        importButton.setOnClickListener(view -> {
            Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            picker.addCategory(Intent.CATEGORY_OPENABLE);
            picker.setType("*/*");
            startActivityForResult(picker, PICK_APK);
        });
        retryButton = button(content, "继续安装已选版本");
        retryButton.setVisibility(pending().isFile() ? View.VISIBLE : View.GONE);
        retryButton.setOnClickListener(view -> offerInstall());
        LinearLayout conversation = new LinearLayout(this);
        conversation.setOrientation(LinearLayout.VERTICAL);
        content.addView(conversation);
        LinearLayout fileTools = new LinearLayout(this);
        fileTools.setOrientation(LinearLayout.VERTICAL);
        content.addView(fileTools);
        attachments = new Attachments(this, fileTools);
        chat = new MobileChat(this, conversation, attachments);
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

    private int dp(int size) {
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

    private void offerInstall() { offerInstall(pending()); }

    void offerInstall(File apk) {
        if (isFinishing() || isDestroyed()) return;
        try {
            validateUpdate(apk);
            if (!getPackageManager().canRequestPackageInstalls()) {
                status.setText("允许 Mori 发起安装后，返回并再次点击安装。");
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
