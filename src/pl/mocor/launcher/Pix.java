package pl.mocor.launcher;

import android.graphics.Bitmap;

// all the slow pixel work, once per cover on the worker thread and never while drawing
public class Pix {
    static final float TALL = 1.3f;
    private static final int BW = 60, BH = 75;

    static Cover bake(Bitmap art) {
        int n = art.getWidth();
        int[] px = new int[n * n];
        art.getPixels(px, 0, n, 0, 0, n, n);
        Cover c = new Cover();
        c.art = art;
        c.tall = tall(px, n);
        c.blur = blur(px, n);
        return c;
    }

    private static Bitmap tall(int[] px, int n) {
        int h = (int) (n * TALL), extra = h - n;
        int[] out = new int[n * h];
        System.arraycopy(px, 0, out, 0, n * n);
        for (int y = 1; y < extra; y++) {
            float f = 1 - (float) y / extra;
            int a = (int) (110 * f * f);
            for (int x = 0; x < n; x++)
                out[(n + y) * n + x] = a << 24 | px[(n - y) * n + x] & 0xFFFFFF;
        }
        return Bitmap.createBitmap(out, n, h, Bitmap.Config.ARGB_8888);
    }

    private static Bitmap blur(int[] px, int n) {
        int[][] ch = new int[3][BW * BH];
        int off = (n - n * BW / BH) / 2;
        for (int y = 0; y < BH; y++)
            for (int x = 0; x < BW; x++) {
                int p = px[y * n / BH * n + off + x * n / BH];
                int r = p >> 16 & 255, g = p >> 8 & 255, b = p & 255, l = (r * 3 + g * 6 + b) / 10;
                // blur eats colour, so push it a bit first
                ch[0][y * BW + x] = clamp(l + (r - l) * 3 / 2);
                ch[1][y * BW + x] = clamp(l + (g - l) * 3 / 2);
                ch[2][y * BW + x] = clamp(l + (b - l) * 3 / 2);
            }
        int[] tmp = new int[BW * BH];
        for (int[] c : ch)
            for (int i = 0; i < 3; i++) {
                pass(c, tmp, BW, BH, 1, BW, 7);
                pass(tmp, c, BH, BW, BW, 1, 7);
            }
        int[] out = new int[BW * BH];
        for (int i = 0; i < out.length; i++) out[i] = 0xFF000000 | ch[0][i] << 16 | ch[1][i] << 8 | ch[2][i];
        return Bitmap.createBitmap(out, BW, BH, Bitmap.Config.ARGB_8888);
    }

    // running box sum, edges repeat
    private static void pass(int[] in, int[] out, int len, int rows, int step, int next, int r) {
        for (int y = 0; y < rows; y++) {
            int o = y * next, sum = 0;
            for (int i = -r; i <= r; i++) sum += in[o + Math.max(0, Math.min(len - 1, i)) * step];
            for (int x = 0; x < len; x++) {
                out[o + x * step] = sum / (2 * r + 1);
                sum += in[o + Math.min(len - 1, x + r + 1) * step] - in[o + Math.max(0, x - r) * step];
            }
        }
    }

    private static int clamp(int v) {
        return v < 0 ? 0 : v > 255 ? 255 : v;
    }
}
