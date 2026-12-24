package com.newtube.mobile.ui.meetune;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.Arrays;

public class MeeTuneShareTest {
    @Test
    public void readsPlaylistLinks() {
        assertEquals("PLab_c-1", MeeTuneShare.listId(" https://music.youtube.com/playlist?list=PLab_c-1&si=x "));
        assertEquals("PL2", MeeTuneShare.listId("https://www.youtube.com/watch?v=abc&list=PL2&index=3"));
        assertEquals("PL3", MeeTuneShare.listId("youtu.be/abc?si=q&list=PL3"));
        assertNull(MeeTuneShare.listId("https://youtu.be/abc"));
        assertNull(MeeTuneShare.listId("https://example.com/?list=PL4"));
        assertNull(MeeTuneShare.listId("my list=PL5"));
        assertNull(MeeTuneShare.listId(null));
    }

    @Test
    public void writesM3u() {
        assertEquals("#EXTM3U\n#PLAYLIST:Yol\n#EXTINF:-1,Ada - Bir iki\nhttps://music.youtube.com/watch?v=v1\n"
                + "#EXTINF:-1,Son\nhttps://music.youtube.com/watch?v=v2\n",
                MeeTuneShare.m3u("Yol", Arrays.asList(new String[] {"v1", "Bir\niki", "Ada"}, new String[] {"v2", "Son", null})));
        assertEquals("a_b.m3u8", MeeTuneShare.fileName("a/b"));
    }
}
