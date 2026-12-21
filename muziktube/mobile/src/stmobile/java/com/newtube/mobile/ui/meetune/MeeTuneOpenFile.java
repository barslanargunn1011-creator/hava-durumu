package com.newtube.mobile.ui.meetune;

import android.app.Activity;
import android.content.ContentUris;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.widget.Toast;

import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * "Open with" for every music file (file managers, downloads, messages): the song plays in MeeTune's player.
 * A file the phone's media library knows plays as a Phone music song; any other file is copied into the app
 * (the other app's read permission ends when this screen closes) and plays from there.
 */
public class MeeTuneOpenFile extends Activity {
    @Override
    protected void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        Intent in = getIntent();
        Uri uri = in == null ? null : in.getData();
        if (uri == null && in != null) uri = in.getParcelableExtra(Intent.EXTRA_STREAM);
        if (uri == null) { finish(); return; }
        final Uri src = uri;
        final Activity self = this;
        new Thread(() -> {
            MusicApi.Item item = new MusicApi.Item();
            item.kind = MusicApi.SONG;
            Long id = mediaId(src);
            String name = displayName(src);
            if (id != null) {
                item.videoId = "local:" + id;
            } else {
                File f = copy(src, name);
                item.videoId = MeeTuneLocal.URI_PREFIX + (f != null ? Uri.fromFile(f).toString() : src.toString());
            }
            item.title = name != null ? name.replaceAll("\\.[A-Za-z0-9]{2,5}$", "") : "Şarkı";
            new Handler(Looper.getMainLooper()).post(() -> {
                try {
                    MeeTune.play(self, item);
                } catch (RuntimeException e) {
                    Toast.makeText(self, "Bu dosya açılamadı", Toast.LENGTH_SHORT).show();
                }
                finish();
            });
        }).start();
    }

    /** The media library's id of the file, when it has one. */
    @Nullable
    private Long mediaId(Uri uri) {
        try {
            if ("media".equals(uri.getAuthority())) {
                String last = uri.getLastPathSegment();
                if (last != null && last.matches("\\d+") && uri.getPath() != null && uri.getPath().contains("/audio/")) return Long.parseLong(last);
            }
            String path = "file".equals(uri.getScheme()) ? uri.getPath() : null;
            if (path != null) {
                try (Cursor c = getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        new String[]{MediaStore.Audio.Media._ID}, MediaStore.Audio.Media.DATA + "=?", new String[]{path}, null)) {
                    if (c != null && c.moveToFirst()) return c.getLong(0);
                }
            }
        } catch (RuntimeException ignored) {
        }
        return null;
    }

    @Nullable
    private String displayName(Uri uri) {
        if ("file".equals(uri.getScheme())) return new File(String.valueOf(uri.getPath())).getName();
        try (Cursor c = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (RuntimeException ignored) {
        }
        return uri.getLastPathSegment();
    }

    @Nullable
    private File copy(Uri uri, @Nullable String name) {
        File dir = new File(getCacheDir(), "opened");
        File[] old = dir.listFiles();
        if (old != null && old.length > 20) for (File o : old) o.delete(); // keep the folder small
        dir.mkdirs();
        String safe = (name == null ? "song" : name).replaceAll("[^\\p{L}\\p{N}._ -]", "_");
        File out = new File(dir, System.currentTimeMillis() + "_" + safe);
        try (InputStream is = getContentResolver().openInputStream(uri); OutputStream os = new FileOutputStream(out)) {
            if (is == null) return null;
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = is.read(buf)) > 0) os.write(buf, 0, n);
            return out;
        } catch (Exception e) {
            out.delete();
            return null;
        }
    }
}
