package cn.mint.tv;

import android.content.Context;
import android.media.audiofx.AudioEffect;
import android.media.audiofx.LoudnessEnhancer;
import android.util.Log;

/** One effect attached only to the foreground player's audio session. */
final class AudioBoost {
    private final Context context;
    private LoudnessEnhancer effect;
    private int session, gain;
    private boolean unavailable;

    AudioBoost(Context context) {
        this.context=context.getApplicationContext();
        int saved=Store.prefs(this.context).getInt("audioBoostGain",300);
        gain=saved==0||saved==600?saved:300;
    }
    int gain(){return gain;}
    String label(){return gain==0?"原始音量":gain==600?"明显增强（+6dB）":"适度增强（+3dB）";}
    String status(){return gain==0?"已恢复原始音量":unavailable?"此设备暂未启用增强，使用原始音量":session<=0?"下次播放时生效":effect!=null?"已应用于当前播放":"等待音频输出";}
    void attach(int id){
        if(session==id&&(effect!=null||gain==0||unavailable))return;
        if(session!=id){releaseEffect();session=id;unavailable=false;}
        apply();
    }
    void setGain(int value){
        gain=value==0||value==600?value:300;
        Store.prefs(context).edit().putInt("audioBoostGain",gain).apply();
        unavailable=false;apply();
    }
    private void apply(){
        if(gain==0||session<=0){releaseEffect();return;}
        try{
            if(effect==null)effect=new LoudnessEnhancer(session);
            effect.setTargetGain(gain);
            if(effect.setEnabled(true)!=AudioEffect.SUCCESS||!effect.getEnabled())throw new IllegalStateException("effect disabled");
            unavailable=false;
            Log.i("MintAudio","enabled session="+session+" gainMb="+Math.round(effect.getTargetGain()));
        }catch(RuntimeException failure){
            releaseEffect();unavailable=true;
            Log.w("MintAudio","enhancement unavailable; original audio retained",failure);
        }
    }
    private void releaseEffect(){
        if(effect==null)return;
        try{effect.release();}catch(RuntimeException ignored){}finally{effect=null;}
        Log.i("MintAudio","released session="+session);
    }
    void close(){releaseEffect();session=0;unavailable=false;}
}
