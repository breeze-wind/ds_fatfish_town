package io.github.breezewind.mori;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.text.InputType;
import android.view.View;
import android.webkit.MimeTypeMap;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.VideoView;
import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONException;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;

final class Attachments {
    private static final long MAX_FILE = 128L * 1024 * 1024;
    private static final long MAX_PREVIEW = 24L * 1024 * 1024;
    private static final int MAX_CARDS = 12;
    private static final int MAX_TEXT = 256 * 1024;
    private static final int MAX_BITMAP_EDGE = 1400;
    private final MainActivity host;
    private final LinearLayout cards;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final SharedPreferences preferences;
    private final JSONArray history;
    private boolean closed;

    Attachments(MainActivity host, LinearLayout parent) {
        this.host = host;
        preferences = host.getSharedPreferences("mori-attachments", MainActivity.MODE_PRIVATE);
        JSONArray loaded;
        try { loaded = new JSONArray(preferences.getString("cards", "[]")); }
        catch (JSONException e) { loaded = new JSONArray(); }
        history = loaded;

        TextView heading = text("附件试用");
        heading.setTextSize(21);
        parent.addView(heading);
        TextView hint = text("添加 HTTPS 链接，试用未来聊天里的附件卡。");
        parent.addView(hint);

        EditText link = new EditText(host);
        link.setHint("https://…/文件");
        link.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        link.setSingleLine();
        parent.addView(link);

        Button add = button("添加附件");
        add.setOnClickListener(view -> {
            try {
                if (addCard(link.getText().toString().trim())) link.setText("");
            } catch (IllegalArgumentException e) { hint.setText(e.getMessage()); }
        });
        parent.addView(add);

        cards = new LinearLayout(host);
        cards.setOrientation(LinearLayout.VERTICAL);
        parent.addView(cards);
        for (int i = 0; i < history.length() && i < MAX_CARDS; i++) {
            try { addRow(cards, parse(history.getString(i)), true); } catch (IllegalArgumentException | JSONException ignored) { }
        }
    }

    // Reuse this entry when an authenticated conversation receives an attachment.
    boolean addCard(String link) {
        Item item = parse(link);
        for (int i = 0; i < history.length(); i++) {
            if (link.equals(history.optString(i))) return true;
        }
        if (history.length() >= MAX_CARDS) throw new IllegalArgumentException("附件已满，请移除不需要的卡片。");
        history.put(link);
        saveHistory();
        addRow(cards, item, true);
        return true;
    }

    private void saveHistory() { preferences.edit().putString("cards", history.toString()).apply(); }

    void addMessageCard(LinearLayout parent, String link, String name, String mime, String stableKey) {
        Item original = parse(link);
        String safe = safeName(name);
        if (!mime.matches("[A-Za-z0-9.+_-]+/[A-Za-z0-9.+_-]+")) mime = original.mime;
        if (safe.toLowerCase(Locale.ROOT).endsWith(".apk")) mime = "application/vnd.android.package-archive";
        addRow(parent, new Item(link, original.url, safe, mime, hash(stableKey)), false);
    }

    private void addRow(LinearLayout parent, Item item, boolean removable) {
        LinearLayout row = new LinearLayout(host);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(12), dp(8), dp(12), dp(10));
        row.setBackgroundColor(0xffe9e1f4);
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(-1, -2);
        size.setMargins(0, dp(10), 0, dp(8));
        parent.addView(row, size);

        row.addView(text(item.name));
        File local = new File(new File(new File(host.getFilesDir(), "attachments"), item.key), item.name);
        TextView state = text(local.isFile() ? "已下载 · 可直接打开" : "来源：" + item.url.getHost());
        row.addView(state);

        LinearLayout tools = new LinearLayout(host);
        tools.setOrientation(LinearLayout.VERTICAL);
        row.addView(tools);
        Button preview = button("预览");
        preview.setVisibility(item.previewable() ? View.VISIBLE : View.GONE);
        tools.addView(preview);

        Button download = button("下载到 Mori");
        download.setVisibility(local.isFile() ? View.GONE : View.VISIBLE);
        tools.addView(download);

        Button open = button(item.isApk() ? "安装更新" : "打开");
        open.setVisibility(local.isFile() ? View.VISIBLE : View.GONE);
        open.setOnClickListener(view -> {
            if (item.isApk()) host.offerInstall(local);
            else openExternal(local, item.mime, false, state);
        });
        tools.addView(open);

        Button share = button("分享");
        share.setVisibility(local.isFile() ? View.VISIBLE : View.GONE);
        share.setOnClickListener(view -> openExternal(local, item.mime, true, state));
        tools.addView(share);

        Button remove = button("移除附件");
        tools.addView(remove);
        if (!removable) remove.setVisibility(View.GONE);
        remove.setOnClickListener(view -> new AlertDialog.Builder(host)
            .setMessage("移除这张卡片及 Mori 保存的副本？")
            .setNegativeButton("取消", null)
            .setPositiveButton("移除", (dialog, which) -> {
                if (local.isFile() && !local.delete()) {
                    state.setText("无法删除下载文件。");
                    return;
                }
                for (int i = 0; i < history.length(); i++) {
                    if (item.link.equals(history.optString(i))) { history.remove(i); break; }
                }
                saveHistory();
                parent.removeView(row);
            }).show());

