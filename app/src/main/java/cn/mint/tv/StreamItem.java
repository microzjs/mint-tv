package cn.mint.tv;

import android.net.Uri;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;

final class StreamItem {
    // These playlist endpoints return HLS even without the .m3u8 suffix.
    static MediaItem from(String address){
        Uri uri=Uri.parse(address);
        String host=uri.getHost();
        MediaItem.Builder builder=new MediaItem.Builder().setUri(uri);
        if("php.jdshipin.com".equalsIgnoreCase(host)||"r.jdshipin.com".equalsIgnoreCase(host)
                ||"cdn5.163189.xyz".equalsIgnoreCase(host)||"cdn3.indevs.in".equalsIgnoreCase(host))
            builder.setMimeType(MimeTypes.APPLICATION_M3U8);
        return builder.build();
    }
}
