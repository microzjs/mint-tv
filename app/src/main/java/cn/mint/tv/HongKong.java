package cn.mint.tv;

import java.util.*;
import java.util.regex.Pattern;

final class HongKong {
    static final String SOURCE="https://raw.githubusercontent.com/jiandantv/IPTV2026/main/live_lite.m3u";
    static final String GROUP="台港澳";
    static final List<String> NAMES=Arrays.asList("TVB翡翠","TVB明珠","TVB无线新闻","TVB星河",
        "TVB娱乐新闻","RTHK32","凤凰香港");
    static String preset(String name){
        switch(name){
        case "TVB翡翠": return "578209e15c90a3e10437c6bf4907281fbdec3cad08812979027460f6e5db82be";
        case "TVB明珠": return "b0ecda1eeffaaae912bbf6bac5e78d7dbf43376934a146dd87aa84be4f94edb5";
        case "TVB无线新闻": return "581324a981de8358db42c9ef9b3c21c4f21bb59fb1f98bd8d46cbefdfcbdde60";
        case "TVB星河": return "659cf4967903baf9d4394a26ca38685e033bb3488e73fd0e6065f6bc6b074b21";
        case "TVB娱乐新闻": return "3975a2b5ccf2e60ff14005cd80b2e934772a5c31354adb24e680b0dd1feb686b";
        case "RTHK32": return "37ed3d3f656738c68b7a1e4c4dbab98c6504308ef2d1daac0474b5aac2a7268e";
        case "凤凰香港": return "d232d09c97dae29c76c890d8dc22ef9e7f9af791944413e139523c035b6a9c73";
        default: return null;
        }
    }
    static int preferred(Playlist.Channel ch){
        String target=preset(ch.name);
        if(target==null||!GROUP.equals(ch.group))return -1;
        try{
            java.security.MessageDigest sha=java.security.MessageDigest.getInstance("SHA-256");
            for(int i=0;i<ch.urls.size();i++){
                byte[] digest=sha.digest(ch.urls.get(i).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                int j=0;
                while(j<digest.length&&(digest[j]&255)==Integer.parseInt(target.substring(j*2,j*2+2),16))j++;
                if(j==digest.length)return i;
            }
        }catch(java.security.NoSuchAlgorithmException ignored){}
        return -1;
    }
    static boolean managed(Playlist.Channel ch){
        return GROUP.equals(ch.group)&&preset(ch.name)!=null;
    }
    static final Pattern GROUP_TAG=Pattern.compile("\\s+group-title=\"港澳台\"(?:\\s|,)");
    static String filter(String input){
        StringBuilder out=new StringBuilder();
        String info=null;
        for(String raw:input.split("\n")){
            String line=raw.trim();
            if(line.startsWith("#EXTINF:")){
                String name=line.substring(line.lastIndexOf(',')+1).trim();
                info=NAMES.contains(name)&&GROUP_TAG.matcher(line).find()
                    ?line.replace("group-title=\"港澳台\"","group-title=\"台港澳\""):null;
            }else if(!line.isEmpty()&&!line.startsWith("#")){
                if(info!=null&&(line.startsWith("http://")||line.startsWith("https://")))
                    out.append(info).append('\n').append(line).append('\n');
                info=null;
            }
        }
        return out.toString();
    }
    static List<Playlist.Channel> additions(List<Playlist.Channel> existing,List<Playlist.Channel> incoming){
        Set<String> known=new HashSet<>();
        for(Playlist.Channel ch:existing)known.add(Playlist.key(ch.name));
        List<Playlist.Channel> added=new ArrayList<>();
        for(Playlist.Channel ch:incoming)if(known.add(Playlist.key(ch.name)))added.add(ch);
        return added;
    }
    static List<Playlist.Channel> append(List<Playlist.Channel> base,String text){
        List<Playlist.Channel> selected=Playlist.parse(text);
        for(Iterator<Playlist.Channel> it=selected.iterator();it.hasNext();)
            if(!NAMES.contains(it.next().name))it.remove();
        Collections.sort(selected,(a,b)->Integer.compare(NAMES.indexOf(a.name),NAMES.indexOf(b.name)));
        List<Playlist.Channel> result=new ArrayList<>(),tail=new ArrayList<>();
        Set<String> names=new HashSet<>();
        for(Playlist.Channel ch:selected) names.add(Playlist.key(ch.name));
        for(Playlist.Channel ch:base){
            if(names.contains(Playlist.key(ch.name)))continue;
            if(GROUP.equals(ch.group)||"港澳台".equals(ch.group)){
                Playlist.Channel mapped=new Playlist.Channel(ch.name,GROUP);
                mapped.logo=ch.logo;mapped.tvgId=ch.tvgId;mapped.urls.addAll(ch.urls);
                tail.add(mapped);
            }else result.add(ch);
        }
        for(Playlist.Channel ch:Playlist.merge(selected,base))
            if(names.contains(Playlist.key(ch.name)))result.add(ch);
        result.addAll(tail);
        return result;
    }
}
