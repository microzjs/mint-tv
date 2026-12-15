package cn.mint.tv;
import org.junit.Test;
import static org.junit.Assert.*;

public class SeekRangeTest {
    @Test public void acceleration(){assertEquals(10,SeekRange.step(1999));assertEquals(60,SeekRange.step(2000));}
    @Test public void boundaries(){
        SeekRange s=new SeekRange(10000,60000);
        assertEquals(10000,s.clamp(0,90000));
        assertEquals(59999,s.clamp(60000,90000));
        assertEquals(41000,s.clamp(55000,41000));
    }
    @Test public void countdown(){
        assertEquals(11,SeekRange.remaining(20000,9999));
        assertEquals(10,SeekRange.remaining(20000,10000));
        assertEquals(1,SeekRange.remaining(20000,19999));
        assertEquals(0,SeekRange.remaining(20000,20000));
    }
    @Test public void duration(){assertEquals("01:02:03",SeekRange.elapsed(3723000));}
}