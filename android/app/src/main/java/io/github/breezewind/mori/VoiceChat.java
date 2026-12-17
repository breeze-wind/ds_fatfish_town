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
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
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
    private final CheckBox systemVoice;
    private final CheckBox continuous;
    private final TextView state;
    private final Button stop;
    private SpeechRecognizer recognizer;
    private TextToSpeech tts;
    private boolean speakingReady, listening, busy, closed, requestedPermission, voiceTurn;
    private String utterance;
    private String original = "";

    VoiceChat(MainActivity host, LinearLayout root, EditText compose, Runnable send, Runnable activityChanged) {
        this.host = host;
        this.compose = compose;
        this.send = send;
        this.activityChanged = activityChanged;
        continuous = new CheckBox(host);
        continuous.setText("连续语音");
        root.addView(continuous);
        systemVoice = new CheckBox(host);
        systemVoice.setText("允许系统语音服务联网");
        root.addView(systemVoice);
        state = new TextView(host);
        state.setText("点麦克风说话，识别完成会发送文字，并朗读大肥鱼的回复。");
        root.addView(state);
        mic = new Button(host);
        mic.setText("🎙 说话");
        root.addView(mic);
        stop = new Button(host);
        stop.setText("停止朗读");
        stop.setEnabled(false);
        root.addView(stop);
        mic.setOnClickListener(v -> {
            if (listening) {
                mic.setEnabled(false);
                state.setText("正在完成识别…");
                if (recognizer != null) recognizer.stopListening();
            } else {
                start();
            }
        });
        stop.setOnClickListener(v -> {
            stopSpeaking();
            state.setText("朗读已停止。点麦克风可以接着说。");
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
        mic.setEnabled(!busy);
    }

    boolean isListening() { return listening; }
    boolean isSpeaking() { return utterance != null; }

    boolean takeVoiceTurn() {
        boolean wasVoice = voiceTurn;
        voiceTurn = false;
        return wasVoice;
    }

    private void start() {
        if (closed || busy) return;
        if (host.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestedPermission = true;
            host.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MICROPHONE_PERMISSION);
            return;
        }
        destroyRecognizer();
        stopSpeaking();
        boolean onDevice = !systemVoice.isChecked() && Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(host);
        if (!onDevice && !systemVoice.isChecked()) {
            state.setText("手机未提供本机语音识别。可安装离线语音组件，或自行允许系统语音联网。");
            return;
        }
        if (!onDevice && !SpeechRecognizer.isRecognitionAvailable(host)) {
            state.setText("此手机没有可用的系统语音识别服务，仍可打字。");
            return;
        }
        try {
            recognizer = onDevice ? SpeechRecognizer.createOnDeviceSpeechRecognizer(host)
                                  : SpeechRecognizer.createSpeechRecognizer(host);
            original = compose.getText().toString();
            listening = true;
            activityChanged.run();
            mic.setText("说完了");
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
                    finishListening();
                    compose.setText(original);
                    state.setText("没听清或语音服务不可用，请重试。");
                }
                @Override public void onResults(Bundle result) {
                    if (recognizer != active || !listening) return;
                    finishListening();
                    String words = transcript(result);
                    if (words.isEmpty()) {
                        compose.setText(original);
                        state.setText("没有识别到语音。");
                        return;
                    }
                    compose.setText(words);
                    if (busy) {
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
            finishListening();
            state.setText("语音识别暂不可用，可以继续打字。");
        }
    }

    void permissionResult(boolean granted) {
        boolean shouldStart = requestedPermission;
        requestedPermission = false;
        if (granted && shouldStart && !closed) start();
        else if (!granted) state.setText("麦克风未授权，可以继续打字。");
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
        listening = false;
        mic.setText("🎙 说话");
        mic.setEnabled(!busy);
        destroyRecognizer();
        activityChanged.run();
    }

    void speak(String reply) {
        if (closed || !speakingReady || tts == null || reply.trim().isEmpty()) {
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
        if (systemVoice.isChecked() && tts.setLanguage(Locale.SIMPLIFIED_CHINESE) >= TextToSpeech.LANG_AVAILABLE) {
            speakWithEngine(reply);
        } else {
            state.setText("文字回复已收到。可在手机安装本机中文语音包，启用后就能朗读。");
        }
    }

    private void speakWithEngine(String reply) {
        String id = "mori-" + System.nanoTime();
        utterance = id;
        if (tts.speak(reply, TextToSpeech.QUEUE_FLUSH, null, id) == TextToSpeech.SUCCESS) {
            state.setText("正在朗读大肥鱼的回复。");
            stop.setEnabled(true);
            mic.setText("打断并接着说");
        } else {
            utterance = null;
            state.setText("朗读未启动；可以直接阅读这条回复。");
        }
        activityChanged.run();
    }

    private void finishSpeech(String id, boolean completed) {
        host.runOnUiThread(() -> {
            if (closed || !id.equals(utterance)) return;
            clearSpeech();
            if (completed && continuous.isChecked() && !busy && compose.length() == 0) {
                start();
            } else {
                state.setText(completed ? "朗读结束。" : "朗读中断，可以继续打字或说话。");
            }
        });
    }

    private void clearSpeech() {
        utterance = null;
        stop.setEnabled(false);
        if (!listening) mic.setText("🎙 说话");
        activityChanged.run();
    }

    private void stopSpeaking() {
        if (utterance == null) return;
        clearSpeech();
        tts.stop();
    }

    void replyFailed() {
        state.setText("本轮没有收到回复。识别文字保留在输入框。");
    }

    void pause() {
        if (listening) {
            compose.setText(original);
            finishListening();
            state.setText("录音已停止。");
        }
        stopSpeaking();
        continuous.setChecked(false);
    }

    void close() {
        closed = true;
        pause();
        if (tts != null) tts.shutdown();
    }
}
