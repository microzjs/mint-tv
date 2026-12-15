package cn.mint.tv;
import android.content.*;
import java.util.*;
import java.io.*;
import java.net.*;
import org.json.*;

public final class Epg {
 public static final String DEFAULT_URL="https://epg.112114.xyz/pp.xml.gz";
 private static final java.util.concurrent.ExecutorService WORK=java.util.concurrent.Executors.newSingleThreadExecutor();
 public static void schedule(Context c,boolean force,Runnable changed){
  Context app=c.getApplicationContext();
  WORK.execute(()->{try{refresh(app,force);}finally{
   if(changed!=null)new android.os.Handler(android.os.Looper.getMainLooper()).post(changed);
  }});
 }
 public static void defaults(Context c){if(!Store.prefs(c).contains("epgUrl"))Store.prefs(c).edit().putString("epgUrl",DEFAULT_URL).apply();}
 private static String cached;private static JSONObject data=new JSONObject();
 static final String WEEK="https://raw.githubusercontent.com/kuke31/xmlgz/main/all.xml.gz";
 static final String MIRROR="https://cdn.jsdelivr.net/gh/kuke31/xmlgz@main/all.xml.gz";
 static String effective(Context c){
  String url=Store.prefs(c).getString("epgUrl","");
  NetworkProfile profile=Store.activeProfile(c);
  return DEFAULT_URL.equals(url)&&profile!=null&&"fujian/mobile".equals(profile.key())?WEEK:url;
 }
 public static void refresh(Context c,boolean force){
  String url=effective(c);
  SharedPreferences prefs=Store.prefs(c);
  long now=System.currentTimeMillis();
  if(url.isEmpty()||(!force&&url.equals(prefs.getString("guideSource",""))&&now-prefs.getLong("epgAttempt",0)<(prefs.getBoolean("guideOk",false)?6*3600000L:300000L)))return;
  List<Playlist.Channel> channels=Store.channels(c);
  if(channels.isEmpty())return;
  prefs.edit().putString("guideSource",url).putBoolean("guideOk",false).putLong("epgAttempt",now).apply();
  NetworkProfile profile=Store.activeProfile(c);
  boolean local=profile!=null&&"fujian/mobile".equals(profile.key());
  for(String address:WEEK.equals(url)?new String[]{WEEK,MIRROR,"https://raw.githubusercontent.com/CCSH/IPTV/refs/heads/main/e.xml.gz"}:new String[]{url}){
   try{
    List<Object[]> rows=local?new ArrayList<>():null;
    JSONObject parsed=download(address,channels,now,rows);
    if(!url.equals(effective(c)))return;
    if(parsed.length()==0&&(rows==null||rows.isEmpty()))continue;
    if(rows!=null)try(History h=new History(c)){h.save(rows,now);}
    SharedPreferences.Editor edit=prefs.edit();
    if(parsed.length()>0)edit.putString("epgData",parsed.toString());
    edit.putBoolean("guideOk",true).putLong("epgTime",now).putString("epgStatus","已更新 · "+parsed.length()+" 个频道"+(rows==null?"":" · "+rows.size()+" 条节目")).apply();
    return;
   }catch(Exception ignored){}
  }
  prefs.edit().putString("epgStatus","节目单更新失败，已保留缓存").apply();
 }
 static JSONObject download(String address,List<Playlist.Channel> channels,long now,List<Object[]> rows)throws Exception{
  Map<String,String> ids=new HashMap<>();Set<String> names=new HashSet<>();for(Playlist.Channel c:channels){String k=Playlist.key(c.name);names.add(k);if(!c.tvgId.isEmpty())ids.put(c.tvgId,k);}
  URL url=new URL(address);for(int i=0;i<3;i++){if(!url.getProtocol().equals("http")&&!url.getProtocol().equals("https"))throw new IOException("仅支持 HTTP/HTTPS 节目单");
   HttpURLConnection h=(HttpURLConnection)url.openConnection();h.setConnectTimeout(10000);h.setReadTimeout(15000);h.setInstanceFollowRedirects(false);
   try{int status=h.getResponseCode();if(status>=300&&status<400){url=new URL(url,h.getHeaderField("Location"));continue;}if(status!=200)throw new IOException("HTTP "+status);
    try(BufferedInputStream in=new BufferedInputStream(h.getInputStream())){in.mark(2);int a=in.read(),b=in.read();in.reset();
     InputStream xml=a==31&&b==139?new java.util.zip.GZIPInputStream(in):in;return EpgParser.parse(xml,ids,names,now,rows);}
   }finally{h.disconnect();}
  }throw new IOException("重定向过多");
 }
 private static synchronized JSONObject data(Context c){String value=Store.prefs(c).getString("epgData","{}");if(value!=cached){try{data=new JSONObject(value);}catch(Exception e){data=new JSONObject();}cached=value;}return data;}
 public static synchronized String logo(Context c,String channel){JSONObject pair=data(c).optJSONObject(Playlist.key(channel));return pair==null?"":pair.optString("logo","");}
 public static synchronized String summary(Context c,String channel){JSONObject pair=data(c).optJSONObject(Playlist.key(channel));if(pair==null)return "节目资料暂不可用";
  long now=System.currentTimeMillis();JSONObject current=pair.optJSONObject("now"),next=pair.optJSONObject("next");String a="当前节目未知",b="";
  if(current!=null&&current.optLong("start")<=now&&current.optLong("end")>now)a="正在播："+current.optString("title");
  if(next!=null&&next.optLong("start")>now)b="\n接下来："+next.optString("title");
  else if(next!=null&&next.optLong("start")<=now&&next.optLong("end")>now)a="正在播："+next.optString("title");
  return a+b;
 }
}
