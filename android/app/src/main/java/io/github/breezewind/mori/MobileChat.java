package io.github.breezewind.mori;

import android.content.SharedPreferences;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;

final class MobileChat {
    private final MainActivity host;
    private final Attachments attachments;
    private final VoiceChat voice;
    private boolean foreground = true;
    private final SharedPreferences settings;
    private final LinearLayout thread;
    private final TextView status;
    private final EditText base, token, compose;
    private final Button connect, send;
    private final ExecutorService network = Executors.newSingleThreadExecutor();
    private boolean closed;

    MobileChat(MainActivity host, LinearLayout root, Attachments attachments) {
        this.host = host;
        this.attachments = attachments;
        settings = host.getSharedPreferences("mori-mobile-connection", MainActivity.MODE_PRIVATE);
        TextView heading = text("和大肥鱼聊天");
        heading.setTextSize(22);
        root.addView(heading);
        status = text("连接你的私人 Mori 服务后，回复和附件会显示在这里。");
        root.addView(status);
        base = field("https://你的 Mori 私有地址", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        token = field("手机连接令牌", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        base.setText(settings.getString("origin", ""));
        token.setText(settings.getString("token", ""));
        root.addView(base);
        root.addView(token);
        connect = button("连接／刷新聊天");
        root.addView(connect);
        thread = new LinearLayout(host);
        thread.setOrientation(LinearLayout.VERTICAL);
        root.addView(thread);
        compose = field("发消息，也可以让她发送附件", InputType.TYPE_CLASS_TEXT);
        root.addView(compose);
        send = button("发送");
        root.addView(send);
        voice = new VoiceChat(host, root, compose, () -> request(true));
        connect.setOnClickListener(view -> request(false));
        send.setOnClickListener(view -> request(true));
        if (base.length() > 0 && token.length() > 0) request(false);
    }

    private void request(boolean write) {
        if (write && voice.isListening()) {
            status.setText("请先说完，再发送。");
            return;
        }
        final URI origin;
        final String secret = token.getText().toString().trim();
        final String draft = compose.getText().toString();
        try {
            origin = URI.create(base.getText().toString().trim());
            if (!"https".equals(origin.getScheme()) || origin.getHost() == null
                || origin.getRawUserInfo() != null || origin.getRawQuery() != null || origin.getRawFragment() != null
                || !(origin.getRawPath().isEmpty() || "/".equals(origin.getRawPath()))
                || !secret.matches("[A-Za-z0-9._~-]{32,256}")) throw new IllegalArgumentException();
        } catch (IllegalArgumentException e) {
            status.setText("请填写 HTTPS 服务地址和有效连接令牌。");
            return;
        }
        if (write && (draft.trim().isEmpty() || draft.codePointCount(0, draft.length()) > 1000)) {
            status.setText("请输入 1 到 1000 字。");
            return;
        }
        boolean readReply = write && voice.takeVoiceTurn();
        setBusy(true);
        status.setText(write ? "大肥鱼正在回复…" : "正在连接…");
        network.execute(() -> {
            try {
                JSONObject result = exchange(origin.resolve("/mobile/chat"), secret, write ? draft.trim() : null);
                JSONArray messages = result.getJSONArray("messages");
                ui(() -> {
                    settings.edit().putString("origin", origin.toString()).putString("token", secret).apply();
                    if (write && compose.getText().toString().equals(draft)) compose.setText("");
                    render(origin, messages);
                    JSONObject engine = result.optJSONObject("engine");
                    String provider = engine == null ? "" : engine.optString("provider");
                    String label = provider.equals("dsh-sdk-local") ? "DSH · 本机推理"
                        : provider.equals("dsh-sdk") ? "DSH · 云端代理"
                        : engine != null && engine.optBoolean("local") ? "本机模型" : "已连接";
                    status.setText(label + " · 附件可以在回复里直接打开");
                    if (readReply && foreground && messages.length() > 0) {
                        JSONObject last = messages.optJSONObject(messages.length() - 1);
                        if (last != null && "assistant".equals(last.optString("role"))) voice.speak(last.optString("content"));
                    }
                });
            } catch (Exception e) {
                ui(() -> status.setText(e instanceof IOException && e.getMessage() != null
                    ? e.getMessage() : "聊天请求未完成，请检查连接后重试。"));
            } finally { ui(() -> setBusy(false)); }
        });
    }

    private JSONObject exchange(URI endpoint, String secret, String message) throws Exception {
        HttpsURLConnection c = (HttpsURLConnection) endpoint.toURL().openConnection();
        c.setConnectTimeout(12000);
        c.setReadTimeout(65000);
        c.setInstanceFollowRedirects(false);
        c.setRequestProperty("Authorization", "Bearer " + secret);
        try {
            if (message != null) {
                byte[] body = new JSONObject().put("message", message).toString().getBytes(StandardCharsets.UTF_8);
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                c.setFixedLengthStreamingMode(body.length);
                try (OutputStream out = c.getOutputStream()) { out.write(body); }
            }
            int code = c.getResponseCode();
            if (code != 200) {
                if (code == 401) throw new IOException("连接令牌无效，或服务还没开启手机聊天。");
                if (code == 404) throw new IOException("请检查私有服务地址和手机聊天角色。");
                if (code == 502) throw new IOException("大肥鱼暂时没有回复，输入已保留。");
                throw new IOException("聊天请求失败（" + code + "），输入已保留。");
            }
            try (InputStream in = c.getInputStream(); ByteArrayOutputStream data = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                for (int count; (count = in.read(buffer)) != -1; ) {
                    if (data.size() + count > 512 * 1024) throw new IOException("聊天记录超过响应限制。");
                    data.write(buffer, 0, count);
                }
                return new JSONObject(new String(data.toByteArray(), StandardCharsets.UTF_8));
            }
        } finally { c.disconnect(); }
    }

    private void render(URI origin, JSONArray messages) {
        thread.removeAllViews();
        for (int i = 0; i < messages.length(); i++) {
            JSONObject entry = messages.optJSONObject(i);
            if (entry == null) continue;
            boolean user = "user".equals(entry.optString("role"));
            TextView label = text((user ? "你：" : "Mori：") + entry.optString("content"));
            label.setTextIsSelectable(true);
            label.setPadding(0, 14, 0, 12);
            thread.addView(label);
            JSONArray files = entry.optJSONArray("attachments");
            if (user || files == null) continue;
            for (int j = 0; j < files.length(); j++) {
                JSONObject file = files.optJSONObject(j);
                if (file == null) continue;
                String id = file.optString("id");
                String path = file.optString("path");
                if (!id.matches("[0-9a-f]{32}") || !path.startsWith("/mobile/files/" + id + "/")) continue;
                try {
                    URI link = origin.resolve(path);
                    if (!origin.getRawAuthority().equals(link.getRawAuthority())
                        || !link.getRawPath().startsWith("/mobile/files/" + id + "/")) continue;
                    attachments.addMessageCard(thread, link.toString(), file.optString("name"),
                        file.optString("mime"), origin.getRawAuthority() + "/" + id);
                } catch (IllegalArgumentException ignored) { }
            }
        }
    }

    private void setBusy(boolean busy) {
        connect.setEnabled(!busy);
        send.setEnabled(!busy);
        base.setEnabled(!busy);
        token.setEnabled(!busy);
        voice.setBusy(busy);
    }
    void microphonePermission(boolean granted) { voice.permissionResult(granted); }
    void foreground(boolean visible) { foreground = visible; if (!visible) voice.pause(); }
    void close() { closed = true; voice.close(); network.shutdownNow(); }
    private void ui(Runnable work) { host.runOnUiThread(() -> { if (!closed) work.run(); }); }
    private TextView text(String value) { TextView label = new TextView(host); label.setText(value); return label; }
    private EditText field(String hint, int inputType) {
        EditText edit = new EditText(host);
        edit.setHint(hint);
        edit.setInputType(inputType);
        edit.setSingleLine(true);
        return edit;
    }
    private Button button(String value) { Button button = new Button(host); button.setText(value); return button; }
}
