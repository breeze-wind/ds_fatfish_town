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
    private final ExecutorService network = Executors.newFixedThreadPool(3);
    private boolean closed, loading;
    private final Cove cove;
    private final SummerPanel panelArt;
    private volatile int generation;
    private final Button refresh;
    private final Button mode;
    private final Button activity;
    private JSONObject activityData = new JSONObject();
    private boolean tracking;
    private android.app.Dialog panel;
    private String prefix = "";


    MobileChat(MainActivity host, LinearLayout root, Attachments attachments, PetPortrait portrait, View tools) {
        this.host = host;
        cove = new Cove(host.getResources().getDisplayMetrics().density);
        root.setBackground(cove);
        this.attachments = attachments;
        this.portrait = portrait;
        settings = host.getSharedPreferences("mori-mobile-connection", MainActivity.MODE_PRIVATE);
        theme=settings.getInt("theme",0);
        motion=settings.getBoolean("motion",true);
        style();
        LinearLayout bar = new LinearLayout(host);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0);
        bar.setPadding(host.dp(6),host.dp(5),host.dp(4),host.dp(5));
        panelArt=new SummerPanel(host);
        root.addView(panelArt,new LinearLayout.LayoutParams(-1,-2));
        panelArt.addView(bar,new android.widget.FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        LinearLayout identity = new LinearLayout(host);
        identity.setOrientation(LinearLayout.VERTICAL);
        identity.setPadding(host.dp(10),0,0,0);
        bar.addView(identity, new LinearLayout.LayoutParams(0,-2,1));
        TextView heading = text("大肥鱼");
        heading.setTextSize(23);
        heading.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        heading.setTextColor(0xffffffff);
        identity.addView(heading);
        status = text("等待连接");
        status.setTextSize(13);
        status.setTextColor(0xffe2ebff);
        status.setSingleLine(true);
        status.setEllipsize(android.text.TextUtils.TruncateAt.END);
        identity.addView(status);
        refresh = button("刷新");
        Button options = button("•••");
        options.setContentDescription("设置");
        icon(options,4);
        refresh.setContentDescription("刷新或停止等待");
        icon(refresh,0);
        refresh.setTextSize(21);
        heading.setOnClickListener(v->appearance());
        heading.setContentDescription("大肥鱼，切换聊天外观");
        bar.addView(refresh);
        bar.addView(options);
        refresh.setOnClickListener(v -> { if (loading) { generation++; finishRequest(); voiceOff(); status.setText("已停止等待 · 刷新查结果"); } else if (sendReady()) request(false); });
        base = field("https://你的 Mori 私有地址", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        token = field("手机连接令牌", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        base.setText(settings.getString("origin", BuildConfig.MORI_ORIGIN));
        token.setText(settings.getString("token", ""));
        boolean configured = base.length() > 0 && token.length() > 0;
        LinearLayout connection = new LinearLayout(host);
        connection.setOrientation(LinearLayout.VERTICAL);
        connection.setPadding(0,host.dp(18),0,0);
        connection.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        root.addView(connection, new LinearLayout.LayoutParams(-1,0,1));
        android.widget.ScrollView form = new android.widget.ScrollView(host);
        connection.addView(form,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(host.dp(18),host.dp(20),host.dp(18),host.dp(18));
        card.setBackground(shape(0xfaffffff,26));
        android.widget.FrameLayout.LayoutParams bounds = new android.widget.FrameLayout.LayoutParams(
            Math.min(host.dp(440),host.getResources().getDisplayMetrics().widthPixels-host.dp(32)), -2, Gravity.CENTER_HORIZONTAL);
        form.addView(card,bounds);
        TextView welcome = text("你好，我是大肥鱼");
        welcome.setTextSize(24);
        welcome.setTextColor(0xff213465);
        welcome.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        card.addView(welcome);
        card.addView(portrait,new LinearLayout.LayoutParams(-1,host.dp(68)));
        card.addView(text("连接 Mori，继续上次的对话。"));
        card.addView(caption("01    服务器地址"));
        card.addView(base);
        card.addView(caption("02    手机连接令牌"));
        card.addView(token);
        card.addView(text("使用你的 Mori 令牌，非模型密钥。"));
        connect = button("连接并进入聊天");
        primary(connect);
        card.addView(connect);
        ((LinearLayout.LayoutParams)connect.getLayoutParams()).topMargin=host.dp(20);
        preview = button("先逛逛");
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
            .setTitle("设置").setItems(new String[]{"服务器与令牌","备忘、文件与版本更新","聊天外观","检查更新  ·  "+BuildConfig.VERSION_NAME,"聊天模型  ·  "+(settings.getBoolean("directChat",false)?"DeepSeek":"免费优先")}, (dialog, index) -> {
                if(index==4){
                    new android.app.AlertDialog.Builder(host).setTitle("日常聊天模型")
                        .setItems(new String[]{"免费优先 · 慢时切换 DeepSeek","直连 DeepSeek · 按 API 用量计费"},(d,n)->{
                            settings.edit().putBoolean("directChat",n==1).apply();
                            host.notice(n==1?"下条消息起优先使用 DeepSeek":"已恢复免费优先");
                        }).show();
                    return;
                }
                if(index==3){checkUpdate();return;}
                if(index==2){appearance();return;}
                if (index == 0) {
                    if (loading) { generation++; finishRequest(); }
                    voiceOff();
                    chat.setVisibility(View.GONE);
                    connection.setVisibility(View.VISIBLE);
                } else {
                    if (tools.getParent() != null) ((android.view.ViewGroup)tools.getParent()).removeView(tools);
                    new android.app.AlertDialog.Builder(host).setTitle("工具与更新").setView(tools)
                        .setPositiveButton("完成",null).show();
                }
            }).show());
        activity=button("动态  ›");
        activity.setTextColor(0xffffffff);
        activity.setTextSize(14);
        activity.setSingleLine(true);
        activity.setMaxWidth(host.dp(104));
        activity.setEllipsize(android.text.TextUtils.TruncateAt.END);
        activity.setOnClickListener(v->showActivity());
        bar.addView(activity,1);
        panelArt.setContentDescription("大肥鱼，点击查看动态");
        panelArt.setOnClickListener(v->showActivity());
        history = new NestedScrollView(host);
        history.setFillViewport(true);
        history.setPadding(host.dp(14),host.dp(8),host.dp(14),host.dp(10));
        history.setVerticalScrollBarEnabled(false);
        chat.addView(history, new LinearLayout.LayoutParams(-1,0,1));
        thread = new LinearLayout(host);
        thread.setOrientation(LinearLayout.VERTICAL);
        history.addView(thread);
        // A resize can reduce the viewport without adding any new messages.
        history.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            int oldHeight=ob-ot;
            if(oldHeight<=0 || b-t>=oldHeight) return;
            int oldBottom=history.getScrollY()+oldHeight-history.getPaddingTop()-history.getPaddingBottom();
            if(oldBottom+host.dp(24)>=thread.getHeight()){
                history.post(()->history.scrollTo(0,thread.getHeight()));
            }
        });
        mode = button("");
        mode.setVisibility(View.GONE);
        mode.setOnClickListener(v -> choose("", "", "给大肥鱼发消息"));
        chat.addView(mode);
        LinearLayout row = new LinearLayout(host);
        row.setBackground(shape(0xffffffff,32));
        row.setPadding(0,host.dp(5),host.dp(5),host.dp(5));
        row.setElevation(host.dp(2));
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams dock=new LinearLayout.LayoutParams(-1,-2);
        dock.setMargins(host.dp(12),host.dp(4),host.dp(12),host.dp(6));
        chat.addView(row,dock);
        Button tasks = button("＋");
        icon(tasks,3);
        tasks.setContentDescription("新建任务");
        row.addView(tasks);
        compose = field("说点什么…", InputType.TYPE_CLASS_TEXT);
        compose.setSingleLine(false);
        compose.setMaxLines(5);
        compose.setHintTextColor(0xff707995);
        compose.setTextColor(0xff172548);
        compose.setBackgroundColor(0);
        compose.setPadding(0,host.dp(10),0,host.dp(10));
        row.addView(compose,new LinearLayout.LayoutParams(0,-2,1));
        send = button("发送");
        primary(send);
        icon(send,1);
        send.setBackground(accent(28));
        send.setContentDescription("发送");
        send.setTextSize(23);
        Button speak = button("语音");
        speak.setContentDescription("语音聊天");
        icon(speak,2);
        row.addView(speak);
        row.addView(send);
        LinearLayout audio = new LinearLayout(host);
        audio.setOrientation(LinearLayout.VERTICAL);
        audio.setVisibility(View.GONE);
        chat.addView(audio);
        voice = new VoiceChat(host, audio, compose, () -> request(true), this::updatePortrait);
        speak.setOnClickListener(v -> {
            boolean open = audio.getVisibility() != View.VISIBLE;
            if (!open) voiceOff();
            audio.setVisibility(open ? View.VISIBLE : View.GONE);
            icon(speak,open ? 5 : 2);
        });
        tasks.setOnClickListener(v -> workspace());

        connect.setOnClickListener(view -> request(false));
        send.setOnClickListener(view -> request(true));
        if (configured) {
            try {
                render(null, new JSONArray(settings.getString("recentMessages", "[]")));
            } catch (org.json.JSONException ignored) { }
            request(false);
        }
    }

    private int theme;
    private boolean motion;
    private String lastMessage;
    private final java.util.WeakHashMap<GradientDrawable,Boolean> accents=new java.util.WeakHashMap<>();
    private static final int[][] COLORS={
        {0xff5364d9,0xff6854d4},{0xff176686,0xff097365},{0xff973f71,0xffb94445}
    };
    private void style(){
        cove.style(theme,motion && foreground);
        portrait.motionEnabled(motion);
        host.getWindow().setStatusBarColor(Cove.SKY[theme][0]);
        host.getWindow().setNavigationBarColor(Cove.SEA[theme][3]);
        for(GradientDrawable d:accents.keySet()) d.setColors(COLORS[theme]);
    }
    private void appearance(){
        android.widget.CheckBox animation=new android.widget.CheckBox(host);
        animation.setText("消息动效");
        animation.setChecked(motion);
        new android.app.AlertDialog.Builder(host).setTitle("聊天外观")
            .setSingleChoiceItems(new String[]{"月光紫","薄荷海","落日粉"},theme,null)
            .setView(animation).setNegativeButton("取消",null)
            .setPositiveButton("应用",(dialog,which)->{
                theme=((android.app.AlertDialog)dialog).getListView().getCheckedItemPosition();
                motion=animation.isChecked();
                settings.edit().putInt("theme",theme).putBoolean("motion",motion).apply();
                style();
            }).show();
    }
    private boolean previewing;
    private void preview() {
        previewing = true;
        connection.setVisibility(View.GONE);
        chat.setVisibility(View.VISIBLE);
        status.setText("预览中 · 发送前需连接");
        render(null,new JSONArray());
    }
    private JSONArray visibleMessages=new JSONArray();
    private URI visibleOrigin;
    // Only the UI thread mutates the queue. Its head owns the active POST.
    private final java.util.ArrayDeque<String> outbox=new java.util.ArrayDeque<>();
    private final java.util.ArrayList<String> interrupted=new java.util.ArrayList<>();
    private Button recoverDraft;
    private boolean drain;

    private void paintQueue(){
        JSONArray next=new JSONArray();
        for(int i=0;i<visibleMessages.length();i++) next.put(visibleMessages.opt(i));
        try{
            for(String line:outbox)
                next.put(new JSONObject().put("role","user").put("content",line));
        }catch(org.json.JSONException impossible){throw new IllegalStateException(impossible);}
        JSONArray confirmed=visibleMessages;
        render(visibleOrigin,next);
        visibleMessages=confirmed;
        TextView hint=text(outbox.size()==1?"正在回复…":"正在回复  ·  还有 "+(outbox.size()-1)+" 条待发");
        hint.setTextSize(13);
        hint.setTextColor(0xff43517a);
        hint.setGravity(Gravity.END);
        hint.setPadding(0,host.dp(4),host.dp(10),host.dp(10));
        thread.addView(hint);
    }

    private void pauseQueue(){
        interrupted.addAll(outbox);
        outbox.clear();
        if(recoverDraft==null){
            recoverDraft=button("");
            recoverDraft.setTextColor(0xff943342);
            chat.addView(recoverDraft,chat.indexOfChild(history)+1);
            recoverDraft.setOnClickListener(v->{
                String[] lines=interrupted.toArray(new String[0]);
                new android.app.AlertDialog.Builder(host).setTitle("先刷新核对，点选恢复到输入框")
                    .setItems(lines,(dialog,index)->{
                        if(compose.length()>0 || !prefix.isEmpty()){
                            host.notice("请先处理当前草稿");
                            return;
                        }
                        compose.setText(interrupted.remove(index));
                        compose.setSelection(compose.length());
                        recoveryLabel();
                    }).setNegativeButton("关闭",null).show();
            });
        }
        recoveryLabel();
        render(visibleOrigin,visibleMessages);
    }
    private void recoveryLabel(){
        recoverDraft.setVisibility(interrupted.isEmpty()?View.GONE:View.VISIBLE);
        recoverDraft.setText("发送中断 · 恢复草稿（"+interrupted.size()+"）");
    }

    private void request(boolean write) {
        if (previewing && chat.isShown()) {
            voiceOff();
            chat.setVisibility(View.GONE);
            connection.setVisibility(View.VISIBLE);
            status.setText("连接后即可发送");
            return;
        }
        if(waitingForReply && !write) return;
        boolean queued=drain;
        drain=false;
        if (write && voice.isListening()) {
            status.setText("请先说完，再发送。");
            return;
        }
        boolean readReply = write && voice.takeVoiceTurn();
        final URI origin;
        final String secret = token.getText().toString().trim();
        final String input = queued?outbox.getFirst():compose.getText().toString();
        final String selected = queued?"":prefix;
        final String draft = selected + input;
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
        if (write && (input.trim().isEmpty() || draft.codePointCount(0, draft.length()) > 1000)) {
            status.setText("请输入 1 到 1000 字。");
            if (readReply) voice.replyFailed();
            return;
        }
        if(write && !queued){
            if(outbox.size()>=12){host.notice("已有 12 条在等待，草稿已保留");return;}
            outbox.addLast(draft.trim());
            compose.getText().clear();
            choose("","","给大肥鱼发消息");
            if(waitingForReply){paintQueue();return;}
        }
        if (!readReply) voice.endVoice();
        final int id = ++generation;
        loading = true;
        icon(refresh,5);
        waitingForReply = write;
        if(write) paintQueue();
        updatePortrait();
        history.removeCallbacks(checkTask);
        setBusy(write || connection.isShown());
        if (write || connection.isShown()) status.setText(write ? "大肥鱼正在回复…" : "正在连接…");
        network.execute(() -> {
            try {
                JSONObject result = exchange(origin.resolve("/mobile/chat"), secret, write ? draft.trim() : null);
                JSONArray messages = result.getJSONArray("messages");
                String cached = textHistory(messages).toString();
                ui(() -> {
                    if (id != generation) return;
                    if(!origin.toString().equals(settings.getString("origin","")) || !secret.equals(settings.getString("token",""))){
                        interrupted.clear();
                        if(recoverDraft!=null) recoveryLabel();
                    }
                    settings.edit().putString("origin", origin.toString()).putString("token", secret)
                        .putString("recentMessages", cached).apply();
                    if(write) outbox.removeFirst();
                    activityData = result.optJSONObject("activity");
                    if (activityData == null) activityData = new JSONObject();
                    updateActivity();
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
                    if (tracking || tail != null && tail.optString("content").endsWith("稍后刷新聊天查看。")
                            && "assistant".equals(tail.optString("role"))) {
                        status.setText("任务进行中 · 自动刷新");
                        history.removeCallbacks(checkTask);
                        history.postDelayed(checkTask, 4000);
                    }
                    boolean more=!outbox.isEmpty();
                    waitingForReply=false;
                    finishRequest();
                    if(more){
                        drain=true;
                        request(true);
                        return;
                    }
                    if (readReply && foreground && messages.length() > 0) {
                        JSONObject last = messages.optJSONObject(messages.length() - 1);
                        if (last != null && "assistant".equals(last.optString("role"))) voice.speak(last.optString("content"));
                    }
                });
            } catch (Exception e) {
                ui(() -> {
                    if (id != generation) return;
                    finishRequest();
                    status.setText(e instanceof java.net.SocketTimeoutException ? "等待超时 · 请刷新查看" : e instanceof javax.net.ssl.SSLException ? "安全连接失败 · 请检查证书" : e instanceof java.net.ConnectException ? "服务器暂不可达" : e instanceof IOException && e.getMessage() != null
                        ? e.getMessage() : "聊天请求未完成，请检查连接后重试。");
                    if (readReply) voice.replyFailed();
                });
            }
        });
    }

    private void finishRequest() {
        if(waitingForReply && !outbox.isEmpty()) pauseQueue();
        loading = false;
        icon(refresh,0);
        waitingForReply = false;
        setBusy(false);
        updatePortrait();
    }

    private boolean checking;
    private void checkUpdate(){
        if(checking) return;
        String url=settings.getString("origin","");
        String secret=settings.getString("token","");
        if(secret.isEmpty() || !url.startsWith("https://")){
            host.notice("请先连接聊天服务器，再检查更新。");
            return;
        }
        if(!java.util.Arrays.asList(android.os.Build.SUPPORTED_ABIS).contains("arm64-v8a")){
            host.notice("此设备需要通用版，请手动安装。");
            return;
        }
        checking=true;
        host.notice("正在检查新版本…");
        new Thread(()->{
            try{
                URI base=URI.create(url);
                JSONObject data=exchange(base.resolve("/mobile/chat?update=arm64"),secret,null);
                if(!data.has("release")) throw new IOException();
                JSONObject info=data.optJSONObject("release");
                if(info==null || info.getLong("code")<=BuildConfig.VERSION_CODE){
                    ui(()->host.notice(info==null?"服务器暂未发布手机版。":"已是最新版本 "+BuildConfig.VERSION_NAME));
                    return;
                }
                String path=info.getString("path");
                URI file=base.resolve(path);
                if(!path.startsWith("/mobile/files/") || !base.getRawAuthority().equals(file.getRawAuthority()))
                    throw new IOException();
                String version=info.getString("version"), hash=info.getString("sha256");
                long size=info.getLong("bytes"), code=info.getLong("code");
                ui(()->host.confirmUpdate(file,version,code,size,hash));
            }catch(Exception ex){
                ui(()->host.notice("检查失败，请确认服务器地址、令牌和网络后重试。"));
            }finally{ui(()->checking=false);}
        },"mori-release").start();
    }

    private JSONObject exchange(URI endpoint, String secret, String message) throws Exception {
        HttpsURLConnection c = (HttpsURLConnection) endpoint.toURL().openConnection();
        c.setConnectTimeout(6000);
        c.setReadTimeout(message == null ? 7000 : 60000);
        c.setInstanceFollowRedirects(false);
        c.setRequestProperty("Authorization", "Bearer " + secret);
        try {
            if (message != null) {
                JSONObject payload=new JSONObject().put("message",message);
                if(settings.getBoolean("directChat",false)) payload.put("route","deepseek");
                byte[] body=payload.toString().getBytes(StandardCharsets.UTF_8);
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
                if (code == 502) throw new IOException("大肥鱼暂时没有回复。");
                throw new IOException("聊天请求失败（" + code + "）。");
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
        visibleMessages=messages;
        visibleOrigin=origin;
        int oldY=history.getScrollY();
        boolean reading=oldY+history.getHeight()+host.dp(48)<thread.getHeight();
        boolean keepPosition=reading && !waitingForReply && !previewing && lastMessage!=null;
        panelArt.empty=messages.length()==0;
        panelArt.requestLayout();
        thread.setGravity(messages.length()>0?Gravity.TOP:Gravity.CENTER_VERTICAL);
        thread.removeAllViews();
        if(messages.length()==0) lastMessage="";
        if (messages.length()==0) welcome();
        for (int i = 0; i < messages.length(); i++) {
            JSONObject entry = messages.optJSONObject(i);
            if (entry == null) continue;
            boolean user = "user".equals(entry.optString("role"));
            TextView label = text(entry.optString("content"));
            label.setTextIsSelectable(true);
            label.setTextSize(16);
            label.setTextColor(user ? 0xffffffff : 0xff192f49);
            label.setPadding(host.dp(16), host.dp(12), host.dp(16), host.dp(12));
            label.setMaxWidth(Math.max(host.dp(160), host.getResources().getDisplayMetrics().widthPixels - host.dp(100)));
            GradientDrawable bubble = new GradientDrawable();
            if(user) bubble=accent(20);
            else bubble=shape(0xffffffff,20);

            float big=host.dp(17), small=host.dp(3);
            float left=user?big:small, right=user?small:big;
            bubble.setCornerRadii(new float[]{big,big,big,big,right,right,left,left});
            label.setBackground(bubble);
            label.setElevation(host.dp(1));
            LinearLayout.LayoutParams placement = new LinearLayout.LayoutParams(-2, -2);
            placement.gravity = user ? Gravity.END : Gravity.START;
            placement.setMargins(host.dp(2), host.dp(8), host.dp(2), host.dp(8));
            label.setLineSpacing(host.dp(4),1);
            if(user){
                thread.addView(label,placement);
            }else{
                LinearLayout reply=new LinearLayout(host);
                reply.setGravity(Gravity.BOTTOM);
                android.widget.ImageView face=new android.widget.ImageView(host);
                face.setImageBitmap(panelArt.avatar);
                face.setClipToOutline(true);
                face.setBackground(shape(0xffffffff,20));
                face.setPadding(2,2,2,2);
                reply.addView(face,new LinearLayout.LayoutParams(host.dp(35),host.dp(35)));
                LinearLayout.LayoutParams body=new LinearLayout.LayoutParams(-2,-2);
                body.leftMargin=host.dp(7);
                reply.addView(label,body);
                thread.addView(reply,placement);
            }
            if(i==messages.length()-1){
                String key=entry.optString("role")+"|"+label.getText();
                if(motion && foreground && lastMessage!=null && !lastMessage.equals(key)){
                    label.setAlpha(0);
                    label.setTranslationY(host.dp(10));
                    label.animate().alpha(1).translationY(0).setDuration(220).start();
                }
                lastMessage=key;
            }
            if (!user && origin != null) taskActions(entry.optString("content"));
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
        history.post(() -> history.scrollTo(0, messages.length()==0 ? 0 : keepPosition ? oldY : thread.getHeight()));
    }

    private void setBusy(boolean busy) {
        connect.setEnabled(!busy);
        send.setEnabled(!busy || waitingForReply);
        base.setEnabled(!busy);
        token.setEnabled(!busy);
        voice.setBusy(busy);
    }
    void microphonePermission(boolean granted) { voice.permissionResult(granted); }
    private void updatePortrait() {
        PetPortrait.Mood mood=!foreground ? PetPortrait.Mood.IDLE
            : voice != null && voice.isListening() ? PetPortrait.Mood.LISTENING
            : voice != null && voice.isSpeaking() ? PetPortrait.Mood.SPEAKING
            : waitingForReply ? PetPortrait.Mood.THINKING : PetPortrait.Mood.IDLE;
        portrait.show(mood);
        if(panelArt!=null) panelArt.setMood(mood);
    }
    void foreground(boolean visible) {
        foreground = visible;
        style();
        voice.foreground(visible);
        if (visible && !previewing && chat.getVisibility()==View.VISIBLE && !loading) {
            history.removeCallbacks(checkTask);
            history.postDelayed(checkTask,500);
        }
        updatePortrait();
    }
    void close() { if(panel!=null) panel.dismiss(); history.removeCallbacks(checkTask); closed = true; voice.close(); network.shutdownNow(); }
    private void ui(Runnable work) { host.runOnUiThread(() -> { if (!closed) work.run(); }); }
    private TextView text(String value) { TextView label = new TextView(host); label.setText(value); return label; }
    private EditText field(String hint, int inputType) {
        EditText edit = new EditText(host);
        edit.setHint(hint);
        edit.setInputType(inputType);
        edit.setSingleLine(true);
        edit.setTextSize(16);
        edit.setBackground(shape(0xffeef1fc,14));
        edit.setPadding(host.dp(12),host.dp(12),host.dp(12),host.dp(12));
        edit.setMinHeight(host.dp(48));
        return edit;
    }
    private final LinearLayout connection, chat;
    private final Button cancel, preview;
    private final Runnable checkTask = this::checkProgress;
    private void checkProgress() {
        if (closed || waitingForReply || !foreground || !sendReady() || voice.isListening() || voice.isSpeaking()) return;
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
    private void choose(String name,String command,String hint) {
        prefix=command;
        mode.setText(name + "   ×");
        mode.setVisibility(command.isEmpty()?View.GONE:View.VISIBLE);
        compose.setHint(hint);
        if (!command.isEmpty()) {
            compose.requestFocus();
            compose.post(() -> ((android.view.inputmethod.InputMethodManager)host.getSystemService("input_method")).showSoftInput(compose,0));
        }
    }
    private void direct(String command) {
        if (!sendReady()) return;
        if (compose.length()>0 || !prefix.isEmpty()) {
            status.setText("请先处理输入框中的草稿");
            return;
        }
        compose.setText(command);
        request(true);
    }
    private void updateActivity() {
        String stage=activityData.optString("stage");
        JSONArray items=activityData.optJSONArray("items");
        tracking=!stage.isEmpty();
        int count=0;
        String first="";
        if(items!=null) for(int i=0;i<items.length();i++){
            JSONObject job=items.optJSONObject(i);
            if(job!=null && job.optBoolean("active")){
                count++;
                if(first.isEmpty()) first="#"+job.optInt("id")+"  "+job.optString("state");
                if(!"待审批".equals(job.optString("state"))) tracking=true;
            }
        }
        String title=!stage.isEmpty()?stage:count>0?"跟进中  ·  "+first+(count>1?"  等 "+count+" 项":""):"大肥鱼的动态";
        activity.setText(stage.isEmpty() && count==0 ? "动态  ›" : "● "+title);
        activity.setContentDescription(title);
        if(panel!=null && panel.isShowing()) fillActivity();
    }
    private LinearLayout details;
    private void showActivity() {
        panel=new android.app.Dialog(host);
        panel.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        android.widget.ScrollView scroll=new android.widget.ScrollView(host);
        details=new LinearLayout(host);
        details.setOrientation(LinearLayout.VERTICAL);
        details.setPadding(host.dp(20),host.dp(20),host.dp(20),host.dp(18));
        details.setBackground(shape(0xfff3f5ff,26));
        scroll.addView(details);
        fillActivity();
        panel.setContentView(scroll);
        panel.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
        panel.getWindow().setGravity(Gravity.BOTTOM);
        panel.show();
        panel.getWindow().setLayout(Math.min(host.dp(500),host.getResources().getDisplayMetrics().widthPixels),-2);
    }
    private void fillActivity() {
        details.removeAllViews();
        TextView heading=text("大肥鱼的动态");
        heading.setTextSize(22);
        heading.setTextColor(0xff213465);
        heading.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        details.addView(heading);
        String stage=activityData.optString("stage");
        boolean admin=activityData.optBoolean("owner");
        long age=activityData.optLong("age",-1);
        details.addView(caption(previewing?"示例任务 · 未连接服务器":!stage.isEmpty()?stage:
            !admin?"聊天已就绪。电脑监控需要开发令牌。":age<0?"等待电脑节点签到":
            "电脑上次签到  ·  "+(age<60?age+" 秒前":age/60+" 分钟前")+(age>90?"，可能忙碌或离线":"")));
        JSONArray items=activityData.optJSONArray("items");
        if(previewing){
            long now=System.currentTimeMillis()/1000;
            try {
                JSONArray events=new JSONArray();
                for(int k=0;k<3;k++) events.put(new JSONObject().put("at",now-60*(k+1))
                    .put("state",new String[]{"待审批","开发中","排队"}[k]));
                items=new JSONArray().put(new JSONObject().put("title","整理本周的实验记录")
                    .put("id",1).put("state","待审批").put("active",true)
                    .put("detail","报告已整理好，等你检查。").put("events",events));
            } catch(org.json.JSONException ignored){}
        }
        if(items==null || items.length()==0) details.addView(caption("目前没有电脑任务。提交后，在这里打开持续监控。"));
        if(items!=null) for(int i=0;i<items.length();i++){
            JSONObject job=items.optJSONObject(i);
            if(job==null) continue;
            String id=job.optString("id");
            boolean active=job.optBoolean("active");
            String state=job.optString("state");
            LinearLayout card=new LinearLayout(host);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(shape(0xffffffff,18));
            int pad=host.dp(12);
            card.setPadding(pad,pad,pad,pad);
            LinearLayout.LayoutParams layout=new LinearLayout.LayoutParams(-1,-2);
            layout.topMargin=pad;
            details.addView(card,layout);
            String who=state.equals("待审批")?"等你验收":state.equals("失败")?"请检查原因":
                state.matches("排队|开发中")?"等电脑回报":"已结束";
            TextView label=caption("#"+id+"   "+who+(active?"   ·   持续监控中":""));
            label.setTextSize(13);
            label.setPadding(0,0,0,pad);
            label.setTextColor(state.matches("待审批|失败")?0xffa34b16:0xff326699);
            card.addView(label);
            TextView title=text(job.optString("title"));
            title.setTextSize(17);
            title.setTextColor(0xff213465);
            title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            card.addView(title);
            card.addView(caption(state+" · "+job.optString("detail")));
            JSONArray events=job.optJSONArray("events");
            if(events!=null && events.length()>0){
                StringBuilder history=new StringBuilder();
                for(int k=0;k<events.length();k++){
                    JSONObject event=events.optJSONObject(k);
                    if(event==null) continue;
                    history.append(k==0?"●   ":"\n○   ")
                        .append(android.text.format.DateFormat.format("MM/dd HH:mm:ss",event.optLong("at")*1000))
                        .append("    ").append(event.optString("state"));
                }
                TextView lines=caption(history.toString());
                lines.setTextSize(14);
                lines.setLineSpacing(host.dp(10),1);
                lines.setPadding(pad,pad,pad,pad);
                lines.setBackground(shape(0xffeff2fc,14));
                card.addView(lines);
            } else if(job.optLong("changed")>0){
                card.addView(caption("最近更新  "+android.text.format.DateFormat.format("MM/dd HH:mm",job.optLong("changed")*1000)));
            }
            if(!previewing && state.matches("排队|开发中|待审批")){
                Button toggle=button(active?"停止监控 · 保留任务":"持续监控这项任务");
                if(!active) primary(toggle);
                toggle.setOnClickListener(v->{ panel.dismiss();direct((active?"停止监控 ":"持续监控 ")+id); });
                card.addView(toggle);
            }
        }
        details.addView(caption("服务器记录任务变化。待审批时等你决定，交付、取消或失败后结束监控。"));
        Button done=button("收起");
        done.setOnClickListener(v->panel.dismiss());
        details.addView(done);
    }
    private void taskActions(String content) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^#([0-9]+) · (待审批|排队|开发中|失败)\\n").matcher(content);
        if (!m.find()) return;
        String number=m.group(1), state=m.group(2);
        LinearLayout group=new LinearLayout(host);
        thread.addView(group);
        String[] actions = state.equals("待审批") ? new String[]{"批准交付","追加要求","取消开发"} :
            state.equals("失败") ? new String[]{"重试开发","取消开发"} : new String[]{"追加要求","取消开发"};
        for (String action:actions) {
            Button b=button(action);
            group.addView(b);
            b.setOnClickListener(v -> {
                if (action.equals("追加要求")) choose("补充 #"+number,action+" "+number+" ","补充你的要求");
                else new android.app.AlertDialog.Builder(host).setMessage(action+" #"+number+"？")
                    .setPositiveButton("确定",(d,i)->direct(action+" "+number)).setNegativeButton("返回",null).show();
            });
        }
    }
    private void welcome() {
        LinearLayout box=new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.START);
        box.setPadding(host.dp(10),host.dp(16),host.dp(10),host.dp(12));
        thread.addView(box);
        TextView greeting=text("来啦。今天过得怎么样？");
        greeting.setTextSize(21);
        greeting.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        greeting.setTextColor(0xff213465);
        greeting.setGravity(Gravity.CENTER);
        box.addView(greeting);
        TextView sub=caption("随便聊两句，或者喊我一起做点事。");
        sub.setPadding(0,host.dp(8),0,0);
        sub.setGravity(Gravity.CENTER);
        box.addView(sub);
        if(previewing){
            Button demo=button("看看对话示例  ›");
            demo.setOnClickListener(v->sample());
            box.addView(demo);
        }
        LinearLayout quick=new LinearLayout(host);
        quick.setGravity(Gravity.CENTER);
        box.addView(quick,new LinearLayout.LayoutParams(-1,host.dp(72)));
        for(int i:new int[]{0,1,2}) {
            Button b=button(names[i]);
            b.setBackground(shape(0xffe7eafd,14));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);
            lp.setMargins(host.dp(4),host.dp(12),host.dp(4),0);
            quick.addView(b,lp);
            b.setOnClickListener(v->pick(i));
        }
    }
    private void sample(){
        try {
            JSONArray messages=new JSONArray();
            String[] lines={"我把实验笔记整理了一半，有点乱。","先把最想说的发现挑出来吧。剩下的，我帮你按日期和实验条件排好。","那你帮我盯着进度，做好叫我。","好，整理完我喊你。你先去喝口水吧。"};
            for(int i=0;i<lines.length;i++) messages.put(new JSONObject()
                .put("role",i%2==0?"user":"assistant").put("content",lines[i]));
            lastMessage="";
            render(null,messages);
            Button back=button("示例对话  ·  返回首页");
            back.setBackground(glass(22));
            back.setOnClickListener(v->preview());
            LinearLayout.LayoutParams layout=new LinearLayout.LayoutParams(-2,-2);
            layout.gravity=Gravity.CENTER_HORIZONTAL;
            layout.setMargins(0,host.dp(12),0,host.dp(12));
            thread.addView(back,layout);
        }catch(org.json.JSONException ignored){}
    }
    private final String[] names={"做分析","查论文","写代码","修改源码","电脑编程","电脑补丁","开发进度","调整性格","创建技能","使用技能","技能列表","回退技能"};
    private final String[] commands={"工作 ","论文简报：","写程序 ","开发自己 ","电脑开发 ","电脑开发 ","开发进度","调整性格 ","创建技能 ","使用技能 ","技能列表","回退技能 "};
    private final String[] hints={"描述问题和目标","输入论文关键词","描述想要的 Python 工具","模块名.py 和修改要求","描述要交给 Codex 的需求","模块名.py 和修改要求","","希望我怎样和你聊天？","技能名 和用途","技能名 和内容","","要回退的技能名称"};
    private void pick(int i) {
        if (hints[i].isEmpty()) direct(commands[i]);
        else choose(names[i],commands[i],hints[i]);
    }
    private void workspace() {
        android.app.Dialog sheet=new android.app.Dialog(host);
        sheet.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        android.widget.ScrollView scroll=new android.widget.ScrollView(host);
        LinearLayout body=new LinearLayout(host);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(host.dp(20),0,host.dp(20),host.dp(22));
        body.setBackground(glass(28));
        scroll.addView(body);
        int[] edges={0,4,7,12};
        for(int g=0;g<3;g++) {
            body.addView(caption(new String[]{"日常工作","我的电脑  ·  需要开发令牌","个性与技能"}[g]));
            LinearLayout line=null;
            for(int i=edges[g];i<edges[g+1];i++){
                if((i-edges[g])%3==0){ line=new LinearLayout(host); body.addView(line); }
                final int index=i;
                Button b=button(names[i]);
                b.setBackground(shape(0xffedf0ff,16));
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
                lp.setMargins(5,6,5,6);
                line.addView(b,lp);
                b.setOnClickListener(v->{sheet.dismiss();pick(index);});
            }
        }
        sheet.setContentView(scroll);
        sheet.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
        sheet.getWindow().setGravity(Gravity.BOTTOM);
        sheet.show();
        sheet.getWindow().setLayout(Math.min(host.dp(500),host.getResources().getDisplayMetrics().widthPixels),-2);
    }
    private TextView caption(String value) {
        TextView t = text(value);
        t.setTextColor(0xff47557f);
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
    private void icon(Button b,int type) {
        b.setText("");
        b.setPadding(host.dp(13),0,host.dp(13),0);
        Ink glyph=new Ink(host,type);
        if(type==5 && b==refresh) glyph.setColorFilter(new android.graphics.PorterDuffColorFilter(
            android.graphics.Color.WHITE,android.graphics.PorterDuff.Mode.SRC_IN));
        b.setCompoundDrawables(glyph,null,null,null);
    }
    private GradientDrawable glass(int radius) {
        GradientDrawable d=shape(0xffffffff,radius);
        d.setStroke(host.dp(1),0xffe2e6f7);
        return d;
    }
    private GradientDrawable accent(int radius) {
        GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            COLORS[theme]);
        accents.put(d,true);
        d.setCornerRadius(host.dp(radius));
        return d;
    }
    private void primary(Button b) {
        b.setBackground(accent(18));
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
        b.setTextColor(0xff334784);
        b.setBackgroundResource(android.R.drawable.list_selector_background);
        return b;
    }
}
