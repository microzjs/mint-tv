package cn.mint.tv;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
import java.io.*;
public class ArchiveTest {
    String line="http://ott.gd.chinamobile.com/PLTV/88888888/224/123/index.m3u8";
    @Test public void scope(){
        assertTrue(Archive.eligible(line));
        assertTrue(Archive.eligible("http://203.0.113.10/PLTV/88888888/224/123/index.m3u8"));
        assertFalse(Archive.eligible("http://example.org/PLTV/88888888/224/123/index.m3u8"));
        assertFalse(Archive.eligible(line+"?secret=x"));
        assertFalse(Archive.eligible(line.replace(".com/",".com.example.org/")));
    }
    @Test public void timeZone(){
        assertTrue(Archive.url(line,0,60000).endsWith("playseek=19700101080000-19700101080100"));
    }
    @Test public void rejectsLiveFallback()throws Exception{
        String s="#EXTM3U\r\n#EXT-X-PROGRAM-DATE-TIME:1970-01-01T00:00:07Z\r\n#EXTINF:10,\r\na.ts\r\n#EXT-X-ENDLIST";
        assertEquals(7000,Archive.timestamp(s,0));
        assertEquals(-1,Archive.timestamp(s,24000));
        assertEquals(-1,Archive.timestamp(s.replace("#EXT-X-ENDLIST",""),0));
    }
    @Test public void historicalSchedule()throws Exception{
        String xml="<tv><programme channel='1' start='19700101080000 +0800' stop='19700101081000 +0800'><title>News</title></programme></tv>";
        List<Object[]> rows=new ArrayList<>();
        for(long t:new long[]{1000000,Archive.WEEK+1000000})
            EpgParser.parse(new ByteArrayInputStream(xml.getBytes("UTF-8")),Collections.singletonMap("1","news"),Collections.singleton("news"),t,rows);
        assertEquals(1,rows.size());
    }
}