package cn.mint.tv;

import android.app.job.*;
import android.os.*;
import android.graphics.SurfaceTexture;
import android.view.Surface;
import androidx.media3.common.*;
import androidx.media3.exoplayer.*;
import androidx.media3.datasource.*;
import androidx.media3.exoplayer.source.*;
import org.json.*;

/** Sequential real decoder probes; no audio output or audio focus. Progress survives process death. */
@androidx.media3.common.util.UnstableApi
public class ProbeJob extends JobService {
    final Handler handler=new Handler(Looper.getMainLooper());
    ExoPlayer probe;SurfaceTexture texture;Surface surface;JobParameters params;
    JSONArray tasks,partial;String epoch;int channel,url;long started,budgetRevision;boolean active,testing,single,hardware; JSONObject singleTask;
    long probeStart; Runnable timeout;int runGeneration,attempt,decodedWidth,decodedHeight;
    public boolean onStartJob(JobParameters p){
        active=true;final int run=++runGeneration;Store.IO.execute(()->{try{LocalState.open(this);handler.post(()->{if(active&&run==runGeneration&&!begin(p)){active=false;jobFinished(p,false);}});}catch(Exception e){handler.post(()->{if(active&&run==runGeneration){active=false;jobFinished(p,true);}});}});return true;
    }
    boolean begin(JobParameters p){
        params=p;epoch=Store.prefs(this).getString("healthEpoch","");
        if(!Health.valid(this))return false;single=false;
        try{tasks=new JSONArray(Store.prefs(this).getString("healthTasks","[]"));partial=new JSONArray(Store.prefs(this).getString("healthPartial","[]"));}
        catch(Exception e){return false;}
        channel=Store.prefs(this).getInt("healthChannel",0);url=Store.prefs(this).getInt("healthUrl",0);
        try{JSONArray queue=new JSONArray(Store.prefs(this).getString("healthPriority","[]"));if(queue.length()>0){single=true;singleTask=queue.getJSONObject(0);url=Store.prefs(this).getInt("healthSingleUrl",0);partial=new JSONArray(Store.prefs(this).getString("healthSinglePartial","[]"));}}catch(Exception ignored){}
        active=true;started=SystemClock.elapsedRealtime();handler.post(this::next);return true;
    }
    boolean current(){return active&&epoch.equals(Store.prefs(this).getString("healthEpoch",""))&&Health.valid(this);}
    void next(){
        release();if(!current()){finish(false);return;}
        if(SystemClock.elapsedRealtime()-started>240000){finish(true);return;}
        if(!single&&url==0){try{JSONArray queue=new JSONArray(Store.prefs(this).getString("healthPriority","[]"));if(queue.length()>0){single=true;singleTask=queue.getJSONObject(0);url=Store.prefs(this).getInt("healthSingleUrl",0);partial=new JSONArray(Store.prefs(this).getString("healthSinglePartial","[]"));}}catch(Exception ignored){}}
        if(!single&&channel>=tasks.length()){
            synchronized(Health.class){if(!current()){finish(false);return;}Store.prefs(this).edit().putBoolean("healthDone",true).putLong("healthRevision",System.currentTimeMillis()).apply();}finish(false);return;
        }
        if(SystemClock.elapsedRealtime()<ProbeBudget.yieldUntil){handler.postDelayed(this::next,1000);return;}
        android.app.ActivityManager.MemoryInfo memory=new android.app.ActivityManager.MemoryInfo();getSystemService(android.app.ActivityManager.class).getMemoryInfo(memory);
        if(memory.lowMemory){finish(true);return;}
        JSONObject task=single?singleTask:tasks.optJSONObject(channel);JSONArray urls=task.optJSONArray("urls");
        boolean skip=!task.optBoolean("manual")&&(HongKong.preset(task.optString("name"))!=null||"VIUTV".equals(task.optString("name")));
        if(skip||url>=urls.length()){
            if(skip){
                synchronized(Health.class){
                    if(!current())return;
                    android.content.SharedPreferences.Editor edit=Store.prefs(this).edit();
                    if(single){
                        try{
                            JSONArray q=new JSONArray(Store.prefs(this).getString("healthPriority","[]"));
                            q.remove(0);edit.putString("healthPriority",q.toString()).putInt("healthSingleUrl",0).putString("healthSinglePartial","[]");
                        }catch(Exception e){finish(false);return;}
                    }else edit.putInt("healthChannel",channel+1).putInt("healthUrl",0).putString("healthPartial","[]");
                    edit.apply();
                }
            }else
            if(!Health.record(this,epoch,task,partial,single?-1:channel+1)){finish(false);return;}
            if(single){single=false;url=Store.prefs(this).getInt("healthUrl",0);try{partial=new JSONArray(Store.prefs(this).getString("healthPartial","[]"));}catch(Exception e){partial=new JSONArray();}}else{channel++;url=0;partial=new JSONArray();}handler.post(this::next);return;
        }
        android.net.NetworkInfo network=getSystemService(android.net.ConnectivityManager.class).getActiveNetworkInfo();
        if(network==null||!network.isConnected()){finish(true);return;}
        hardware=false;startProbe(urls.optString(url));
    }
    void startProbe(String address){
        probeStart=SystemClock.elapsedRealtime();final int probeAttempt=++attempt;budgetRevision=ProbeBudget.revision;decodedWidth=0;decodedHeight=0;testing=true; if(address.startsWith("rtp://")||address.startsWith("rtsp://")){complete(-1);return;}
        try{
            DefaultRenderersFactory renderers=new DefaultRenderersFactory(this).setMediaCodecSelector((mime,secure,tunnel)->{
                java.util.List<androidx.media3.exoplayer.mediacodec.MediaCodecInfo> all=androidx.media3.exoplayer.mediacodec.MediaCodecSelector.DEFAULT.getDecoderInfos(mime,secure,tunnel);
                java.util.List<androidx.media3.exoplayer.mediacodec.MediaCodecInfo> software=new java.util.ArrayList<>();
                for(androidx.media3.exoplayer.mediacodec.MediaCodecInfo codec:all)if(codec.softwareOnly)software.add(codec);
                return hardware?all:software;
            });
            HttpDataSource.Factory http=LiveNetwork.http(this);
            probe=new ExoPlayer.Builder(this,renderers).setLoadControl(new DefaultLoadControl.Builder().setBufferDurationsMs(1000,2500,250,500).build()).setMediaSourceFactory(new DefaultMediaSourceFactory(new DefaultDataSource.Factory(this,http))).build();
            probe.setTrackSelectionParameters(probe.getTrackSelectionParameters().buildUpon().setViewportSize(Integer.MAX_VALUE,Integer.MAX_VALUE,false).setForceHighestSupportedBitrate(true).build());
            probe.setVolume(0);probe.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).build(),false);
            texture=new SurfaceTexture(0);surface=new Surface(texture);probe.setVideoSurface(surface);
            probe.addListener(new Player.Listener(){
                public void onVideoSizeChanged(VideoSize size){if(probeAttempt==attempt){decodedWidth=size.width;decodedHeight=size.height;}}
                public void onRenderedFirstFrame(){if(probeAttempt==attempt){Format f=probe.getVideoFormat();if(f!=null&&f.width>0&&f.height>0){decodedWidth=f.width;decodedHeight=f.height;}complete(1);}}
                public void onPlayerError(PlaybackException e){
                    // Decoder / resource limitations are inconclusive, never hide a possibly playable channel.
                    if(probeAttempt!=attempt)return;
                    if(ProbePolicy.retryHardware(e.errorCode,ProbeBudget.foreground,hardware)){release();hardware=true;startProbe(address);return;}
                    complete(ProbePolicy.verdict(e.errorCode));
                }
            });
            if(hardware)ProbeBudget.cancelHardware=()->{if(probeAttempt==attempt){complete(0);release();}};
            timeout=()->{if(probeAttempt==attempt)complete(0);};handler.postDelayed(timeout,hardware?5000:14000);
            probe.setMediaItem(StreamItem.from(address));probe.prepare();probe.play();
        }catch(Exception e){complete(0);}
    }
    void complete(int result){
        if(!testing||!current())return;if(budgetRevision!=ProbeBudget.revision||SystemClock.elapsedRealtime()<ProbeBudget.yieldUntil){release();handler.postDelayed(this::next,1000);return;}testing=false;if(timeout!=null)handler.removeCallbacks(timeout);
        android.net.NetworkInfo n=getSystemService(android.net.ConnectivityManager.class).getActiveNetworkInfo();
        if(n==null||!n.isConnected()){finish(true);return;}
        synchronized(Health.class){if(!current())return;partial.put(SourceRanking.sample(result,decodedWidth,decodedHeight,result==1?Math.max(1,SystemClock.elapsedRealtime()-probeStart):0));url++;
            Store.prefs(this).edit().putInt(single?"healthSingleUrl":"healthUrl",url).putString(single?"healthSinglePartial":"healthPartial",partial.toString()).apply();}

        handler.post(this::next);
    }
    void release(){ProbeBudget.cancelHardware=null;attempt++;if(timeout!=null)handler.removeCallbacks(timeout);testing=false;
        if(probe!=null){probe.release();probe=null;}if(surface!=null){surface.release();surface=null;}if(texture!=null){texture.release();texture=null;}}
    void finish(boolean retry){active=false;handler.removeCallbacksAndMessages(null);release();if(params!=null)jobFinished(params,retry);}
    public boolean onStopJob(JobParameters p){runGeneration++;active=false;handler.removeCallbacksAndMessages(null);release();return true;}
    public void onDestroy(){runGeneration++;active=false;handler.removeCallbacksAndMessages(null);release();super.onDestroy();}
}
