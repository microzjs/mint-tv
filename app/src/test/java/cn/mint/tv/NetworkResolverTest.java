package cn.mint.tv;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class NetworkResolverTest {
    private NetworkProfile parse(String value) throws Exception {
        return NetworkResolver.parse(new JSONObject(value));
    }

    @Test public void ipipChineseResponse() throws Exception {
        NetworkProfile p=parse("{\"ret\":\"ok\",\"data\":{\"ip\":\"203.0.113.10\",\"location\":[\"中国\",\"广东\",\"广州\",\"\",\"移动\"]}}");
        assertEquals("guangdong/mobile",p.key());
    }
    @Test public void sameRegionAndCarrierIgnoresAddressChange() throws Exception {
        String fixture="{\"ret\":\"ok\",\"data\":{\"ip\":\"%s\",\"location\":[\"中国\",\"广东\",\"广州\",\"\",\"移动\"]}}";
        assertTrue(parse(String.format(fixture,"203.0.113.10")).sameNetwork(parse(String.format(fixture,"203.0.113.20"))));
    }
    @Test public void ipwhoEnglishResponse() throws Exception {
        assertEquals("zhejiang/telecom",parse("{\"success\":true,\"country_code\":\"CN\",\"region\":\"Zhejiang\",\"connection\":{\"isp\":\"China Telecom\"}}").key());
    }
    @Test public void ispTakesPriorityOverOrganization() throws Exception {
        assertEquals("guangdong/unicom",parse("{\"success\":true,\"country_code\":\"CN\",\"region\":\"Guangdong\",\"connection\":{\"isp\":\"China Unicom\",\"org\":\"China Mobile\"}}").key());
    }
    @Test public void organizationFallback() throws Exception {
        assertEquals("guangdong/mobile",parse("{\"success\":true,\"country_code\":\"CN\",\"region\":\"Guangdong\",\"connection\":{\"isp\":\"Unknown\",\"org\":\"China Mobile\"}}").key());
    }
    @Test public void failureAndMalformedDataDoNotSelectDefault() throws Exception {
        assertNull(parse("{\"success\":false,\"message\":\"rate limited\"}"));
        assertNull(parse("{\"ret\":\"ok\",\"data\":{\"location\":[\"中国\",\"广东\"]}}"));
        assertNull(parse("{\"success\":true}"));
    }
    @Test public void foreignOrUnsupportedNetworkPreservesPreviousSelection() throws Exception {
        assertNull(parse("{\"success\":true,\"country_code\":\"SG\",\"region\":\"Singapore\",\"connection\":{\"isp\":\"China Mobile\"}}"));
        assertNull(parse("{\"ret\":\"ok\",\"data\":{\"location\":[\"中国\",\"广东\",\"广州\",\"\",\"Unknown ISP\"]}}"));
    }
    @Test public void dataCannotInjectARepositoryPath() throws Exception {
        assertNull(parse("{\"success\":true,\"country_code\":\"CN\",\"region\":\"../guangdong\",\"connection\":{\"isp\":\"China Mobile\"}}"));
    }
}
