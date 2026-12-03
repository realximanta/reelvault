package com.ximanta.reelvault;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ReelLink {
    static final int MAX_INPUT = 4096;
    private static final Pattern TOKEN = Pattern.compile(
        "(?i)(?<![\\p{Alnum}_@./:%-])(?:https?://|(?:www\\.|m\\.)?instagram\\.com/)[^\\s<>\\u0000-\\u001f\\u007f]+"
    );
    private static final Pattern PATH = Pattern.compile(
        "/(?:reel|reels|p|tv)/[A-Za-z0-9_-]{1,64}/?|/share/(?:reel/|p/)?[A-Za-z0-9_-]{1,128}/?"
    );

    private ReelLink() {}

    static String canonicalize(String text) {
        if (text == null || text.length() > MAX_INPUT) return null;
        Matcher tokens = TOKEN.matcher(text);
        while (tokens.find()) {
            String token = tokens.group().replaceFirst("[)\\]}.!,;:\"'»”’]+$", "");
            String clean = parse(token);
            if (clean != null) return clean;
        }
        return null;
    }

    private static String parse(String token) {
        if (token.indexOf('\\') >= 0) return null;
        try {
            URI uri = new URI(token.contains("://") ? token : "https://" + token);
            String scheme = uri.getScheme();
            if (!"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme)) return null;
            // Exact raw authorities exclude userinfo, explicit ports, encoded hosts and suffix tricks.
            String authority = uri.getRawAuthority();
            if (!"instagram.com".equalsIgnoreCase(authority)
                    && !"www.instagram.com".equalsIgnoreCase(authority)
                    && !"m.instagram.com".equalsIgnoreCase(authority)) return null;
            String path = uri.getRawPath();
            if (path == null || !PATH.matcher(path).matches()) return null;
            if (path.startsWith("/reels/")) path = "/reel/" + path.substring("/reels/".length());
            return "https://www.instagram.com" + path + (path.endsWith("/") ? "" : "/");
        } catch (URISyntaxException ignored) {
            return null;
        }
    }
}
