package com.ximanta.reelvault;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.util.Arrays;
import java.util.Objects;
import java.util.concurrent.CancellationException;

public final class CoreTests {
    private static int checks;

    public static void main(String[] args) throws Exception {
        String root = "https://www.instagram.com";
        eq(root + "/reel/Ab_123-xy/", ReelLink.canonicalize(
            "Watch this! (https://www.instagram.com/reel/Ab_123-xy/?igsh=test#title)"));
        eq(root + "/reel/abc/", ReelLink.canonicalize("instagram.com/reels/abc"));
        eq(root + "/p/ABC/", ReelLink.canonicalize("http://m.instagram.com/p/ABC?utm_source=test"));
        eq(root + "/share/reel/aB9/", ReelLink.canonicalize("https://instagram.com/share/reel/aB9"));
        eq(root + "/tv/xy/", ReelLink.canonicalize("https://example.org other https://instagram.com/tv/xy/"));
        eq(root + "/p/x/", ReelLink.canonicalize("https://WWW.INSTAGRAM.COM/p/x/"));
        for (String input : Arrays.asList(
            "", "https://instagram.com/", "https://example.org/reel/abc/",
            "https://www.instagram.com.example.org/reel/abc/",
            "https://example.org/path/instagram.com/reel/abc/",
            "https://example.org/?next=instagram.com/reel/abc/",
            "https://www.instagram.com:443/reel/abc/",
            "https://test@www.instagram.com/reel/abc/",
            "https://instagram.com/reel/abc/comments/",
            "https://instagram.com/reel/%41/",
            "https://instagram.com/reel/../",
            "ftp://instagram.com/reel/abc/",
            "https://instagram.com/reel/abc/\\other",
            "https://instagram.com/reel/abc/" + new String(new char[4096])
        )) eq(null, ReelLink.canonicalize(input));
        eq(null, ReelLink.canonicalize(null));

        byte[] mp4 = {0,0,0,16,'f','t','y','p','i','s','o','m',0,0,0,0,
            0,0,0,9,'m','d','a','t',1};
        ByteArrayInputStream source = new ByteArrayInputStream(mp4);
        byte[] prefix = Mp4Copy.readHeader(source, () -> true);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Mp4Copy.write(source, output, prefix, mp4.length, () -> true);
        eq(true, Arrays.equals(mp4, output.toByteArray()));
        raises(Mp4Copy.UnsupportedFile.class, () -> Mp4Copy.readHeader(
            new ByteArrayInputStream(new byte[16]), () -> true));
        raises(Mp4Copy.UnsupportedFile.class, () -> Mp4Copy.readHeader(
            new ByteArrayInputStream(new byte[4]), () -> true));
        raises(EOFException.class, () -> Mp4Copy.write(new ByteArrayInputStream(new byte[0]),
            new ByteArrayOutputStream(), prefix, 100, () -> true));
        raises(Mp4Copy.TooLarge.class, () -> Mp4Copy.write(new ByteArrayInputStream(new byte[9]),
            new ByteArrayOutputStream(), prefix, 24, () -> true));
        raises(CancellationException.class, () -> Mp4Copy.write(new ByteArrayInputStream(new byte[9]),
            new ByteArrayOutputStream(), prefix, 25, () -> false));
        System.out.println("Passed " + checks + " core regression checks.");
    }

    private static void eq(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError("Expected " + expected + " but got " + actual);
        }
        checks++;
    }

    private interface Action {
        void run() throws Exception;
    }

    private static void raises(Class<? extends Exception> expected, Action action) throws Exception {
        try {
            action.run();
        } catch (Exception result) {
            if (!expected.isInstance(result)) throw result;
            checks++;
            return;
        }
        throw new AssertionError("Expected " + expected.getName());
    }
}
