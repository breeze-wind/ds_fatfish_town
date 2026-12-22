package io.github.breezewind.mori;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.view.View;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Set;

final class VoiceChat {
    static final int MICROPHONE_PERMISSION = 310;
    private final MainActivity host;
    private final EditText compose;
    private final Runnable send;
    private final Runnable activityChanged;
    private final Button mic;
    private enum Mode { OFF, CONTINUOUS, SINGLE }
    private Mode mode = Mode.OFF;
    private boolean systemVoice, finishing, visible = true, startWhenVisible;
    private final Button options;
    private final TextView state;
    private final Button stop;
    private SpeechRecognizer recognizer;
    private final LocalSpeech local;
    private final LocalReader reader;
    private boolean testOnly;
    private final Runnable timeout=()->{
        if(!isListening()) return;
        endVoice();
        stateMessage("识别超时，请再试一次。");
    };
    private void stateMessage(String message){state.setText(message);}
    private TextToSpeech tts;
    private boolean speakingReady, listening, busy, closed, requestedPermission, voiceTurn;
    private String utterance;
    private String original = "";

    VoiceChat(MainActivity host, LinearLayout root, EditText compose, Runnable send, Runnable activityChanged) {
        this.host = host;
        local = new LocalSpeech(host);
        reader = new LocalReader(host);
        this.compose = compose;
        this.send = send;
        this.activityChanged = activityChanged;
        state = new TextView(host);
        state.setText("默认内置中文识别，音频留在手机，识别文字会发送。");
        state.setTextColor(0xff25335e);
        state.setPadding(host.dp(8),host.dp(10),host.dp(8),host.dp(6));
        root.addView(state);
        LinearLayout controls = new LinearLayout(host);
        root.addView(controls);
        mic = new Button(host);
        controls.addView(mic, new LinearLayout.LayoutParams(0, -2, 1));
        options = new Button(host);
        options.setText("语音选项");
        controls.addView(options);
        stop = new Button(host);
        stop.setText("结束语音");
        controls.addView(stop);
        for(Button b:new Button[]{mic,options,stop}){
            android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
            bg.setColor(b==mic?0xff485eab:0xeeffffff);
            bg.setCornerRadius(host.dp(24));
            b.setBackground(bg);
            b.setTextColor(b==mic?0xffffffff:0xff344679);
            b.setTextSize(15);
            b.setPadding(host.dp(14),0,host.dp(14),0);
            if(b!=mic) ((LinearLayout.LayoutParams)b.getLayoutParams()).leftMargin=host.dp(8);
        }
        refreshControls();
        options.setOnClickListener(v -> {
            PopupMenu menu = new PopupMenu(host, options);
            menu.getMenu().add(0, 1, 0, "只说一句");
            menu.getMenu().add(0, 2, 1, "允许系统语音服务联网").setCheckable(true).setChecked(systemVoice);
            menu.getMenu().add(0,3,2,"试听内置中文声音");
            menu.getMenu().add(0,4,3,"测试麦克风和识别（不发送）");
            menu.setOnMenuItemClickListener(item -> {
                if (item.getItemId() == 1) begin(Mode.SINGLE);
                else if(item.getItemId()==3){
                    mode=Mode.SINGLE;
                    readLocal("你好，今天的天气怎么样？",true);
                } else if(item.getItemId()==4){
                    testOnly=true;
                    begin(Mode.SINGLE);
                } else {
                    systemVoice=!systemVoice;
                    state.setText(systemVoice?"优先系统识别，可能联网。无服务时使用内置识别。":"内置中文识别和朗读，录音留在本机。");
                }
                return true;
            });
            menu.show();
        });
        mic.setOnClickListener(v -> {
            if (listening) {
                finishing = true;
                refreshControls();
                state.setText("正在完成识别…");
                if (recognizer != null) recognizer.stopListening(); else local.stop();
            } else {
                begin(Mode.CONTINUOUS);
            }
        });
        stop.setOnClickListener(v -> {
            endVoice();
            state.setText("语音已结束。");
        });
        tts = new TextToSpeech(host, status -> host.runOnUiThread(() -> {
            if (!closed) speakingReady = status == TextToSpeech.SUCCESS;
        }));
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) { }
            @Override public void onDone(String id) { finishSpeech(id, true); }
            @Override public void onError(String id) { finishSpeech(id, false); }
            @Override public void onStop(String id, boolean interrupted) { finishSpeech(id, false); }
        });
    }

    void setBusy(boolean busy) {
        this.busy = busy;
        if (busy) stopSpeaking();
        refreshControls();
    }

    private void refreshControls() {
        boolean active = mode != Mode.OFF;
        mic.setText(listening ? "说完了" : isSpeaking() ? "打断并接着说"
            : active && busy ? "等待回复…" : "🎙 开始语音");
        mic.setEnabled(!busy && !finishing && !requestedPermission);
        options.setVisibility(active ? View.GONE : View.VISIBLE);
        options.setEnabled(!busy);
        stop.setVisibility(active ? View.VISIBLE : View.GONE);
    }

    private void begin(Mode requestedMode) {
        if (closed || busy || !visible) return;
        mode = requestedMode;
        start();
    }

    boolean isListening() { return listening; }
    boolean isSpeaking() { return utterance != null; }

    boolean takeVoiceTurn() {
        boolean wasVoice = voiceTurn;
        voiceTurn = false;
        return wasVoice;
    }

    private void start() {
        if (closed || busy || !visible || mode == Mode.OFF) return;
        if (host.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestedPermission = true;
            refreshControls();
            host.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MICROPHONE_PERMISSION);
            return;
        }
        destroyRecognizer();
        stopSpeaking();
        state.removeCallbacks(timeout);
        state.postDelayed(timeout,45000);
        boolean onDevice = false;
        if (testOnly || !systemVoice || !SpeechRecognizer.isRecognitionAvailable(host)) {
            localStart();
            return;
        }
        try {
            recognizer = onDevice ? SpeechRecognizer.createOnDeviceSpeechRecognizer(host)
                                  : SpeechRecognizer.createSpeechRecognizer(host);
            original = compose.getText().toString();
            listening = true;
            activityChanged.run();
            refreshControls();
            state.setText(onDevice ? "正在听 · 本机识别…" : "正在听 · 系统语音服务…");
            SpeechRecognizer active = recognizer;
            active.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle params) { }
                @Override public void onBeginningOfSpeech() { }
                @Override public void onRmsChanged(float dB) { }
                @Override public void onBufferReceived(byte[] b) { }
                @Override public void onEndOfSpeech() {
                    if (recognizer == active && listening) state.setText("正在完成识别…");
                }
                @Override public void onError(int error) {
                    if (recognizer != active || !listening) return;
                    compose.setText(original);
                    finishListening();
                    if(error==SpeechRecognizer.ERROR_NO_MATCH || error==SpeechRecognizer.ERROR_SPEECH_TIMEOUT){
                        endVoice();
                        state.setText("没有听清，请重新开始语音。");
                        return;
                    }
                    localStart();
                }
                @Override public void onResults(Bundle result) {
                    if (recognizer != active || !listening) return;
                    finishListening();
                    String words = transcript(result);
                    if (words.isEmpty()) {
                        endVoice();
                        compose.setText(original);
                        state.setText("没有识别到语音。");
                        return;
                    }
                    compose.setText(words);
                    if (busy) {
                        endVoice();
                        state.setText("已识别，当前回复结束后可手动发送。");
                        return;
                    }
                    voiceTurn = true;
                    state.setText("已识别并发送文字。");
                    send.run();
                    voiceTurn = false;
                }
                @Override public void onPartialResults(Bundle result) {
                    if (recognizer != active || !listening) return;
                    String words = transcript(result);
                    if (!words.isEmpty()) compose.setText(words);
                }
                @Override public void onEvent(int type, Bundle params) { }
            });
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN");
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, onDevice);
            active.startListening(intent);
        } catch (RuntimeException e) {
            destroyRecognizer();
            localStart();
        }
    }

    private void localStart() {
        state.removeCallbacks(timeout);
        state.postDelayed(timeout,45000);
        original = compose.getText().toString();
        listening = true;
        finishing = true;
        refreshControls();
        activityChanged.run();
        state.setText("正在加载内置中文语音…");
        local.start(() -> {
            finishing = false;
            refreshControls();
            state.setText(testOnly?"麦克风测试 · 请说一句中文，不会发送":systemVoice?"系统识别不可用，已切换内置识别 · 请重新说":"正在听 · 内置中文识别");
        }, (words,error) -> {
            finishListening();
            if(testOnly){
                endVoice();
                state.setText(!error.isEmpty()?error:words.isEmpty()?"没有听清，请检查麦克风。":"识别成功（未发送） · "+words);
                return;
            }
            if (words.isEmpty() || busy) {
                endVoice();
                state.setText(error.isEmpty() ? "未识别到语音，请再试一次。" : error);
                return;
            }
            compose.setText(words);
            voiceTurn = true;
            state.setText("已识别，正在发送…");
            send.run();
            voiceTurn = false;
        });
    }

    void permissionResult(boolean granted) {
        boolean shouldStart = requestedPermission;
        requestedPermission = false;
        if (granted && shouldStart && !closed) {
            if (visible) start();
            else startWhenVisible = true;
        } else if (!granted) {
            endVoice();
            state.setText("麦克风未授权，可以继续打字。");
        }
        refreshControls();
    }

    private static String transcript(Bundle result) {
        ArrayList<String> candidates = result.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return candidates == null || candidates.isEmpty() || candidates.get(0) == null ? "" : candidates.get(0).trim();
    }

    private void destroyRecognizer() {
        SpeechRecognizer previous = recognizer;
        recognizer = null;
        if (previous != null) previous.destroy();
    }

    private void finishListening() {
        state.removeCallbacks(timeout);
        local.cancel();
        listening = false;
        finishing = false;
        destroyRecognizer();
        refreshControls();
        activityChanged.run();
    }

    private void readLocal(String text,boolean demo){
        String id="local-"+System.nanoTime();
        utterance=id;
        state.setText("正在准备内置中文声音…");
        refreshControls();
        activityChanged.run();
        reader.read(text,()->state.setText("正在朗读 · 本机中文声音"),
            audio->{
                if(!demo){finishSpeech(id,true);return;}
                state.setText("播放完成，正在用试听音频自检识别…");
                local.check(audio.getSamples(),audio.getSampleRate(),(words,error)->{
                    if(!id.equals(utterance)) return;
                    endVoice();
                    state.setText(!error.isEmpty()?error:words.isEmpty()?"播放完成，未识别出试听音频。":
                        "播放完成 · 本机识别结果「"+words+"」");
                });
            },()->{
                if(!id.equals(utterance)) return;
                clearSpeech();
                if(demo){
                    endVoice();
                    state.setText("内置声音启动失败，请检查媒体播放设备。");
                }else speakSystem(text);
            });
    }

    void speak(String reply) {
        if(mode==Mode.OFF || closed || !visible) return;
        String text=reply.replaceAll("(?s)```.*?```"," 代码请看屏幕。 ").replaceAll("https?://\\S+","链接");
        if(text.length()>400) text=text.substring(0,400)+"。其余内容请看屏幕。";
        readLocal(text,false);
    }
    private void speakSystem(String reply) {
        if (mode == Mode.OFF || !visible) return;
        if (closed || !speakingReady || tts == null || reply.trim().isEmpty()) {
            endVoice();
            state.setText("文字回复已收到，当前没有可用的朗读服务。");
            return;
        }
        Set<Voice> voices = tts.getVoices();
        if (voices != null) {
            for (Voice voice : voices) {
                if ("zh".equals(voice.getLocale().getLanguage()) && !voice.isNetworkConnectionRequired()
                    && tts.setVoice(voice) == TextToSpeech.SUCCESS) {
                    speakWithEngine(reply);
                    return;
                }
            }
        }
        if (systemVoice && tts.setLanguage(Locale.SIMPLIFIED_CHINESE) >= TextToSpeech.LANG_AVAILABLE) {
            speakWithEngine(reply);
        } else {
            endVoice();
            state.setText("文字回复已收到。可在手机安装本机中文语音包，启用后就能朗读。");
        }
    }

    private void speakWithEngine(String reply) {
        String id = "mori-" + System.nanoTime();
        utterance = id;
        if (tts.speak(reply, TextToSpeech.QUEUE_FLUSH, null, id) == TextToSpeech.SUCCESS) {
            state.setText("正在朗读大肥鱼的回复。");
        } else {
            utterance = null;
            endVoice();
            state.setText("朗读未启动；可以直接阅读这条回复。");
        }
        refreshControls();
        activityChanged.run();
    }

    private void finishSpeech(String id, boolean completed) {
        host.runOnUiThread(() -> {
            if (closed || !id.equals(utterance)) return;
            clearSpeech();
            if (completed && mode == Mode.CONTINUOUS && visible && !busy && compose.length() == 0) {
                start();
            } else {
                endVoice();
                state.setText(completed ? "朗读结束。" : "朗读中断，可以继续打字或说话。");
            }
        });
    }

    private void clearSpeech() {
        utterance = null;
        refreshControls();
        activityChanged.run();
    }

    private void stopSpeaking() {
        if (utterance == null) return;
        clearSpeech();
        reader.stop();
        if(tts!=null) tts.stop();
    }

    void replyFailed() {
        if (mode == Mode.OFF) return;
        endVoice();
        state.setText("本轮没有收到回复，请检查聊天中的发送状态。");
    }

    void endVoice() {
        testOnly=false;
        mode = Mode.OFF;
        requestedPermission = false;
        startWhenVisible = false;
        if (listening) {
            compose.setText(original);
            finishListening();
        }
        stopSpeaking();
        refreshControls();
    }

    void foreground(boolean visible) {
        this.visible = visible;
        if (visible && startWhenVisible) {
            startWhenVisible = false;
            start();
        } else if (!visible && !requestedPermission && !startWhenVisible && mode != Mode.OFF) {
            endVoice();
            state.setText("语音已结束。");
        }
    }

    void close() {
        closed = true;
        endVoice();
        reader.close();
        local.close();
        if (tts != null) tts.shutdown();
    }
}
