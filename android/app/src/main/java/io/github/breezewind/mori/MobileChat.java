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

    MobileChat(MainActivity host, LinearLayout root, Attachments attachments, PetPortrait portrait, View tools) {
        this.host = host;
        this.attachments = attachments;
        this.portrait = portrait;
        settings = host.getSharedPreferences("mori-mobile-connection", MainActivity.MODE_PRIVATE);
        LinearLayout bar = new LinearLayout(host);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(bar);
        bar.addView(portrait, new LinearLayout.LayoutParams(host.dp(52),host.dp(52)));
        LinearLayout identity = new LinearLayout(host);
        identity.setOrientation(LinearLayout.VERTICAL);
        identity.setPadding(host.dp(10),0,0,0);
        bar.addView(identity, new LinearLayout.LayoutParams(0,-2,1));
        TextView heading = text("大肥鱼");
        heading.setTextSize(20);
        heading.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        heading.setTextColor(0xff162942);
        identity.addView(heading);
        status = text("等待连接");
        status.setTextSize(12);
        status.setTextColor(0xff376684);
        identity.addView(status);
        Button refresh = button("刷新");
        Button options = button("设置");
        bar.addView(refresh);
        bar.addView(options);
        refresh.setOnClickListener(v -> { if (sendReady()) request(false); });
        base = field("https://你的 Mori 私有地址", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        token = field("手机连接令牌", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        base.setText(settings.getString("origin", ""));
        token.setText(settings.getString("token", ""));
        boolean configured = base.length() > 0 && token.length() > 0;
        LinearLayout connection = new LinearLayout(host);
        connection.setOrientation(LinearLayout.VERTICAL);
        connection.setPadding(0,host.dp(18),0,0);
        root.addView(connection, new LinearLayout.LayoutParams(-1,0,1));
        android.widget.ScrollView form = new android.widget.ScrollView(host);
        connection.addView(form);
        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(host.dp(18),host.dp(20),host.dp(18),host.dp(18));
        card.setBackground(shape(0xffffffff,22));
        form.addView(card);
        TextView welcome = text("连接你的 Mori");
        welcome.setTextSize(24);
        welcome.setTextColor(0xff142e4d);
        welcome.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        card.addView(welcome);
        card.addView(text("首次连接成功后会自动保存。换设备时需要重新填写。"));
        card.addView(caption("01    服务器地址"));
        card.addView(base);
        card.addView(caption("02    手机连接令牌"));
        card.addView(token);
        card.addView(text("使用 Mori 专用令牌，不能填模型 API Key。"));
        connect = button("连接并进入聊天");
        primary(connect);
        card.addView(connect);
        preview = button("先看看工作台");
        preview.setVisibility(configured ? View.GONE : View.VISIBLE);
        preview.setOnClickListener(v -> preview());
        card.addView(preview);
        Button cancel = button("返回聊天");
        card.addView(cancel);
        cancel.setVisibility(configured ? View.VISIBLE : View.GONE);
        LinearLayout chat = new LinearLayout(host);
        chat.setOrientation(LinearLayout.VERTICAL);
        root.addView(chat, new LinearLayout.LayoutParams(-1,0,1));
        connection.setVisibility(configured ? View.GONE : View.VISIBLE);
        chat.setVisibility(configured ? View.VISIBLE : View.GONE);
        this.connection = connection;
        this.chat = chat;
        this.cancel = cancel;
        cancel.setOnClickListener(v -> {
            base.setText(settings.getString("origin",""));
            token.setText(settings.getString("token",""));
            showChat();
            request(false);
        });
        options.setOnClickListener(v -> new android.app.AlertDialog.Builder(host)
            .setTitle("设置").setItems(new String[]{"服务器与令牌","备忘、文件与版本更新"}, (dialog, index) -> {
                if (index == 0) {
                    voiceOff();
                    chat.setVisibility(View.GONE);
                    connection.setVisibility(View.VISIBLE);
                } else {
                    if (tools.getParent() != null) ((android.view.ViewGroup)tools.getParent()).removeView(tools);
                    new android.app.AlertDialog.Builder(host).setTitle("工具与更新").setView(tools)
                        .setPositiveButton("完成",null).show();
                }
            }).show());
        history = new NestedScrollView(host);
        history.setFillViewport(true);
        chat.addView(history, new LinearLayout.LayoutParams(-1,0,1));
        thread = new LinearLayout(host);
        thread.setOrientation(LinearLayout.VERTICAL);
        history.addView(thread);
        LinearLayout row = new LinearLayout(host);
        row.setGravity(Gravity.CENTER_VERTICAL);
        chat.addView(row);
        Button tasks = button("＋");
        tasks.setTextSize(23);
        tasks.setContentDescription("新建任务");
        row.addView(tasks);
        compose = field("发消息或点 ＋ 创建任务", InputType.TYPE_CLASS_TEXT);
        row.addView(compose,new LinearLayout.LayoutParams(0,-2,1));
        send = button("发送");
        primary(send);
        row.addView(send);
        LinearLayout audio = new LinearLayout(host);
        audio.setOrientation(LinearLayout.VERTICAL);
        audio.setVisibility(View.GONE);
        chat.addView(audio);
        voice = new VoiceChat(host, audio, compose, () -> request(true), this::updatePortrait);
        LinearLayout actions = new LinearLayout(host);
        chat.addView(actions, chat.indexOfChild(row));
        Button work = button("工作台");
        Button speak = button("语音聊天");
        actions.addView(work,new LinearLayout.LayoutParams(0,-2,1));
        actions.addView(speak,new LinearLayout.LayoutParams(0,-2,1));
        speak.setOnClickListener(v -> {
            boolean open = audio.getVisibility() != View.VISIBLE;
            if (!open) voiceOff();
            audio.setVisibility(open ? View.VISIBLE : View.GONE);
            speak.setText(open ? "收起语音" : "语音聊天");
        });
        tasks.setOnClickListener(v -> workspace());
        work.setOnClickListener(v -> workspace());
        connect.setOnClickListener(view -> request(false));
        send.setOnClickListener(view -> request(true));
        if (configured) {
            try {
                render(null, new JSONArray(settings.getString("recentMessages", "[]")));
            } catch (org.json.JSONException ignored) { }
            request(false);
        }
    }

    private boolean previewing;
    private void preview() {
        previewing = true;
        connection.setVisibility(View.GONE);
        chat.setVisibility(View.VISIBLE);
        status.setText("预览中 · 发送前需连接");
        render(null,new JSONArray());
    }
    private void request(boolean write) {
        if (previewing && chat.isShown()) {
            voiceOff();
            chat.setVisibility(View.GONE);
            connection.setVisibility(View.VISIBLE);
            status.setText("连接后即可发送");
            return;
        }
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
        history.removeCallbacks(checkTask);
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
                    if (connection.getVisibility() == View.VISIBLE) showChat();
                    preview.setVisibility(View.GONE);
                    status.setText(label);
                    JSONObject tail = messages.optJSONObject(messages.length()-1);
                    if (tail != null && tail.optString("content").endsWith("稍后刷新聊天查看。")
                            && "assistant".equals(tail.optString("role"))) {
                        status.setText("任务进行中 · 自动刷新");
                        history.removeCallbacks(checkTask);
                        history.postDelayed(checkTask, 4000);
                    }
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
                if (code == 403) throw new IOException("电脑任务需要开发令牌，请在设置中切换。");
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
        if (messages.length()==0) thread.addView(caption("今天想做点什么？\n打开工作台，写程序、查论文或创建技能。"));
        for (int i = 0; i < messages.length(); i++) {
            JSONObject entry = messages.optJSONObject(i);
            if (entry == null) continue;
            boolean user = "user".equals(entry.optString("role"));
            TextView label = text(entry.optString("content"));
            label.setTextIsSelectable(true);
            label.setTextSize(16);
            label.setTextColor(user ? 0xffffffff : 0xff192f49);
            label.setPadding(host.dp(12), host.dp(9), host.dp(12), host.dp(9));
            label.setMaxWidth(Math.max(host.dp(160), host.getResources().getDisplayMetrics().widthPixels - host.dp(100)));
            GradientDrawable bubble = new GradientDrawable();
            bubble.setColor(user ? 0xff325ed8 : 0xffffffff);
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
    void close() { history.removeCallbacks(checkTask); closed = true; voice.close(); network.shutdownNow(); }
    private void ui(Runnable work) { host.runOnUiThread(() -> { if (!closed) work.run(); }); }
    private TextView text(String value) { TextView label = new TextView(host); label.setText(value); return label; }
    private EditText field(String hint, int inputType) {
        EditText edit = new EditText(host);
        edit.setHint(hint);
        edit.setInputType(inputType);
        edit.setSingleLine(true);
        edit.setTextSize(16);
        edit.setBackground(shape(0xffe7eef8,14));
        edit.setPadding(host.dp(12),host.dp(12),host.dp(12),host.dp(12));
        edit.setMinHeight(host.dp(48));
        return edit;
    }
    private final LinearLayout connection, chat;
    private final Button cancel, preview;
    private final Runnable checkTask = this::checkProgress;
    private void checkProgress() {
        if (closed || !foreground || !sendReady() || voice.isListening() || voice.isSpeaking()) return;
        request(false);
    }
    private boolean sendReady() { return send.isEnabled() && chat.isShown(); }
    private void voiceOff() { voice.endVoice(); }
    private void showChat() {
        previewing = false;
        connection.setVisibility(View.GONE);
        cancel.setVisibility(View.VISIBLE);
        chat.setVisibility(View.VISIBLE);
        ((android.view.inputmethod.InputMethodManager) host.getSystemService("input_method"))
            .hideSoftInputFromWindow(token.getWindowToken(),0);
    }
    private void workspace() {
        String[] names = {"生成 Python 脚本","修改 Mori 源码 · 生成补丁","论文检索 · Word 简报","创建文本技能","使用已启用的技能","查看技能列表","回退技能","开发帮助","工作助手 · 深入分析","调整生活助手性格","电脑开发 · Python","电脑开发 · 项目补丁","开发进度","追加要求","批准交付","取消开发","重试开发"};
        String[] drafts = {"写程序 写一个倒计时工具","开发自己 research.py 把检索数量改成 5","论文简报：visual odometry","创建技能 周报 把笔记整理成周报","使用技能 周报 今天完成了测试","技能列表","回退技能 周报","开发帮助","工作 分析这个方案的风险","调整性格 聊天简短自然，少些套话","电脑开发 写一个倒计时工具","电脑开发 research.py 把检索数量改成 5","开发进度","追加要求 1 添加注释","批准交付 1","取消开发 1","重试开发 1"};
        new android.app.AlertDialog.Builder(host).setTitle("工作台  ·  选择后可编辑")
            .setItems(names,(d,i) -> {
                Runnable fill = () -> {
                    compose.setText(drafts[i]);
                    compose.requestFocus();
                    int start = drafts[i].indexOf(' ');
                    if (i==2) start = 4;
                    compose.setSelection(start<0 ? drafts[i].length() : start+1,drafts[i].length());
                };
                if (compose.length()==0) fill.run();
                else new android.app.AlertDialog.Builder(host).setMessage("用任务示例替换当前草稿？")
                    .setPositiveButton("替换",(a,b)->fill.run()).setNegativeButton("保留",null).show();
            }).setNegativeButton("取消",null).show();
    }
    private TextView caption(String value) {
        TextView t = text(value);
        t.setTextColor(0xff355378);
        t.setTextSize(15);
        t.setPadding(0,host.dp(18),0,host.dp(8));
        return t;
    }
    private GradientDrawable shape(int color,int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(host.dp(radius));
        return d;
    }
    private void primary(Button b) {
        b.setBackground(shape(0xff325ed8,16));
        b.setTextColor(0xffffffff);
    }
    private Button button(String value) {
        Button b = new Button(host);
        b.setText(value);
        b.setMinWidth(0);
        b.setMinimumWidth(host.dp(48));
        b.setMinimumHeight(host.dp(48));
        b.setTextSize(15);
        b.setPadding(host.dp(10),0,host.dp(10),0);
        b.setTextColor(0xff315cad);
        b.setBackgroundResource(android.R.drawable.list_selector_background);
        return b;
    }
}
