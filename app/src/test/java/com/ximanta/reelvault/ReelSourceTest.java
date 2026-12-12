package com.ximanta.reelvault;

import com.google.gson.Gson;
import java.io.*;
import java.nio.file.Files;
import okhttp3.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReelSourceTest {
    private static final String URL = "https://video.cdninstagram.com/path.mp4?sig=test";
    private static final String POST = "https://www.instagram.com/reel/abc/";

    private String embed(String url, boolean blocked) {
        String data = "{\"context\":{\"shortcode\":\"abc\",\"copyright_blocked\":" + blocked +
            "},\"gql_data\":{\"shortcode_media\":{\"shortcode\":\"abc\",\"__typename\":\"GraphVideo\",\"video_url\":\"" +
            url + "\"}}}";
        return "{\"contextJSON\":" + new Gson().toJson(data) + "}";
    }

    @Test public void links() {
        assertEquals(URL, ReelSource.input(URL));
        assertNull(ReelSource.input("https://video.cdninstagram.com.example.org/path.mp4"));
        assertNull(ReelSource.input("http://video.cdninstagram.com/path.mp4"));
        assertNull(ReelSource.input("https://user@video.cdninstagram.com/path.mp4"));
        assertNull(ReelSource.input("https://video.cdninstagram.com:8443/path.mp4"));
    }

    @Test public void rejectRestrictedOrWrongMedia() {
        assertThrows(IOException.class, () -> ReelSource.parse(embed(URL,true),"abc"));
        assertThrows(IOException.class, () -> ReelSource.parse(embed(URL,false),"other"));
        assertThrows(IOException.class, () -> ReelSource.parse(embed("https://example.org/x",false),"abc"));
        assertThrows(IOException.class, () -> ReelSource.parse("<html>Login</html>","abc"));
    }

    @Test public void resolveThenTransfer() throws Exception {
        byte[] data = {0,0,0,16,'f','t','y','p','i','s','o','m',0,0,0,0,0,0,0,9,'m','d','a','t',1};
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            Request request = chain.request();
            boolean page = request.url().toString().equals(POST + "embed/");
            if (!page) assertEquals(URL, request.url().toString());
            return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body(ResponseBody.create(page ?
                    embed(URL,false).getBytes("UTF-8") : data, (MediaType)null)).build();
        }).build();
        File file = File.createTempFile("reel", ".mp4");
        try {
            new ReelSource(client).fetch(POST,file,(n,total) -> assertEquals(total,n));
            assertArrayEquals(data, Files.readAllBytes(file.toPath()));
            ReelSource source = new ReelSource(client);
            source.cancel();
            assertThrows(InterruptedIOException.class, () -> source.fetch(POST,file,(n,total) -> {}));
        } finally { file.delete(); }
    }
}
