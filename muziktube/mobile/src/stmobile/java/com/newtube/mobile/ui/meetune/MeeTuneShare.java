package com.newtube.mobile.ui.meetune;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** MÜZİKTUBE: a playlist's link read, and a playlist written as M3U. Plain Java: no Android in here. */
final class MeeTuneShare {
    private static final Pattern LINK = Pattern.compile(
            "(?i)(?:https?://)?(?:(?:www|m|music)\\.)?(?:youtube\\.com|youtu\\.be)/(\\S+)");
    private static final Pattern LIST = Pattern.compile("[?&]list=([A-Za-z0-9_-]+)");

    private MeeTuneShare() {
    }

    /** The playlist a pasted YouTube or YouTube Music link names ("PL..."), or null when it names none. */
    static String listId(String text) {
        if (text == null) return null;
        Matcher link = LINK.matcher(text.trim());
        if (!link.lookingAt()) return null;
        Matcher list = LIST.matcher(link.group(1));
        return list.find() ? list.group(1) : null;
    }

    /** {@code songs}, each {videoId, title, artist}, as an M3U of YouTube Music links. */
    static String m3u(String name, List<String[]> songs) {
        StringBuilder out = new StringBuilder("#EXTM3U\n#PLAYLIST:").append(line(name)).append('\n');
        for (String[] song : songs) {
            String artist = line(song[2]);
            out.append("#EXTINF:-1,").append(artist.isEmpty() ? "" : artist + " - ").append(line(song[1])).append('\n')
                    .append("https://music.youtube.com/watch?v=").append(song[0]).append('\n');
        }
        return out.toString();
    }

    /** A playlist's name as a file's. */
    static String fileName(String name) {
        String clean = line(name).replaceAll("[\\\\/:*?\"<>|]", "_");
        return (clean.isEmpty() ? "playlist" : clean) + ".m3u8";
    }

    private static String line(String text) {
        return text == null ? "" : text.replaceAll("[\\r\\n]+", " ").trim();
    }
}
