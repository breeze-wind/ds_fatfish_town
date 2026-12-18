package io.github.breezewind.mori;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.SystemClock;
import com.k2fsa.sherpa.onnx.GeneratedAudio;
import com.k2fsa.sherpa.onnx.OfflineTts;
import com.k2fsa.sherpa.onnx.OfflineTtsConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

// Model creation, synthesis, playback and release share a single worker.
final class LocalReader {
    private final MainActivity host;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private OfflineTts engine;
    private volatile int generation;

    LocalReader(MainActivity host){ this.host=host; }

    private OfflineTts load(){
        OfflineTtsVitsModelConfig voice=new OfflineTtsVitsModelConfig();
        voice.setModel("mori-tts/model.onnx");
        voice.setTokens("mori-tts/tokens.txt");
        voice.setLexicon("mori-tts/lexicon.txt");
        OfflineTtsConfig config=new OfflineTtsConfig();
        config.getModel().setVits(voice);
        config.getModel().setNumThreads(2);
        config.setRuleFsts("mori-tts/phone.fst,mori-tts/date.fst,mori-tts/number.fst");
        return new OfflineTts(host.getAssets(),config);
    }

    void read(String text,Runnable playing,java.util.function.Consumer<GeneratedAudio> done,Runnable failed){
        int turn=++generation;
        worker.execute(()->{
            try{
                if(engine==null) engine=load();
                GeneratedAudio last=null;
                for(String part:text.split("(?<=[。！？!?\\n])")){
                    for(int i=0;i<part.length();i+=64){
                        if(turn!=generation) return;
                        String phrase=part.substring(i,Math.min(i+64,part.length())).trim();
                        if(phrase.isEmpty()) continue;
                        GeneratedAudio audio=engine.generate(phrase,0,1.0f);
                        if(turn!=generation) return;
                        if(audio.getSamples().length==0) continue;
                        if(last==null) host.runOnUiThread(()->{if(turn==generation) playing.run();});
                        last=audio;
                        play(audio,turn);
                    }
                }
                GeneratedAudio result=last;
                host.runOnUiThread(()->{if(turn!=generation) return; if(result==null) failed.run(); else done.accept(result);});
            }catch(RuntimeException | LinkageError error){
                android.util.Log.w("MoriReader",error.getClass().getSimpleName());
                host.runOnUiThread(()->{if(turn==generation) failed.run();});
            }
        });
    }

    private void play(GeneratedAudio audio,int turn){
        float[] data=audio.getSamples();
        int rate=audio.getSampleRate();
        AudioTrack track=new AudioTrack.Builder()
            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                .setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(data.length*4).build();
        try{
            if(track.write(data,0,data.length,AudioTrack.WRITE_BLOCKING)!=data.length)
                throw new IllegalStateException();
            if(turn!=generation) return;
            track.play();
            long deadline=SystemClock.elapsedRealtime()+3000+1000L*data.length/rate;
            while(turn==generation && track.getPlaybackHeadPosition()<data.length){
                if(SystemClock.elapsedRealtime()>deadline) throw new IllegalStateException();
                SystemClock.sleep(24);
            }
        }finally{track.release();}
    }
    void stop(){generation++;}
    void close(){
        stop();
        worker.execute(()->{if(engine!=null) engine.release();});
        worker.shutdown();
    }
}
