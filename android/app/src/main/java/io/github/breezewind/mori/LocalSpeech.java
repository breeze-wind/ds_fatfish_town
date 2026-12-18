package io.github.breezewind.mori;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.vosk.android.SpeechService;
import org.vosk.android.RecognitionListener;

final class LocalSpeech {
    interface Callback { void done(String words, String error); }
    private final MainActivity host;
    private final ExecutorService loader = Executors.newSingleThreadExecutor();
    private Model model;
    private Recognizer recognizer;
    private SpeechService service;
    private int generation;

    LocalSpeech(MainActivity host) { this.host = host; }

    private void unpack(String asset, File out) throws Exception {
        String[] entries = host.getAssets().list(asset);
        if (entries != null && entries.length > 0) {
            out.mkdirs();
            for (String item : entries) unpack(asset+"/"+item,new File(out,item));
        } else {
            try (InputStream in = host.getAssets().open(asset)) {
                Files.copy(in,out.toPath(),StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    private void loadModel() throws Exception {
        if(model!=null) return;
        File dir=new File(host.getNoBackupFilesDir(),"cn-022");
        File marker=new File(dir,"ready");
        if(!marker.exists()){
            unpack("vosk-model-small-cn-0.22",dir);
            marker.createNewFile();
        }
        model=new Model(dir.getAbsolutePath());
    }

    // Send generated speech through the same model without opening the microphone.
    void check(float[] audio,int rate,Callback callback){
        int turn=++generation;
        loader.execute(()->{
            try{
                loadModel();
                short[] pcm=new short[(int)(audio.length*16000L/rate)];
                for(int i=0;i<pcm.length;i++){
                    float v=audio[(int)(i*(long)rate/16000)];
                    pcm[i]=(short)(32767*Math.max(-1,Math.min(1,v)));
                }
                try(Recognizer test=new Recognizer(model,16000f)){
                    test.acceptWaveForm(pcm,pcm.length);
                    String words=new JSONObject(test.getFinalResult()).optString("text").replace(" ","");
                    host.runOnUiThread(()->{if(turn==generation) callback.done(words,"");});
                }
            }catch(Exception | LinkageError ex){
                host.runOnUiThread(()->{if(turn==generation) callback.done("","内置识别加载失败，请检查剩余空间。");});
            }
        });
    }

    void start(Runnable ready, Callback callback) {
        int turn = ++generation;
        loader.execute(() -> {
            try {
                loadModel();
                host.runOnUiThread(() -> {
                    if (turn != generation) return;
                    try {
                        recognizer = new Recognizer(model,16000f);
                        service = new SpeechService(recognizer,16000f);
                        if (!service.startListening(new RecognitionListener() {
                            private void result(String json, boolean last) {
                                if (turn != generation) return;
                                String words = "";
                                try { words = new JSONObject(json).optString("text").replace(" ",""); }
                                catch (Exception ignored) {}
                                if (last || !words.isEmpty()) callback.done(words,"");
                            }
                            public void onPartialResult(String s) {}
                            public void onResult(String s) { result(s,false); }
                            public void onFinalResult(String s) { result(s,true); }
                            public void onError(Exception e) { if (turn == generation) callback.done("","录音失败，请检查麦克风占用。"); }
                            public void onTimeout() { if (turn == generation) callback.done("","录音超时，请重试。"); }
                        },30000)) throw new IllegalStateException();
                        ready.run();
                    } catch (Exception | LinkageError ex) { callback.done("","麦克风启动失败，请检查权限。"); }
                });
            } catch (Exception | LinkageError ex) {
                host.runOnUiThread(() -> { if (turn == generation) callback.done("","内置语音模型加载失败，请检查存储空间。"); });
            }
        });
    }

    void stop() { if (service != null) service.stop(); }
    void cancel() {
        generation++;
        if (service != null) { service.cancel(); service.shutdown(); service = null; }
        if (recognizer != null) { recognizer.close(); recognizer = null; }
    }
    void close() {
        cancel();
        loader.execute(() -> { if (model != null) model.close(); });
        loader.shutdown();
    }
}
