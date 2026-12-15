package cn.mint.tv;

import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.*;

final class Archive {
    static final long DAY=86400000L, WEEK=7*DAY;
    static final TimeZone ZONE=TimeZone.getTimeZone("Asia/Shanghai");
    static String format(long ms,String pattern){
        SimpleDateFormat f=new SimpleDateFormat(pattern,Locale.US);
        f.setTimeZone(ZONE);
        return f.format(new Date(ms));
    }
    static boolean eligible(String url){
        return url!=null&&url.matches("http://([0-9]{1,3}(?:[.][0-9]{1,3}){3}|ott[.][a-z]{2}[.]chinamobile[.]com)/PLTV/88888888/224/[0-9]+/index[.]m3u8");
    }
    static boolean hasEligible(List<Playlist.Channel> channels){
        if(channels==null)return false;
        for(Playlist.Channel c:channels)for(String url:c.urls)if(eligible(url))return true;
        return false;
    }
    static String url(String live,long start,long end){
        if(!eligible(live)||end<=start)throw new IllegalArgumentException();
        return live.replace("/PLTV/","/TVOD/")+"?playseek="+format(start,"yyyyMMddHHmmss")+"-"+format(end,"yyyyMMddHHmmss");
    }
    static long timestamp(String body,long target)throws Exception{
        Matcher m=Pattern.compile("(?m)^#EXT-X-PROGRAM-DATE-TIME:([0-9T:-]{19})(?:[.][0-9]+)?Z\\s*$").matcher(body);
        if(!body.startsWith("#EXTM3U")||!body.contains("#EXTINF:")||!body.contains("#EXT-X-ENDLIST")||!m.find())return -1;
        SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss",Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));f.setLenient(false);
        long start=f.parse(m.group(1)).getTime();
        return Math.abs(start-target)<=15000?start:-1;
    }
}