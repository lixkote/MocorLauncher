package pl.mocor.launcher;

import android.content.ContentUris;
import android.content.Context;
import android.database.ContentObserver;
import android.database.Cursor;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore.Audio.Media;

import java.io.File;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class Library {
    static List<Song> songs = new ArrayList<Song>();
    static List<Group> albums = new ArrayList<Group>();
    static List<Group> artists = new ArrayList<Group>();
    static boolean loaded;

    private static final Handler ui = new Handler(Looper.getMainLooper());
    private static final List<Runnable> waiting = new ArrayList<Runnable>();
    private static boolean busy, again, watching;
    static Runnable changed;

    static void whenReady(Context c, Runnable r) {
        if (loaded) {
            r.run();
            return;
        }
        waiting.add(r);
        load(c);
    }

    static void load(Context c) {
        final Context app = c.getApplicationContext();
        if (!watching) {
            watching = true;
            app.getContentResolver().registerContentObserver(Media.EXTERNAL_CONTENT_URI, true, new ContentObserver(ui) {
                private final Runnable reload = new Runnable() {
                    public void run() {
                        load(app);
                    }
                };

                @Override
                public void onChange(boolean self) {
                    // the scanner fires this for every single file
                    ui.removeCallbacks(reload);
                    ui.postDelayed(reload, 1500);
                }
            });
        }
        if (busy) {
            again = true;
            return;
        }
        busy = true;
        new Thread("library") {
            public void run() {
                final List<Song> s = query(app);
                final List<Group> al = albums(app, s), ar = artists(app, s);
                ui.post(new Runnable() {
                    public void run() {
                        songs = s;
                        albums = al;
                        artists = ar;
                        loaded = true;
                        busy = false;
                        List<Runnable> w = new ArrayList<Runnable>(waiting);
                        waiting.clear();
                        for (Runnable r : w) r.run();
                        if (changed != null) changed.run();
                        if (again) {
                            again = false;
                            load(app);
                        }
                    }
                });
            }
        }.start();
    }

    private static final String[] COLS = {Media._ID, Media.TITLE, Media.ARTIST, Media.ALBUM, Media.ALBUM_ID,
            Media.TRACK, Media.DURATION, Media.DATA};

    private static List<Song> query(Context c) {
        final List<Song> out = rows(c, Media.IS_MUSIC + "!=0", null);
        final Collator col = Collator.getInstance();
        Collections.sort(out, new Comparator<Song>() {
            public int compare(Song a, Song b) {
                return col.compare(a.title, b.title);
            }
        });
        return out;
    }

    static List<Song> rows(Context c, String where, String[] args) {
        List<Song> out = new ArrayList<Song>();
        String none = c.getString(R.string.unknown_artist);
        Cursor q = null;
        try {
            q = c.getContentResolver().query(Media.EXTERNAL_CONTENT_URI, COLS, where, args, null);
            while (q != null && q.moveToNext()) {
                Song s = new Song();
                s.id = q.getLong(0);
                s.title = q.getString(1);
                s.artist = q.getString(2);
                s.album = q.getString(3);
                s.albumId = q.getLong(4);
                // disc 2 track 5 comes as 2005
                s.track = q.getInt(5);
                s.dur = q.getInt(6);
                s.path = q.getString(7);
                s.uri = ContentUris.withAppendedId(Media.EXTERNAL_CONTENT_URI, s.id).toString();
                if (s.title == null) s.title = s.path == null ? "?" : new File(s.path).getName();
                if (s.artist == null || s.artist.equals("<unknown>")) s.artist = none;
                if (s.album == null) s.album = "?";
                out.add(s);
            }
        } catch (Exception e) {
            // no storage mounted
        } finally {
            if (q != null) q.close();
        }
        return out;
    }

    private static final Comparator<Song> BY_TRACK = new Comparator<Song>() {
        public int compare(Song a, Song b) {
            int d = a.album.compareTo(b.album);
            if (d == 0) d = a.track - b.track;
            return d == 0 ? a.title.compareTo(b.title) : d;
        }
    };

    static List<Group> albums(Context c, List<Song> in) {
        Map<Object, Group> m = new LinkedHashMap<Object, Group>();
        for (Song s : in) {
            Group g = m.get(s.albumId);
            if (g == null) {
                m.put(s.albumId, g = new Group());
                g.title = s.album;
                g.sub = s.artist;
            } else if (!g.sub.equals(s.artist)) {
                g.sub = c.getString(R.string.various);
            }
            g.songs.add(s);
        }
        return sorted(m);
    }

    private static List<Group> artists(Context c, List<Song> in) {
        Map<Object, Group> m = new LinkedHashMap<Object, Group>();
        for (Song s : in) {
            Group g = m.get(s.artist);
            if (g == null) {
                m.put(s.artist, g = new Group());
                g.title = s.artist;
            }
            g.songs.add(s);
        }
        for (Group g : m.values()) g.sub = c.getString(R.string.n_songs, g.songs.size());
        return sorted(m);
    }

    private static List<Group> sorted(Map<Object, Group> m) {
        List<Group> l = new ArrayList<Group>(m.values());
        for (Group g : l) Collections.sort(g.songs, BY_TRACK);
        final Collator col = Collator.getInstance();
        Collections.sort(l, new Comparator<Group>() {
            public int compare(Group a, Group b) {
                return col.compare(a.title, b.title);
            }
        });
        return l;
    }

    // apps cant ask for a full rescan since 4.4, but feeding it files by hand is fine
    static void rescan(final Context c) {
        final Context app = c.getApplicationContext();
        new Thread("rescan") {
            public void run() {
                List<String> l = new ArrayList<String>();
                walk(Environment.getExternalStorageDirectory(), l, 0);
                String more = System.getenv("SECONDARY_STORAGE");
                if (more != null) for (String s : more.split(":")) walk(new File(s), l, 0);
                if (!l.isEmpty()) MediaScannerConnection.scanFile(app, l.toArray(new String[l.size()]), null, null);
                ui.postDelayed(new Runnable() {
                    public void run() {
                        load(app);
                    }
                }, 3000);
            }
        }.start();
    }

    private static void walk(File d, List<String> out, int depth) {
        File[] f = d.listFiles();
        if (f == null || depth > 8 || new File(d, ".nomedia").exists()) return;
        for (File x : f) {
            String n = x.getName().toLowerCase();
            if (n.startsWith(".")) continue;
            if (x.isDirectory()) {
                if (!(depth == 0 && n.equals("android"))) walk(x, out, depth + 1);
            } else if (n.matches(".*\\.(mp3|m4a|aac|ogg|flac|wav|wma|amr|opus|mid)")) {
                out.add(x.getPath());
            }
        }
    }

    static Song fromUri(Context c, Uri u) {
        if ("file".equals(u.getScheme())) {
            List<Song> l = rows(c, Media.DATA + "=?", new String[]{u.getPath()});
            if (!l.isEmpty()) return l.get(0);
        }
        Song s = new Song();
        s.uri = u.toString();
        s.path = "file".equals(u.getScheme()) ? u.getPath() : null;
        s.title = u.getLastPathSegment() == null ? "?" : u.getLastPathSegment();
        s.title = s.title.substring(s.title.lastIndexOf('/') + 1).replaceAll("\\.[A-Za-z0-9]{2,4}$", "");
        s.artist = c.getString(R.string.unknown_artist);
        s.album = "";
        return s;
    }
}
