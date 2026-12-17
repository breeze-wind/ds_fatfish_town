package io.github.breezewind.mori;

import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.widget.NestedScrollView;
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
    private final PetPortrait portrait;
    private boolean foreground = true;
    private boolean waitingForReply;
    private final SharedPreferences settings;
    private final LinearLayout thread;
    private final NestedScrollView history;
    private final TextView status;
    private final EditText base, token, compose;
    private final Button connect, send;
    private final ExecutorService network = Executors.newSingleThreadExecutor();
    private boolean closed;

    MobileChat(MainActivity host, LinearLayout root, Attachments attachments, PetPortrait portrait) {
        this.host = host;
        this.attachments = attachments;
        this.portrait = portrait;
        settings = host.getSharedPreferences("mori-mobile-connection", MainActivity.MODE_PRIVATE);
        TextView heading = text("和大肥鱼聊天");
        heading.setTextSize(22);
        root.addView(heading);
        status = text("连接后就可以继续聊天。");
        root.addView(status);
        base = field("https://你的 Mori 私有地址", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        token = field("手机连接令牌", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        base.setText(settings.getString("origin", ""));
        token.setText(settings.getString("token", ""));
        boolean configured = base.length() > 0 && token.length() > 0;
        LinearLayout connection = new LinearLayout(host);
        connection.setOrientation(LinearLayout.VERTICAL);
        connection.setVisibility(configured ? View.GONE : View.VISIBLE);
        Button editConnection = button("连接设置");
        root.addView(editConnection);
        editConnection.setOnClickListener(v ->
            connection.setVisibility(connection.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE));
        root.addView(connection);
        connection.addView(base);
        connection.addView(token);
        connect = button("连接／刷新聊天");
        connection.addView(connect);
        history = new NestedScrollView(host);
        history.setFillViewport(true);
        history.setVisibility(View.GONE);
        root.addView(history, new LinearLayout.LayoutParams(-1, host.dp(290)));
        thread = new LinearLayout(host);
        thread.setOrientation(LinearLayout.VERTICAL);
        history.addView(thread);
        compose = field("发消息，也可以让她发送附件", InputType.TYPE_CLASS_TEXT);
        root.addView(compose);
        send = button("发送");
        root.addView(send);
        voice = new VoiceChat(host, root, compose, () -> request(true), this::updatePortrait);
        connect.setOnClickListener(view -> request(false));
        send.setOnClickListener(view -> request(true));
        if (configured) {
            try {
                render(null, new JSONArray(settings.getString("recentMessages", "[]")));
            } catch (org.json.JSONException ignored) { }
            request(false);
        }
    }

    private void request(boolean write) {
        if (write && voice.isListening()) {
            status.setText("请先说完，再发送。");
            return;
        }
        boolean readReply = write && voice.takeVoiceTurn();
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
            if (readReply) voice.replyFailed();
            return;
        }
        if (write && (draft.trim().isEmpty() || draft.codePointCount(0, draft.length()) > 1000)) {
            status.setText("请输入 1 到 1000 字。");
            if (readReply) voice.replyFailed();
            return;
        }
        if (!readReply) voice.endVoice();
        waitingForReply = write;
        updatePortrait();
        setBusy(true);
        status.setText(write ? "大肥鱼正在回复…" : "正在连接…");
        network.execute(() -> {
            try {
                JSONObject result = exchange(origin.resolve("/mobile/chat"), secret, write ? draft.trim() : null);
                JSONArray messages = result.getJSONArray("messages");
                String cached = textHistory(messages).toString();
                ui(() -> {
                    settings.edit().putString("origin", origin.toString()).putString("token", secret)
                        .putString("recentMessages", cached).apply();
                    if (write && compose.getText().toString().equals(draft)) compose.setText("");
                    render(origin, messages);
                    JSONObject engine = result.optJSONObject("engine");
                    String provider = engine == null ? "" : engine.optString("provider");
                    String label = provider.equals("dsh-sdk-local") ? "DSH · 本机推理"
                        : provider.equals("dsh-sdk") ? "DSH · 云端代理"
                        : engine != null && engine.optBoolean("local") ? "本机模型" : "已连接";
                    status.setText(label + " · 附件可以在回复里直接打开");
                    finishRequest();
                    if (readReply && foreground && messages.length() > 0) {
                        JSONObject last = messages.optJSONObject(messages.length() - 1);
                        if (last != null && "assistant".equals(last.optString("role"))) voice.speak(last.optString("content"));
                    }
                });
            } catch (Exception e) {
                ui(() -> {
                    finishRequest();
                    status.setText(e instanceof IOException && e.getMessage() != null
                        ? e.getMessage() : "聊天请求未完成，请检查连接后重试。");
                    if (readReply) voice.replyFailed();
                });
            }
        });
    }

    private void finishRequest() {
        waitingForReply = false;
        setBusy(false);
        updatePortrait();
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

    private static JSONArray textHistory(JSONArray messages) throws org.json.JSONException {
        JSONArray cached = new JSONArray();
        for (int i = Math.max(0, messages.length() - 30); i < messages.length(); i++) {
            JSONObject entry = messages.optJSONObject(i);
            if (entry != null) cached.put(new JSONObject().put("role", entry.optString("role"))
                .put("content", entry.optString("content")));
        }
        return cached;
    }

    private void render(URI origin, JSONArray messages) {
        thread.removeAllViews();
        history.setVisibility(messages.length() == 0 ? View.GONE : View.VISIBLE);
        for (int i = 0; i < messages.length(); i++) {
            JSONObject entry = messages.optJSONObject(i);
            if (entry == null) continue;
            boolean user = "user".equals(entry.optString("role"));
            TextView label = text((user ? "你：" : "Mori：") + entry.optString("content"));
            label.setTextIsSelectable(true);
            label.setTextSize(16);
            label.setTextColor(0xff302640);
            label.setPadding(host.dp(12), host.dp(9), host.dp(12), host.dp(9));
            label.setMaxWidth(Math.max(host.dp(160), host.getResources().getDisplayMetrics().widthPixels - host.dp(100)));
            GradientDrawable bubble = new GradientDrawable();
            bubble.setColor(user ? 0xffdfd4f4 : 0xfffcfaff);
            bubble.setCornerRadius(host.dp(15));
            label.setBackground(bubble);
            LinearLayout.LayoutParams placement = new LinearLayout.LayoutParams(-2, -2);
            placement.gravity = user ? Gravity.END : Gravity.START;
            placement.setMargins(host.dp(4), host.dp(4), host.dp(4), host.dp(4));
            thread.addView(label, placement);
            JSONArray files = entry.optJSONArray("attachments");
            if (origin == null || user || files == null) continue;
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
        history.post(() -> history.scrollTo(0, thread.getHeight()));
    }

    private void setBusy(boolean busy) {
        connect.setEnabled(!busy);
        send.setEnabled(!busy);
        base.setEnabled(!busy);
        token.setEnabled(!busy);
        voice.setBusy(busy);
    }
    void microphonePermission(boolean granted) { voice.permissionResult(granted); }
    private void updatePortrait() {
        portrait.show(!foreground ? PetPortrait.Mood.IDLE
            : voice != null && voice.isListening() ? PetPortrait.Mood.LISTENING
            : voice != null && voice.isSpeaking() ? PetPortrait.Mood.SPEAKING
            : waitingForReply ? PetPortrait.Mood.THINKING : PetPortrait.Mood.IDLE);
    }
    void foreground(boolean visible) {
        foreground = visible;
        voice.foreground(visible);
        updatePortrait();
    }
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
