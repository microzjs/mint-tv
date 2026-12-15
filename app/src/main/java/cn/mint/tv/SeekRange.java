package cn.mint.tv;

final class SeekRange {
    final long start,end;
    SeekRange(long from,long until){start=from;end=Math.max(from+1,until);}
    long clamp(long ms,long now){return Math.max(start,Math.min(Math.min(now,end-1),ms));}
    static int step(long heldMs){return heldMs>=2000?60:10;}
    static long remaining(long end,long at){return Math.max(0,(end-at+999)/1000);}
    static String elapsed(long ms){
        long s=Math.max(0,ms/1000);
        return String.format(java.util.Locale.US,"%02d:%02d:%02d",s/3600,s/60%60,s%60);
    }
}