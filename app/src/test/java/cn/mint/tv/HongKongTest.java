package cn.mint.tv;
import java.util.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class HongKongTest {
 @Test public void upgradeSkipsExistingChannels(){
  List<Playlist.Channel> old=Playlist.parse("TVB翡翠,http://example.org/old\n央视,http://example.org/main");
  List<Playlist.Channel> incoming=Playlist.parse("tvb翡翠,http://example.org/new\nTVB明珠,http://example.org/2");
  List<Playlist.Channel> added=HongKong.additions(old,incoming);
  assertEquals(1,added.size());assertEquals("TVB明珠",added.get(0).name);
  assertTrue(HongKong.additions(incoming,incoming).isEmpty());
 }
 @Test public void ranking()throws Exception{
  List<String> urls=Arrays.asList("a","b","c","d","e","f");
  JSONObject q=new JSONObject();
  int[] ms={310,480,820,0,480,1};
  int[] h={720,1080,2160,2160,1080,2160};
  for(int i=0;i<6;i++)q.put(urls.get(i),SourceRanking.sample(1,1920,h[i],ms[i]));
  assertArrayEquals(new int[]{1,4,0,2,3,5},SourceRanking.order(urls,new JSONArray(urls.subList(0,5)),q));
 }
 @Test public void removeViuFromSubscriptionAndLegacyCache(){
  String old="#EXTINF:-1 group-title=\"港澳台\",VIUTV\nhttps://example.org/old\n";
  assertTrue(HongKong.filter(old).isEmpty());
  assertTrue(HongKong.append(Collections.emptyList(),old.replace("港澳台","台港澳")).isEmpty());
  assertEquals(1,HongKong.append(Playlist.parse(old),"").size());
 }
 @Test public void filterAndOrder(){
  StringBuilder s=new StringBuilder();
  for(int i=6;i>=0;i--)for(int j=0;j<2;j++)
   s.append("#EXTINF:-1 tvg-logo=\"test\" group-title=\"港澳台\","+HongKong.NAMES.get(i)+"\nhttps://example.org/"+i+"\n");
  s.append("#EXTINF:-1 group-title=\"港澳台\",Now财经\nhttps://example.org/no\n#EXTINF:-1 group-title=\"其他\",TVB翡翠\nhttps://example.org/other");
  List<Playlist.Channel> out=HongKong.append(Playlist.parse("港澳台,#genre#\n原频道,http://example.org/old\n央视,#genre#\n央视1,http://example.org/main"),HongKong.filter(s.toString()));
  assertEquals(9,out.size());assertEquals("央视1",out.get(0).name);
  for(int i=0;i<7;i++){
   Playlist.Channel c=out.get(i+1);
   assertEquals(HongKong.NAMES.get(i),c.name);assertEquals("台港澳",c.group);
   assertEquals(1,c.urls.size());assertEquals("test",c.logo);
  }
  assertEquals("原频道",out.get(8).name);
 }
}