        download.setOnClickListener(view -> {
            controls(false, download, preview, remove);
            state.setText("正在下载…");
            worker.execute(() -> {
                try {
                    File directory = local.getParentFile();
                    if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException();
                    File part = File.createTempFile("download-", ".part", host.getCacheDir());
                    try {
                        transfer(item, part, MAX_FILE);
                        if (!part.renameTo(local)) throw new IOException();
                    } finally { part.delete(); }
                    ui(() -> {
                        state.setText("已下载 · 点击这张卡片上的按钮打开");
                        download.setVisibility(View.GONE);
                        open.setVisibility(View.VISIBLE);
                        share.setVisibility(View.VISIBLE);
                    });
                } catch (IOException | RuntimeException e) {
                    ui(() -> state.setText("下载失败，请检查链接、网络和剩余空间。单个文件上限 128 MB。"));
                } finally { ui(() -> controls(true, download, preview, remove)); }
            });
        });

        preview.setOnClickListener(view -> {
            if (item.streamable()) {
                showMedia(local.isFile() ? fileUri(local) : Uri.parse(item.link), item, state);
                return;
            }
            controls(false, download, preview, remove);
            state.setText("正在加载预览…");
            worker.execute(() -> {
                File temp = null;
                try {
                    File source = local;
                    if (!local.isFile()) {
                        temp = File.createTempFile("preview-", ".tmp", host.getCacheDir());
                        transfer(item, temp, item.isText() ? MAX_TEXT : MAX_PREVIEW);
                        source = temp;
                    }
                    if (item.isText()) {
                        if (source.length() > MAX_TEXT) throw new IOException();
                        String text = new String(java.nio.file.Files.readAllBytes(source.toPath()), StandardCharsets.UTF_8);
                        ui(() -> {
                            previewReady(local, state);
                            ScrollView scroller = new ScrollView(host);
                            TextView body = text(text);
                            body.setTextIsSelectable(true);
                            body.setPadding(dp(20), dp(12), dp(20), dp(12));
                            scroller.addView(body);
                            new AlertDialog.Builder(host).setTitle(item.name).setView(scroller)
                                .setPositiveButton("关闭", null).show();
                        });
                    } else {
                        Bitmap bitmap = item.isPdf() ? pdfCover(source) : image(source);
                        if (bitmap == null) throw new IOException();
                        ui(() -> {
                            previewReady(local, state);
                            ImageView image = new ImageView(host);
                            image.setAdjustViewBounds(true);
                            image.setMaxHeight(dp(560));
                            image.setImageBitmap(bitmap);
                            new AlertDialog.Builder(host).setTitle(item.isPdf() ? item.name + " · 第 1 页" : item.name)
                                .setView(image).setPositiveButton("关闭", null).show();
                        });
                    }
                } catch (IOException | RuntimeException e) {
                    ui(() -> state.setText("无法预览，请下载后直接用其他应用打开。"));
                } finally {
                    if (temp != null) temp.delete();
                    ui(() -> controls(true, download, preview, remove));
                }
            });
        });
    }

    private static void previewReady(File local, TextView state) {
        state.setText(local.isFile() ? "已下载 · 可直接打开" : "预览已加载 · 尚未下载到附件");
    }

    private void showMedia(Uri uri, Item item, TextView state) {
        VideoView video = new VideoView(host);
        LinearLayout media = new LinearLayout(host);
        media.setOrientation(LinearLayout.VERTICAL);
        media.addView(video, new LinearLayout.LayoutParams(-1, dp(260)));
        MediaController controller = new MediaController(host);
        controller.setAnchorView(video);
        video.setMediaController(controller);
        AlertDialog dialog = new AlertDialog.Builder(host).setTitle(item.name).setView(media)
            .setPositiveButton("关闭", null).create();
        dialog.setOnDismissListener(ignored -> video.stopPlayback());
        video.setOnErrorListener((player, what, extra) -> {
            state.setText("系统播放器无法播放，请下载后用其他应用打开。");
            dialog.dismiss();
            return true;
        });
        dialog.show();
        video.setVideoURI(uri);
        video.start();
    }

    private Uri fileUri(File file) {
        return FileProvider.getUriForFile(host, host.getPackageName() + ".updates", file);
    }

    private void openExternal(File file, String mime, boolean share, TextView state) {
        if (!file.isFile()) { state.setText("文件不在了，请重新下载。"); return; }
        try {
            Uri uri = fileUri(file);
            Intent intent = new Intent(share ? Intent.ACTION_SEND : Intent.ACTION_VIEW);
            if (share) intent.setType(mime).putExtra(Intent.EXTRA_STREAM, uri);
            else intent.setDataAndType(uri, mime);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            host.startActivity(Intent.createChooser(intent, share ? "分享附件" : "打开附件"));
        } catch (RuntimeException e) { state.setText("没有找到可打开此文件的应用。"); }
    }

    private static void transfer(Item item, File target, long limit) throws IOException {
        HttpsURLConnection connection = (HttpsURLConnection) item.url.toURL().openConnection();
        connection.setConnectTimeout(12_000);
        connection.setReadTimeout(15_000);
        connection.setInstanceFollowRedirects(false);
        try {
            if (connection.getResponseCode() != 200 || connection.getContentLengthLong() > limit) throw new IOException();
            try (InputStream in = connection.getInputStream(); FileOutputStream out = new FileOutputStream(target)) {
                byte[] bytes = new byte[65536];
                long total = 0;
                for (int count; (count = in.read(bytes)) != -1; ) {
                    total += count;
                    if (total > limit) throw new IOException();
                    out.write(bytes, 0, count);
                }
                if (total == 0) throw new IOException();
            }
        } finally { connection.disconnect(); }
    }

    private static Bitmap image(File file) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        if (options.outWidth < 1 || options.outHeight < 1) return null;
        options.inSampleSize = 1;
        while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > MAX_BITMAP_EDGE) {
            options.inSampleSize *= 2;
        }
        options.inJustDecodeBounds = false;
        return BitmapFactory.decodeFile(file.getAbsolutePath(), options);
    }

    private static Bitmap pdfCover(File file) throws IOException {
        ParcelFileDescriptor fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
        PdfRenderer renderer;
        try { renderer = new PdfRenderer(fd); }
        catch (IOException | RuntimeException e) { fd.close(); throw e; }
        try (PdfRenderer owned = renderer; PdfRenderer.Page page = owned.openPage(0)) {
            float scale = Math.min(1f, MAX_BITMAP_EDGE / (float) Math.max(page.getWidth(), page.getHeight()));
            Bitmap bitmap = Bitmap.createBitmap(Math.max(1, (int) (page.getWidth() * scale)),
                Math.max(1, (int) (page.getHeight() * scale)), Bitmap.Config.ARGB_8888);
            bitmap.eraseColor(Color.WHITE);
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            return bitmap;
        }
    }

    private static Item parse(String link) {
        if (link.length() > 2048) throw new IllegalArgumentException("附件链接过长。");
        URI url;
        try { url = URI.create(link); } catch (IllegalArgumentException e) { throw new IllegalArgumentException("请输入有效的 HTTPS 链接。"); }
        if (!"https".equalsIgnoreCase(url.getScheme()) || url.getHost() == null
            || url.getRawUserInfo() != null || url.getFragment() != null) {
            throw new IllegalArgumentException("附件只接受 HTTPS 直链。");
        }
        String path = url.getPath();
        String name = safeName(path.substring(path.lastIndexOf('/') + 1));
        String extension = name.lastIndexOf('.') < 0 ? "" : name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension);
        if ("apk".equals(extension)) mime = "application/vnd.android.package-archive";
        if ("pdf".equals(extension)) mime = "application/pdf";
        return new Item(link, url, name, mime == null ? "application/octet-stream" : mime, hash(link));
    }

    private static String safeName(String raw) {
        String name = raw.replaceAll("[\\p{Cntrl}\\\\/:*?\"<>|]", "_");
        if (name.isEmpty() || name.equals(".") || name.equals("..") || name.length() > 75) name = "附件";
        return name;
    }

    private static String hash(String link) {
        try {
            byte[] data = MessageDigest.getInstance("SHA-256").digest(link.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder();
            for (byte b : data) result.append(String.format(Locale.ROOT, "%02x", b & 255));
            return result.toString();
        } catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
    }

    private static final class Item {
        final String link, name, mime, key;
        final URI url;
        Item(String link, URI url, String name, String mime, String key) {
            this.link = link; this.url = url; this.name = name; this.mime = mime; this.key = key;
        }
        boolean isApk() { return mime.equals("application/vnd.android.package-archive"); }
        boolean isPdf() { return mime.equals("application/pdf"); }
        boolean isText() { return mime.startsWith("text/") || mime.equals("application/json"); }
        boolean streamable() { return mime.startsWith("video/") || mime.startsWith("audio/"); }
        boolean previewable() { return streamable() || isPdf() || isText() || mime.startsWith("image/"); }
    }

    void close() { closed = true; worker.shutdownNow(); }
    private void ui(Runnable callback) { host.runOnUiThread(() -> { if (!closed) callback.run(); }); }
    private static void controls(boolean enabled, Button... buttons) { for (Button button : buttons) button.setEnabled(enabled); }
    private int dp(int dp) { return Math.round(dp * host.getResources().getDisplayMetrics().density); }
    private TextView text(String value) { TextView v = new TextView(host); v.setText(value); return v; }
    private Button button(String value) { Button b = new Button(host); b.setText(value); return b; }
}
