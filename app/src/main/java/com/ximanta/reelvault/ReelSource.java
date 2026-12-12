package com.ximanta.reelvault;

import com.google.gson.*;
import com.google.gson.stream.JsonReader;
import java.io.*;
import java.util.concurrent.TimeUnit;
import okhttp3.*;

final class ReelSource {
    private static final OkHttpClient HTTP = new OkHttpClient.Builder()
        .followRedirects(false).followSslRedirects(false)
        .connectTimeout(12, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.MINUTES).build();
    private final OkHttpClient client;

    ReelSource() { this(HTTP); }
    ReelSource(OkHttpClient client) { this.client = client; }

    private volatile Call current;
    private volatile boolean cancelled;

    void cancel() {
        cancelled = true;
        Call call = current;
        if (call != null) call.cancel();
    }

    static final class Failure extends IOException {
        Failure(String message) { super(message); }
    }

    static boolean cdn(HttpUrl url) {
        return url != null && url.isHttps() && url.port() == 443 &&
            url.username().isEmpty() && url.password().isEmpty() &&
            (url.host().endsWith(".cdninstagram.com") || url.host().endsWith(".fbcdn.net"));
    }

    static String input(String text) {
        if (text == null || text.length() > ReelLink.MAX_INPUT) return null;
        HttpUrl url = HttpUrl.parse(text.trim());
        if (cdn(url) && url.encodedPath().endsWith(".mp4")) return url.toString();
        return ReelLink.canonicalize(text);
    }

    private Response execute(HttpUrl url) throws IOException {
        current = client.newCall(new Request.Builder().url(url).build());
        if (cancelled) throw new InterruptedIOException();
        return current.execute();
    }

    private Response get(HttpUrl url) throws IOException {
        Response r = execute(url);
        if (r.code() == 200) return r;
        int code = r.code();
        r.close();
        if (code == 429) throw new Failure("Rate limited. Try again later.");
        if (code == 404 || code == 410) throw new Failure("Video unavailable or removed.");
        if (code == 401 || code == 403) throw new Failure("Restricted or expired link. Try Instagram.");
        throw new Failure("Source returned HTTP " + code + ". Try again or open Instagram.");
    }

    static HttpUrl parse(String html, String id) throws IOException {
        String marker = "\"contextJSON\":";
        int pos = html.indexOf(marker);
        if (pos < 0) throw new Failure("No public video metadata. Try Open in Instagram.");
        try {
            JsonReader reader = new JsonReader(new StringReader(html.substring(pos + marker.length())));
            JsonObject root = JsonParser.parseString(reader.nextString()).getAsJsonObject();
            JsonObject context = root.getAsJsonObject("context");
            if (!id.equals(context.get("shortcode").getAsString()) ||
                !"false".equals(context.get("copyright_blocked").toString()))
                throw new Failure("This video is restricted or unavailable.");
            JsonObject media = root.getAsJsonObject("gql_data").getAsJsonObject("shortcode_media");
            if (!id.equals(media.get("shortcode").getAsString()) ||
                !"GraphVideo".equals(media.get("__typename").getAsString()) || !media.has("video_url"))
                throw new Failure("Only single public videos with a media URL are supported.");
            HttpUrl url = HttpUrl.parse(media.get("video_url").getAsString());
            if (cdn(url)) return url;
        } catch (RuntimeException | IOException ignored) {
            if (ignored instanceof Failure) throw (Failure) ignored;
            // A changed or incomplete embed must never turn into an arbitrary request.
        }
        throw new Failure("Unsupported video metadata. Try Open in Instagram.");
    }

    private HttpUrl resolve(String link) throws IOException {
        HttpUrl page = HttpUrl.get(link);
        if (cdn(page) && page.encodedPath().endsWith(".mp4")) return page;
        if (!link.equals(ReelLink.canonicalize(link))) throw new Failure("Invalid link.");
        if (page.encodedPath().startsWith("/share/")) {
            try (Response r = execute(page)) {
                HttpUrl target = r.header("Location") == null ? null : page.resolve(r.header("Location"));
                String canonical = target == null ? null : ReelLink.canonicalize(target.toString());
                if (!r.isRedirect() || canonical == null || canonical.contains("/share/"))
                    throw new Failure("Copy the original reel link from Instagram.");
                page = HttpUrl.get(canonical);
            }
        }
        try (Response r = get(page.resolve("embed/"))) {
            byte[] bytes = r.peekBody(2_000_001L).bytes();
            if (bytes.length > 2_000_000) throw new Failure("Page too large.");
            return parse(new String(bytes, "UTF-8"), page.pathSegments().get(1));
        }
    }

    interface Progress { void update(long bytes, long total); }

    void fetch(String link, File file, Progress progress) throws IOException {
        try (Response response = get(resolve(link))) {
            ResponseBody body = response.body();
            long size = body.contentLength();
            if (size > Mp4Copy.LIMIT_BYTES) throw new Mp4Copy.TooLarge();
            if (body.contentType() != null && body.contentType().type().equals("text"))
                throw new Mp4Copy.UnsupportedFile();
            try (InputStream in = body.byteStream(); OutputStream out = new FileOutputStream(file)) {
                byte[] header = Mp4Copy.readHeader(in, () -> !cancelled);
                Mp4Copy.write(in, new FilterOutputStream(out) {
                    long count, last;
                    @Override public void write(byte[] b, int off, int len) throws IOException {
                        out.write(b, off, len);
                        count += len;
                        if (count - last >= 262144 || count == size) {
                            progress.update(count, size);
                            last = count;
                        }
                    }
                }, header, Mp4Copy.LIMIT_BYTES, () -> !cancelled);
                if (size >= 0 && file.length() != size) throw new EOFException();
            }
        }
    }
}
