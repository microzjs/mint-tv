package cn.mint.tv;

import android.app.*;
import android.view.*;
import android.widget.*;
import android.graphics.Color;
import androidx.media3.common.MediaItem;
import java.util.*;
import java.util.concurrent.*;
import okhttp3.*;

@androidx.media3.common.util.UnstableApi
final class Replay {
    private final MainActivity a;
    private volatile int serial;
    private long base, frozen;
    private boolean pending,archiveMode;
    private EpgParser.Entry program;
    private long lookupAfter;
    private TextView badge,notice;
    private Dialog controlsDialog;
    private SeekRange seekRange;
    private EpgParser.Entry seekProgram;
    private int direction;
    private long downAt;
    private SeekBar seekBar;
    private Runnable dismissControls;
    private String mode(){return archiveMode?"回看":"时移";}
    private TextView overlay(int gravity,int margin){
        TextView v=a.text("",13,a.TEXT);
        v.setPadding(a.dp(10),a.dp(4),a.dp(10),a.dp(4));
        v.setBackground(a.shape(0xd0101c22,0x50608072));
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(-2,-2,gravity);
        p.setMargins(0,a.dp(12),a.dp(16),a.dp(margin));
        a.root.addView(v,p);v.setVisibility(View.GONE);return v;
    }
    void tick(){
        if(!active()||a.player==null||a.stopped){
            if(badge!=null){badge.setVisibility(View.GONE);notice.setVisibility(View.GONE);}
            return;
        }
        long at=position();
        if(program!=null&&at>=program.end){program=null;lookupAfter=0;}
        if(archiveMode&&program==null&&at>=lookupAfter){
            lookupAfter=at+30000;
            int ticket=serial;
            String name=a.current.name;
            worker.execute(()->{
                try(History h=new History(a)){
                    EpgParser.Entry next=h.at(name,at);
                    if(next!=null)a.handler.post(()->{if(ticket==serial&&archiveMode)program=next;});
                }catch(Exception ignored){}
            });
        }
        if(badge==null){
            badge=overlay(Gravity.TOP|Gravity.RIGHT,0);
            notice=overlay(Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL,58);
        }
        badge.setText(mode());badge.setTextColor(a.GREEN);
        badge.setVisibility(a.fullscreen?View.VISIBLE:View.GONE);
        badge.bringToFront();
        long left=program==null?0:SeekRange.remaining(program.end,at);
        boolean visible=a.fullscreen&&left>0&&left<=10&&a.player.isPlaying()&&!pending;
        notice.setVisibility(visible?View.VISIBLE:View.GONE);
        if(visible)notice.setText("当前节目还剩"+left+"秒结束，即将自动进入下个节目");
    }
    private String preferred;
    private final Set<String> failed=new HashSet<>();
    boolean retry(){
        if(base==0||preferred==null||pending||frozen!=0)return false;
        failed.add(preferred);
        long resume=position();
        preferred=null;
        a.cancelTimeout();a.player.stop();
        load(resume);
        return true;
    }
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    Replay(MainActivity a){this.a=a;}
    static boolean local(android.content.Context c){
        NetworkProfile p=Store.activeProfile(c);
        return p!=null&&"fujian/mobile".equals(p.key());
    }
    boolean enabled(){return eligible(a.current);}
    boolean eligible(Playlist.Channel channel){
        if(channel==null||!local(a))return false;
        for(String url:channel.urls)if(Archive.eligible(url))return true;
        return false;
    }
    boolean mismatched(androidx.media3.common.Timeline timeline){
        if(base==0||pending||timeline.isEmpty())return false;
        long actual=timeline.getWindow(0,new androidx.media3.common.Timeline.Window()).windowStartTimeMs;
        return actual!=androidx.media3.common.C.TIME_UNSET&&Math.abs(actual-base)>15000;
    }
    boolean active(){return base!=0||frozen!=0;}
    void reset(){cancelControls();archiveMode=false;program=null;lookupAfter=0;serial++;pending=false;base=frozen=0;preferred=null;failed.clear();tick();}
    void destroy(){reset();worker.shutdownNow();}
    long position(){
        if(frozen!=0)return frozen;
        if(base!=0)return base+a.player.getCurrentPosition();
        long offset=a.player.getCurrentLiveOffset();
        return System.currentTimeMillis()-(offset>=0?offset:25000);
    }
    String label(){return (frozen!=0?"已暂停 · ":mode()+" · ")+Archive.format(position(),"MM-dd HH:mm:ss");}
    void live(){reset();a.trySource();a.updateEpg();}
    void ended(){
        if(pending||frozen!=0)return;
        long next=position();
        if(System.currentTimeMillis()-next<35000||next<=base+1000)live();
        else request(next);
    }
    void pause(){
        if(frozen!=0){request(frozen);return;}
        serial++;pending=false;frozen=position();a.player.pause();a.cancelTimeout();
        a.toast(label());a.updateEpg();
    }
    void request(long target){failed.clear();load(target);}
    void load(long target){load(a.current,target);}
    void choose(Playlist.Channel channel,long target,EpgParser.Entry entry){
        if(a.drawerOpen)a.closeDrawer();
        failed.clear();
        load(channel,target,true,entry);
    }
    void load(Playlist.Channel channel,long target){load(channel,target,archiveMode,program);}
    void load(Playlist.Channel channel,long target,boolean archive,EpgParser.Entry entry){
        boolean switching=channel!=a.current;
        long now=System.currentTimeMillis();
        if(!eligible(channel)||target<now-Archive.WEEK){if(!switching&&active())live();a.toast("已超出回看范围");return;}
        if(target>now-12000){if(switching)a.play(channel);else live();return;}
        final int token=++serial;
        pending=true;
        final long from=Math.max(now-Archive.WEEK,target-15000);
        final long end=Math.min(now,target+1800000);
        ArrayList<String> lines=new ArrayList<>();
        if(!switching&&preferred!=null)lines.add(preferred);
        for(int i:(switching?Health.order(a,channel):a.sourceOrder)){
            String s=channel.urls.get(i);
            if(!failed.contains(s)&&Archive.eligible(s)&&!lines.contains(s))lines.add(s);
        }
        if(!active())a.toast("正在查找 "+Archive.format(target,"MM-dd HH:mm"));
        worker.execute(()->{
            OkHttpClient client=LiveNetwork.client(a).newBuilder().callTimeout(5,TimeUnit.SECONDS).build();
            for(String line:lines){
                if(serial!=token)return;
                String url=Archive.url(line,from,end);
                try(Response r=client.newCall(new Request.Builder().url(url).build()).execute()){
                    if(!r.isSuccessful())continue;
                    long first=Archive.timestamp(r.peekBody(256*1024).string(),from);
                    if(first<0)continue;
                    a.handler.post(()->{
                        if(token!=serial||a.stopped)return;
                        pending=false;
                        if(!eligible(channel))return;
                        if(switching)a.selectPlaybackChannel(channel);
                        archiveMode=archive;program=entry;lookupAfter=0;preferred=line;base=first;frozen=0;
                        a.generation++;a.cancelTimeout();a.rendered=false;
                        android.util.Log.i("MintSeek","archive accepted offsetSec="+((System.currentTimeMillis()-target)/1000));
                        a.player.setMediaItem(MediaItem.fromUri(url),Math.max(0,target-first));
                        a.player.prepare();a.player.play();a.armTimeout();a.updateEpg();
                    });
                    return;
                }catch(Exception ignored){}
            }
            a.handler.post(()->{
                if(token!=serial)return;
                pending=false;
                a.toast("该频道此时段暂无回看");
                if(!switching&&active())live();
            });
        });
    }
    long today(){
        long now=System.currentTimeMillis();
        return now-(now+28800000)%Archive.DAY;
    }
    void dates(){
        int i=a.drawerOpen?a.drawerChannels.getSelectedItemPosition():-1;
        Playlist.Channel channel=i>=0&&i<a.drawerVisible.size()?a.drawerVisible.get(i):a.current;
        if(!eligible(channel)){a.toast("该频道暂无回看");return;}
        Guide guide=new Guide(channel);
        if(a.drawerOpen){
            View panel=a.drawer;
            a.handler.removeCallbacks(a.autoHideDrawer);
            panel.setVisibility(View.INVISIBLE);
            a.statsHost.setVisibility(View.INVISIBLE);
            guide.dialog.setOnDismissListener(d->{
                if(a.drawerOpen&&panel==a.drawer&&!a.stopped){
                    panel.setVisibility(View.VISIBLE);
                    a.statsHost.setVisibility(View.VISIBLE);
                    a.drawerChannels.requestFocus();
                    if(i>=0)a.drawerChannels.setSelection(i);
                    a.resetDrawerTimeout();
                }
            });
        }
        guide.show();
    }
    final class Guide {
        final Dialog dialog=new Dialog(a,android.R.style.Theme_Material_Dialog_NoActionBar);
        final ListView dates=a.list(), shows=a.list();
        final MainActivity.RowsAdapter days=a.new RowsAdapter(true), programs=a.new RowsAdapter(true);
        final TextView heading=a.text("",16,a.GREEN);
        final Playlist.Channel channel;
        final String name;
        Guide(Playlist.Channel c){channel=c;name=c.name;if(c!=a.current)target=System.currentTimeMillis();}
        final long anchor=today();
        final List<EpgParser.Entry> rows=new ArrayList<>();
        int selected=-1,revision;
        long target=active()?position():System.currentTimeMillis();
        boolean loading;
        void show(){
            LinearLayout box=a.col(),body=a.row();
            box.setBackgroundColor(0xf5101c22);
            box.setPadding(a.dp(12),a.dp(8),a.dp(12),a.dp(10));
            a.add(box,heading,-1,30);
            a.add(box,a.text("上下选择  ·  右键进入节目  ·  左键返回日期  ·  确定播放",12,a.TEXT),-1,22);
            box.addView(body,new LinearLayout.LayoutParams(-1,0,1));
            body.addView(dates,new LinearLayout.LayoutParams(a.dp(112),-1));
            LinearLayout.LayoutParams col=new LinearLayout.LayoutParams(0,-1,1);
            col.leftMargin=a.dp(10);body.addView(shows,col);
            for(int i=0;i<=7;i++){
                long t=anchor-i*Archive.DAY;
                char week="四五六日一二三".charAt((int)((t+28800000L)/Archive.DAY%7));
                days.rows.add((i==0?"今天":i==1?"昨天":"周"+week)+"  "+Archive.format(t,"MM/dd"));
            }
            dates.setAdapter(days);shows.setAdapter(programs);
            dates.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
                public void onNothingSelected(AdapterView<?> p){}
                public void onItemSelected(AdapterView<?> p,View v,int i,long id){select(i);}
            });
            dates.setOnItemClickListener((p,v,i,id)->{select(i);if(!a.isTv())return;shows.requestFocus();});
            shows.setOnItemClickListener((p,v,i,id)->{
                if(loading)return;
                if(i<rows.size()){dialog.dismiss();choose(channel,rows.get(i).start,rows.get(i));}
                else if(i==rows.size()){dialog.dismiss();manual(channel,anchor-selected*Archive.DAY);}
                else{loading=true;heading.setText("正在更新节目单…");Epg.schedule(a,true,()->{
                    if(dialog.isShowing()&&!a.stopped)read(false);
                });}
            });
            dialog.setOnKeyListener((d,k,e)->{
                if(k!=KeyEvent.KEYCODE_DPAD_LEFT&&k!=KeyEvent.KEYCODE_DPAD_RIGHT)return false;
                if(e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0){
                    if(k==KeyEvent.KEYCODE_DPAD_LEFT){dates.requestFocus();dates.setSelection(selected);}
                    else shows.requestFocus();
                }
                return true;
            });
            dialog.setContentView(box);dialog.show();
            dialog.getWindow().setLayout(Math.min(a.dp(630),a.root.getWidth()-a.dp(12)),Math.min(a.dp(470),a.root.getHeight()-a.dp(20)));
            int initial=(int)Math.max(0,Math.min(7,(anchor+Archive.DAY-1-target)/Archive.DAY));
            dates.requestFocus();dates.setSelection(initial);select(initial);
        }
        void select(int i){
            if(i<0||i==selected)return;
            int pos=shows.getSelectedItemPosition();
            if(pos>=0&&pos<rows.size())target=rows.get(pos).start;
            selected=i;dates.setItemChecked(i,true);read(true);
        }
        void read(boolean refresh){
            int ticket=++revision;
            long midnight=anchor-selected*Archive.DAY;
            String title=name+"   ·   "+days.rows.get(selected);
            heading.setText(title);
            loading=true;rows.clear();programs.rows.clear();programs.rows.add("正在读取…");programs.notifyDataSetChanged();
            worker.execute(()->{
                List<EpgParser.Entry> data=new ArrayList<>();
                boolean enabled=!Epg.effective(a).isEmpty();
                if(enabled)try(History h=new History(a)){data.addAll(h.day(name,midnight,System.currentTimeMillis()));}
                catch(Exception ignored){}
                a.handler.post(()->{
                    if(ticket!=revision||!dialog.isShowing()||a.stopped)return;
                    if(enabled&&data.isEmpty()&&refresh){
                        Epg.schedule(a,false,()->{if(ticket==revision&&dialog.isShowing()&&!a.stopped)read(false);});
                        return;
                    }
                    rows.addAll(data);programs.rows.clear();
                    long now=System.currentTimeMillis();
                    long wanted=midnight+(target+28800000L)%Archive.DAY;
                    int focus=0;
                    for(EpgParser.Entry entry:rows){
                        if(entry.start<=wanted&&entry.end>wanted)focus=programs.rows.size();
                        programs.rows.add(Archive.format(entry.start,"HH:mm")+"   "+entry.title+(entry.end>now?" · 从头看":""));
                    }
                    if(rows.isEmpty())heading.setText(title+(enabled?" · 暂无节目":" · 节目单已关闭"));
                    programs.rows.add("按时间回看…");
                    if(enabled&&rows.isEmpty())programs.rows.add("更新节目单");
                    loading=false;programs.notifyDataSetChanged();shows.setSelectionFromTop(focus,a.dp(72));
                });
            });
        }
    }
    void manual(Playlist.Channel channel,long midnight){
        long now=System.currentTimeMillis();
        int first=(int)Math.max(0,(now-Archive.WEEK-midnight+59999)/60000);
        int last=(int)Math.min(1439,(now-midnight)/60000);
        if(first>last){a.toast("已超出回看范围");return;}
        String[] hours=new String[last/60-first/60+1];
        for(int i=0;i<hours.length;i++)hours[i]=String.format(Locale.US,"%02d 时",first/60+i);
        new AlertDialog.Builder(a).setTitle(Archive.format(midnight,"MM-dd")+" · 选择小时")
          .setItems(hours,(d,i)->{
            int hour=(first/60+i)*60;
            int from=Math.max(first,hour),to=Math.min(last,hour+59);
            String[] minutes=new String[to-from+1];
            for(int j=0;j<minutes.length;j++)minutes[j]=Archive.format(midnight+(from+j)*60000L,"HH:mm");
            new AlertDialog.Builder(a).setTitle("选择分钟").setItems(minutes,(v,j)->choose(channel,midnight+(from+j)*60000L,null)).show();
          }).show();
    }
    private LinearLayout remote;
    private final Runnable hideRemote=this::removeRemote;
    boolean showingSeek(){return remote!=null;}
    private void removeRemote(){
        if(remote!=null){a.root.removeView(remote);remote=null;}
    };
    void cancelControls(){
        a.handler.removeCallbacks(hideRemote);hideRemote.run();
        direction=0;a.handler.removeCallbacks(repeatSeek);
        if(controlsDialog!=null)controlsDialog.dismiss();
        controlsDialog=null;
    }
    private final Runnable repeatSeek=new Runnable(){
        public void run(){
            if(direction==0)return;
            long held=android.os.SystemClock.uptimeMillis()-downAt;
            seekBar.incrementProgressBy(direction*SeekRange.step(held));
            a.handler.postDelayed(this,250);
        }
    };
    boolean seekKey(KeyEvent event){
        int k=event.getKeyCode();
        if(k!=KeyEvent.KEYCODE_DPAD_LEFT&&k!=KeyEvent.KEYCODE_DPAD_RIGHT)return false;
        if(event.getAction()==KeyEvent.ACTION_DOWN){
            if(direction!=0||event.getRepeatCount()!=0)return true;
            if(controlsDialog==null||!controlsDialog.isShowing()){
                a.handler.removeCallbacks(hideRemote);
                if(remote==null)controls(1);
            }else a.handler.removeCallbacks(dismissControls);
            direction=k==KeyEvent.KEYCODE_DPAD_LEFT?-1:1;
            downAt=event.getEventTime();
            seekBar.incrementProgressBy(direction*10);
            a.handler.postDelayed(repeatSeek,500);
        }else if(event.getAction()==KeyEvent.ACTION_UP&&direction!=0){
            direction=0;a.handler.removeCallbacks(repeatSeek);
            if(!event.isCanceled())commitSeek();
            else cancelControls();
        }
        return true;
    }
    private void commitSeek(){
        long target=seekRange.clamp(seekRange.start+seekBar.getProgress()*1000L,System.currentTimeMillis());
        EpgParser.Entry selected=seekProgram;
        if(remote!=null){
            a.handler.removeCallbacks(hideRemote);a.handler.postDelayed(hideRemote,1800);
        }else cancelControls();
        android.util.Log.i("MintSeek","release mode="+mode()+" deltaSec="+((target-position())/1000));
        if(selected!=null)target=Math.min(target,Math.max(selected.start,selected.end-1000));
        if(base!=0&&target>=base&&target-base<a.player.getDuration()){
            serial++;pending=false;program=selected;frozen=0;
            a.player.seekTo(target-base);a.player.play();tick();
        }else{
            failed.clear();load(a.current,target,archiveMode,selected);
        }
    }
    void controls(int step){
        if(a.drawerOpen)a.closeDrawer();
        if(step==0)cancelControls();
        Dialog d=step==0?new Dialog(a,android.R.style.Theme_Material_Dialog_NoActionBar):null;
        LinearLayout box=a.col();box.setPadding(a.dp(16),a.dp(8),a.dp(16),a.dp(8));
        TextView title=a.text("",15,Color.WHITE);box.addView(title);
        long now=System.currentTimeMillis();
        controlsDialog=d;
        seekProgram=program;
        seekRange=program==null?new SeekRange(Math.max(now-Archive.WEEK,Math.min(position()-1800000,now-3600000)),now):new SeekRange(program.start,program.end);
        long start=seekRange.start;
        SeekBar bar=new SeekBar(a);
        seekBar=bar;bar.setMax((int)((seekRange.end-start)/1000));bar.setKeyProgressIncrement(10);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int p,boolean user){
                int limit=(int)Math.min(b.getMax(),(System.currentTimeMillis()-start)/1000);
                if(p>limit&&limit>=0){b.setProgress(limit);return;}
                title.setText(seekProgram==null?a.current.name+"    "+Archive.format(start+p*1000L,"MM-dd HH:mm:ss"):
                    SeekRange.elapsed(p*1000L)+" / "+SeekRange.elapsed(seekRange.end-start)+"    "+seekProgram.title);
            }
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){commitSeek();}
        });
        bar.setProgress((int)((position()-start)/1000));
        bar.setOnKeyListener((v,k,e)->{
            if(k!=KeyEvent.KEYCODE_DPAD_CENTER&&k!=KeyEvent.KEYCODE_ENTER)return false;
            if(e.getAction()==KeyEvent.ACTION_UP){commitSeek();}
            return true;
        });
        a.add(box,bar,-1,44);
        if(d==null){
            remote=box;bar.setFocusable(false);box.addView(a.text("↓ 暂停 / 回到直播",12,a.GREEN));
            box.setBackground(a.shape(0xeb101c22,0x605c8274));
            FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(Math.min(a.dp(640),a.root.getWidth()-a.dp(24)),-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
            lp.bottomMargin=a.dp(24);a.root.addView(box,lp);
            return;
        }
        LinearLayout buttons=a.row();box.addView(buttons);
        buttons.addView(a.button(frozen==0?"暂停":"继续",()->{d.dismiss();pause();}));
        buttons.addView(a.button("回到直播",()->{d.dismiss();live();}));
        d.setContentView(box);d.show();d.getWindow().setGravity(Gravity.BOTTOM);
        d.getWindow().setLayout(Math.min(a.dp(640),a.root.getWidth()),-2);
        bar.requestFocus();
        Runnable hide=d::dismiss;dismissControls=hide;
        d.setOnDismissListener(dialog->{a.handler.removeCallbacks(hide);if(controlsDialog==d)cancelControls();});
        d.getWindow().getDecorView().getViewTreeObserver().addOnGlobalFocusChangeListener((old,v)->{
            a.handler.removeCallbacks(hide);a.handler.postDelayed(hide,8000);
        });
        d.setOnKeyListener((dialog,key,event)->{
            if(bar.hasFocus()&&seekKey(event))return true;
            a.handler.removeCallbacks(hide);a.handler.postDelayed(hide,8000);return false;
        });
        a.handler.postDelayed(hide,8000);
    }
}
