package pl.mocor.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

import java.util.Random;

// no cover in the file = draw a small poster from its name, same name gives the same one
public class MiniArt {
    // paper, big shape, second shape, accent
    private static final int[][] COLORS = {
            {0xFFF3E9DC, 0xFFE4572E, 0xFF17324D, 0xFFF2B134},
            {0xFF1B2A41, 0xFFF4A259, 0xFF5B8E7D, 0xFFF4E285},
            {0xFFE8ECEB, 0xFF2A9D8F, 0xFF264653, 0xFFE76F51},
            {0xFF2B2140, 0xFFEF476F, 0xFF6C5CE7, 0xFFFFD166},
            {0xFFFFDDD2, 0xFF006D77, 0xFFE29578, 0xFF0B3C49},
            {0xFF0F4C5C, 0xFFFB8B24, 0xFF9A031E, 0xFFF6E7CB},
            {0xFFDDE7F0, 0xFF3D5A80, 0xFF98C1D9, 0xFFEE6C4D},
            {0xFF20302B, 0xFF8AB17D, 0xFF3F6B5C, 0xFFF3E9C6},
    };

    static Bitmap make(String seed) {
        Bitmap b = Bitmap.createBitmap(Cover.SIZE, Cover.SIZE, Bitmap.Config.ARGB_8888);
        draw(new Canvas(b), Cover.SIZE, seed);
        return b;
    }

    static void draw(Canvas c, float n, String seed) {
        Random r = new Random(seed.hashCode() * 2654435761L);
        r.nextInt();
        int[] k = COLORS[r.nextInt(COLORS.length)];
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Path a = new Path();
        rect(c, p, 0, 0, n, n, k[0]);
        switch (r.nextInt(6)) {
            case 0: // sun and hills
                circle(c, p, n * (0.3f + r.nextFloat() * 0.4f), n * 0.42f, n * 0.2f, k[3]);
                hill(c, p, a, n, 0.62f, 0.12f, r.nextFloat() * 6, k[1]);
                hill(c, p, a, n, 0.78f, 0.08f, r.nextFloat() * 6, k[2]);
                break;
            case 1: // record in the corner
                float x = r.nextBoolean() ? n * 0.12f : n * 0.88f;
                for (int i = 0; i < 5; i++) circle(c, p, x, n * 0.88f, n * (0.88f - i * 0.17f), i % 2 == 0 ? k[1] : k[0]);
                circle(c, p, x, n * 0.88f, n * 0.1f, k[3]);
                break;
            case 2: // two circles and what they share
                circle(c, p, n * 0.37f, n * 0.5f, n * 0.26f, k[1]);
                circle(c, p, n * 0.63f, n * 0.5f, n * 0.26f, k[2] & 0xFFFFFF | 0xD9000000);
                circle(c, p, n * 0.5f, n * 0.5f, n * 0.045f, k[3]);
                break;
            case 3: // equalizer
                for (int i = 0; i < 7; i++) {
                    float h = n * (0.14f + r.nextFloat() * 0.52f), w = n * 0.075f;
                    float l = n * 0.135f + i * n * 0.109f;
                    rect(c, p, l, n * 0.82f - h, l + w, n * 0.82f, i % 3 == 1 ? k[3] : i % 2 == 0 ? k[1] : k[2]);
                }
                break;
            case 4: // quarter circle tiles
                for (int i = 0; i < 9; i++) {
                    float s = n / 3, l = i % 3 * s, t = i / 3 * s;
                    int m = r.nextInt(5);
                    if (m == 4) {
                        circle(c, p, l + s / 2, t + s / 2, s * 0.3f, k[3]);
                        continue;
                    }
                    c.save();
                    c.clipRect(l, t, l + s, t + s);
                    circle(c, p, l + (m & 1) * s, t + (m >> 1) * s, s, k[1 + r.nextInt(2)]);
                    c.restore();
                }
                break;
            default: // moon over stripes
                circle(c, p, n * 0.5f, n * 0.46f, n * 0.29f, k[1]);
                for (int i = 0; i < 6; i++) {
                    float t = n * (0.5f + i * 0.085f);
                    rect(c, p, 0, t, n, t + n * (0.012f + i * 0.009f), k[0]);
                }
                circle(c, p, n * 0.77f, n * 0.2f, n * 0.05f, k[3]);
        }
    }

    private static void hill(Canvas c, Paint p, Path a, float n, float base, float amp, float ph, int color) {
        a.rewind();
        a.moveTo(0, n);
        for (int i = 0; i <= 32; i++)
            a.lineTo(n * i / 32f, n * (base + amp * (float) Math.sin(ph + i / 32f * 5)));
        a.lineTo(n, n);
        a.close();
        p.setColor(color);
        c.drawPath(a, p);
    }

    private static void circle(Canvas c, Paint p, float x, float y, float r, int color) {
        p.setColor(color);
        c.drawCircle(x, y, r, p);
    }

    private static void rect(Canvas c, Paint p, float l, float t, float r, float b, int color) {
        p.setColor(color);
        c.drawRect(new RectF(l, t, r, b), p);
    }
}
