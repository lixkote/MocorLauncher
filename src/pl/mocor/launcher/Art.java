package pl.mocor.launcher;

import android.content.ContentUris;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import java.io.InputStream;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class Art {
    interface Ready {
        void ready();
    }

    private static final int KEEP = 24;
    private static final Map<String, Cover> cache = new LinkedHashMap<String, Cover>(32, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Cover> e) {
            return size() > KEEP;
        }
    };
    private static final Set<String> loading = new HashSet<String>();
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    private static final Handler ui = new Handler(Looper.getMainLooper());

    // null = not there yet, ready gets called on the ui thread
    static Cover get(final Context c, final Song s, final boolean album, final Ready ready) {
        final String key = album ? "a" + s.albumId + s.album : "s" + s.id + s.path;
        Cover hit = cache.get(key);
        if (hit != null || !loading.add(key)) return hit;
        final Context app = c.getApplicationContext();
        worker.execute(new Runnable() {
            public void run() {
                Cover v = null;
                try {
                    v = Pix.bake(load(app, s, album));
                } catch (Throwable t) {
                    // oom or some broken jpeg
                }
                if (v == null) v = Pix.bake(MiniArt.make(s.album + s.artist));
                final Cover out = v;
                ui.post(new Runnable() {
                    public void run() {
                        loading.remove(key);
                        cache.put(key, out);
                        ready.ready();
                    }
                });
            }
        });
        return null;
    }

    private static Bitmap load(Context c, Song s, boolean album) {
        // loose files all land in one fake "album" named after the folder, so ask the file first
        Bitmap b = album ? shared(c, s) : embedded(s);
        if (b == null) b = album ? embedded(s) : shared(c, s);
        return b == null ? MiniArt.make(album ? s.album : s.album + s.artist) : b;
    }

    private static Bitmap embedded(Song s) {
        if (s.path == null) return null;
        MediaMetadataRetriever m = new MediaMetadataRetriever();
        try {
            m.setDataSource(s.path);
            byte[] d = m.getEmbeddedPicture();
            if (d == null) return null;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(d, 0, d.length, o);
            shrink(o);
            return square(BitmapFactory.decodeByteArray(d, 0, d.length, o));
        } catch (Exception e) {
            return null;
        } finally {
            m.release();
        }
    }

    private static Bitmap shared(Context c, Song s) {
        if (s.albumId < 0) return null;
        Uri u = ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), s.albumId);
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            InputStream i = c.getContentResolver().openInputStream(u);
            BitmapFactory.decodeStream(i, null, o);
            i.close();
            shrink(o);
            i = c.getContentResolver().openInputStream(u);
            Bitmap b = BitmapFactory.decodeStream(i, null, o);
            i.close();
            return square(b);
        } catch (Exception e) {
            return null;
        }
    }

    // people put 3000px covers in mp3s
    private static void shrink(BitmapFactory.Options o) {
        int m = Math.min(o.outWidth, o.outHeight), k = 1;
        while (m / (k * 2) >= Cover.SIZE) k *= 2;
        o.inSampleSize = k;
        o.inJustDecodeBounds = false;
    }

    private static Bitmap square(Bitmap b) {
        if (b == null) return null;
        int n = Math.min(b.getWidth(), b.getHeight()), x = (b.getWidth() - n) / 2, y = (b.getHeight() - n) / 2;
        Bitmap out = Bitmap.createBitmap(Cover.SIZE, Cover.SIZE, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        c.drawColor(0xFF202225);
        c.drawBitmap(b, new Rect(x, y, x + n, y + n), new Rect(0, 0, Cover.SIZE, Cover.SIZE), new Paint(Paint.FILTER_BITMAP_FLAG));
        return out;
    }
}
