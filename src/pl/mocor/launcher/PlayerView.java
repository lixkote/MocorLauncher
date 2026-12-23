package pl.mocor.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LightingColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

// ipod in one view: a stack of pages that slide around
public class PlayerView extends ScreenView {
    private static final long SLIDE = 220;
    private static final int G_SHUFFLE = 9, G_REPEAT = 10, G_ONE = 11, G_VOL = 16;

    final PlayerHost host;
    private final List<Page> stack = new ArrayList<Page>();
    private Page leaving;
    private int slideDir;
    private long slideStart, lastFrame;
    private float dt;
    private long nextFrame;
    boolean live = true;
    private final Matrix matrix = new Matrix();
    private final Path path = new Path();
    private final float[] from = new float[8], to = new float[8];

    private final Runnable tick = new Runnable() {
        public void run() {
            invalidate();
        }
    };

    public PlayerView(Context c, PlayerHost host) {
        super(c, host);
        this.host = host;
        stack.add(new Root());
    }

    @Override
    int background() {
        return Theme.now.panel | 0xFF000000;
    }


    abstract class Page {
        abstract String title();
        abstract void draw(Canvas c);
        abstract void key(int k);

        String sub() {
            return null;
        }

        String mid() {
            return base.str(R.string.select);
        }

        String left() {
            return host.peek(0) == null ? null : base.str(R.string.playing);
        }

        void up(int k) {
        }

        void soft() {
            if (host.peek(0) != null) push(new Now());
        }

        boolean glass() {
            return false;
        }
    }

    Page top() {
        return stack.get(stack.size() - 1);
    }

    void push(Page p) {
        slide(1);
        // now playing never stacks on itself
        for (int i = stack.size() - 1; i > 0; i--)
            if (p instanceof Now && stack.get(i) instanceof Now) stack.remove(i);
        stack.add(p);
    }

    private void pop() {
        if (stack.size() == 1) {
            host.exit();
            return;
        }
        slide(-1);
        stack.remove(stack.size() - 1);
    }

    private void slide(int dir) {
        leaving = top();
        slideDir = dir;
        slideStart = SystemClock.uptimeMillis();
        invalidate();
    }

    void showNow() {
        if (!(top() instanceof Now) && host.peek(0) != null) push(new Now());
    }


    @Override
    void key(int k) {
        if (k == K_BACK || k == K_SOFT_R) {
            pop();
        } else if (k == K_SOFT_L) {
            top().soft();
        } else if (k == K_STAR) {
            host.flipShuffle();
            say(host.str(R.string.shuffle) + ": " + host.str(host.shuffle() ? R.string.on : R.string.off));
        } else if (k == K_POUND) {
            host.cycleRepeat();
            say(host.str(R.string.repeat) + ": " + repeatName());
        } else {
            top().key(k);
        }
    }

    @Override
    void up(int k) {
        top().up(k);
    }

    private String repeatName() {
        return host.str(host.repeat() == Player.REPEAT_OFF ? R.string.off
                : host.repeat() == Player.REPEAT_ALL ? R.string.rep_all : R.string.rep_one);
    }


    // ask for the next frame, the earliest one wins
    void frame(long ms) {
        nextFrame = Math.min(nextFrame, ms);
    }

    // framerate independent easing
    private float ease(float v, float want, float speed) {
        float d = (want - v) * (1 - (float) Math.exp(-dt * speed));
        if (Math.abs(want - v) < 0.004f * Math.max(1, Math.abs(want))) return want;
        frame(0);
        return v + d;
    }

    @Override
    void paintScreen(Canvas c) {
        long t = SystemClock.uptimeMillis();
        dt = Math.min(0.1f, (t - lastFrame) / 1000f);
        lastFrame = t;
        nextFrame = Long.MAX_VALUE;

        Page p = top();
        float q = leaving == null ? 1 : (t - slideStart) / (float) SLIDE;
        if (q >= 1) {
            leaving = null;
            page(c, p, 0);
        } else {
            q = 1 - (1 - q) * (1 - q) * (1 - q);
            page(c, leaving, -q * 240 * slideDir);
            page(c, p, (1 - q) * 240 * slideDir);
            frame(0);
        }
        Theme th = Theme.now;
        boolean glass = p.glass() && leaving == null;
        bar(c, p.left(), p.mid(), host.str(R.string.back), glass ? th.mocor ? 0 : 0x73000000 : th.bar, th.barText);

        removeCallbacks(tick);
        if (live && nextFrame == 0) invalidate();
        else if (live && nextFrame < Long.MAX_VALUE) postDelayed(tick, nextFrame);
    }

    private void page(Canvas c, Page p, float x) {
        c.save();
        c.translate(x, 0);
        c.clipRect(0, 0, 240, p.glass() ? h : h - BAR);
        p.draw(c);
        c.restore();
    }

    private void head(Canvas c, Page p) {
        header(c, p.title(), p.sub(), Theme.now.sub);
    }


    private float drift = 3;
    private float driftSpeed;
    private Bitmap back, backOld;
    private float backFade = 1;

    // blurred cover drifting around. two stretched 60px bitmaps, so basically free
    private void backdrop(Canvas c, Cover cv, boolean moving) {
        Bitmap b = cv == null ? back : cv.blur;
        if (b != back) {
            backOld = back;
            back = b;
            backFade = backOld == null ? 1 : 0;
        }
        boolean fx = host.effects();
        driftSpeed = fx ? ease(driftSpeed, moving ? 1 : 0, 2) : 0;
        drift += dt * driftSpeed;
        backFade = fx ? Math.min(1, backFade + dt * 1.6f) : 1;
        if (backFade < 1) frame(30);
        // 20 fps is plenty for something this slow
        if (driftSpeed > 0.01f) frame(45);
        if (back == null) {
            box(c, 0, 0, 240, h, 0, background());
            return;
        }
        if (backFade < 1) blob(c, backOld, 255);
        blob(c, back, (int) (255 * backFade));
        box(c, 0, 0, 240, h, 0, Theme.now.glass);
    }

    private void blob(Canvas c, Bitmap b, int alpha) {
        layer(c, b, 1, drift * 0.23f, alpha);
        if (host.effects()) layer(c, b, -1, drift * 0.31f + 2, alpha * 130 / 255);
    }

    private void layer(Canvas c, Bitmap b, int flip, float t, int alpha) {
        float s = h * (1.75f + 0.15f * (float) Math.sin(t * 0.7f));
        c.save();
        c.translate(120 + 46 * (float) Math.sin(t), h / 2 + 34 * (float) Math.cos(t * 1.3f));
        c.rotate(flip * 25 * (float) Math.sin(t * 0.5f));
        c.scale(flip, flip);
        bitmap(c, b, -s / 2, -s / 2, s, alpha);
        c.restore();
    }

    // d = distance from the middle one, in covers
    private void cover(Canvas c, Bitmap b, float mid, float size, float d, float gap, float next) {
        if (b == null) return;
        float a = Math.min(1, Math.abs(d)), far = Math.max(0, Math.abs(d) - 1);
        float w = size * (1 - 0.6f * a);
        float outer = size * (1 - 0.1f * a), inner = size * (1 - 0.28f * a);
        float x = 120 + Math.signum(d) * (gap * a + next * far);
        if (x + w < 0 || x - w > 240) return;
        float l = d > 0 ? inner : outer, r = d > 0 ? outer : inner;
        if (d == 0) l = r = size;
        float k = Pix.TALL - 0.5f;
        quad(b, x - w / 2, mid - l / 2, x + w / 2, mid - r / 2, x + w / 2, mid + r * k, x - w / 2, mid + l * k);
        if (a > 0.02f) {
            int m = (int) (255 * (1 - 0.45f * a));
            paint.setColorFilter(new LightingColorFilter(m << 16 | m << 8 | m, 0));
        }
        paint.setColor(WHITE);
        c.drawBitmap(b, matrix, paint);
        paint.setColorFilter(null);
    }

    private void quad(Bitmap b, float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3) {
        float w = b.getWidth(), t = b.getHeight();
        from[2] = from[4] = w;
        from[5] = from[7] = t;
        to[0] = x0;
        to[1] = y0;
        to[2] = x1;
        to[3] = y1;
        to[4] = x2;
        to[5] = y2;
        to[6] = x3;
        to[7] = y3;
        matrix.setPolyToPoly(from, 0, to, 0, 4);
    }

    private Bitmap tall(Song s, boolean album) {
        Cover v = s == null ? null : host.cover(s, album);
        return v == null ? null : v.tall;
    }

    private void bars(Canvas c, float x, float y, int color) {
        paint.setColor(color);
        boolean go = host.playing();
        float t = SystemClock.uptimeMillis() / 1000f;
        for (int i = 0; i < 3; i++) {
            float v = go ? 0.3f + 0.7f * Math.abs((float) Math.sin(t * (3.1f + i * 1.3f) + i * 2)) : 0.3f;
            box(c, x + i * 4, y - 11 * v, x + i * 4 + 3, y, 0, color);
        }
        if (go) frame(80);
    }

    private void chevron(Canvas c, float x, float y, int color) {
        path.rewind();
        path.moveTo(x - 2, y - 4.5f);
        path.lineTo(x + 2.5f, y);
        path.lineTo(x - 2, y + 4.5f);
        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.6f);
        c.drawPath(path, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private static String time(int ms) {
        int s = Math.max(0, ms) / 1000;
        return s >= 3600 ? String.format("%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format("%d:%02d", s / 60, s % 60);
    }

    private void line(Canvas c, float y, float v, int track, int fill) {
        box(c, 12, y - 2, 228, y + 2, 2, track);
        float x = 12 + 216 * Math.max(0, Math.min(1, v));
        box(c, 12, y - 2, x, y + 2, 2, fill);
        paint.setColor(fill);
        c.drawCircle(x, y, 4.5f, paint);
    }


    class Root extends Page {
        private int sel;
        private Cover now, old;
        private float fade = 1, age;
        private int pick;

        private int[] items() {
            int[] all = {R.string.now_playing, R.string.cover_flow, R.string.artists, R.string.albums, R.string.songs,
                    R.string.shuffle_all, R.string.options};
            return host.peek(0) == null ? Arrays.copyOfRange(all, 1, all.length) : all;
        }

        @Override
        String title() {
            return host.str(R.string.media_player);
        }

        @Override
        void key(int k) {
            int[] it = items();
            int n = it.length;
            sel = Math.min(sel, n - 1);
            if (k == K_UP) sel = (sel + n - 1) % n;
            else if (k == K_DOWN) sel = (sel + 1) % n;
            else if (k == K_OK) open(it[sel]);
            else if (k > K_DIGIT && k <= K_DIGIT + n) open(it[sel = k - K_DIGIT - 1]);
        }

        private void open(int id) {
            boolean none = host.songs().isEmpty();
            if (id == R.string.now_playing) push(new Now());
            else if (id == R.string.options) push(new Options());
            else if (none) say(host.str(host.loading() ? R.string.loading : R.string.no_music));
            else if (id == R.string.cover_flow) push(new Flow());
            else if (id == R.string.artists) push(new Items(host.str(id), host.artists(), true));
            else if (id == R.string.albums) push(new Items(host.str(id), host.albums(), false));
            else if (id == R.string.songs) push(new Items(host.str(id), host.songs(), false));
            else {
                host.play(host.songs(), 0, true);
                push(new Now());
            }
        }

        @Override
        void draw(Canvas c) {
            Theme t = Theme.now;
            box(c, 0, 0, 240, h - BAR, 0, background());
            floating(c);
            int[] it = items();
            sel = Math.min(sel, it.length - 1);
            text(c, title(), 10, 22, t.mocor ? 16 : 17, REGULAR, t.mocor ? t.sub : t.text, Paint.Align.LEFT, 124);
            if (!t.mocor) box(c, 0, HEAD - 1, 136, HEAD, 0, t.accent);
            float rh = Math.min(36, (h - BAR - HEAD) / it.length);
            for (int i = 0; i < it.length; i++) {
                float y = HEAD + i * rh;
                boolean f = i == sel;
                if (f) box(c, 0, y, 136, y + rh, 0, t.sel);
                text(c, host.str(it[i]), 10, y + rh / 2 + 5, 14, REGULAR, f ? t.selText : t.text, Paint.Align.LEFT, 106);
                if (it[i] == R.string.now_playing) bars(c, 119, y + rh / 2 + 5, f ? t.selText : t.accent);
                else if (it[i] != R.string.shuffle_all) chevron(c, 126, y + rh / 2, f ? t.selText : t.sub);
            }
        }

        private void floating(Canvas c) {
            Song s = host.peek(0);
            List<Group> al = host.albums();
            if (s == null && !al.isEmpty()) s = al.get(pick % al.size()).songs.get(0);
            Cover v = s == null ? null : host.cover(s, host.peek(0) == null);
            if (v != null && v != now) {
                old = now;
                now = v;
                fade = 0;
                age = 0;
            }
            if (now == null) return;
            boolean fx = host.effects();
            age += dt;
            if (fx) frame(45);
            // without music go through random albums, like the real one did
            if (age > 7 && host.peek(0) == null && fx && al.size() > 1) {
                pick += 1 + (int) (Math.random() * (al.size() - 1));
                age = 0;
            }
            fade = Math.min(1, fade + dt * 1.4f);
            if (fade < 1) frame(30);
            c.save();
            c.clipRect(136, 0, 240, h - BAR);
            if (fade < 1 && old != null) pane(c, old.art, 255);
            pane(c, now.art, (int) (255 * fade));
            for (int i = 0; i < 10; i++) box(c, 136 + i, 0, 137 + i, h - BAR, 0, (60 - i * 6) << 24);
            c.restore();
        }

        private void pane(Canvas c, Bitmap b, int alpha) {
            float t = host.effects() ? SystemClock.uptimeMillis() / 1000f : 0;
            float s = (h - BAR) * (1.14f + 0.08f * (float) Math.sin(t * 0.11f));
            float x = 188 - s / 2 + 38 * (float) Math.sin(t * 0.17f), y = (h - BAR - s) / 2 + 9 * (float) Math.cos(t * 0.13f);
            bitmap(c, b, x, y, s, alpha);
        }
    }


    private static final String[] T9 = {"", "", "abc", "def", "ghi", "jkl", "mno", "pqrs", "tuv", "wxyz"};

    class Items extends Page {
        private final String title;
        private final List<?> list;
        private final boolean artists;
        int sel;
        private float scroll = -1;
        private int jumpKey, jumpAt;
        private long jumpTime = -5000;
        private String letter;

        Items(String title, List<?> list, boolean artists) {
            this.title = title;
            this.list = list;
            this.artists = artists;
        }

        @Override
        String title() {
            return title;
        }

        @Override
        String sub() {
            return list.isEmpty() ? null : (sel + 1) + "/" + list.size();
        }

        private String name(int i) {
            Object o = list.get(i);
            return o instanceof Song ? ((Song) o).title : ((Group) o).title;
        }

        @Override
        void key(int k) {
            int n = list.size();
            if (n == 0) return;
            // hold = faster and faster, thats the wheel for you
            int step = repeats > 45 ? 10 : repeats > 25 ? 4 : repeats > 10 ? 2 : 1;
            if (k == K_UP) sel = repeats == 0 && sel == 0 ? n - 1 : Math.max(0, sel - step);
            else if (k == K_DOWN) sel = repeats == 0 && sel == n - 1 ? 0 : Math.min(n - 1, sel + step);
            else if (k == K_OK) open();
            else if (k > K_DIGIT) jump(k - K_DIGIT);
            if (repeats > 10 && (k == K_UP || k == K_DOWN)) hint(first(name(sel)));
        }

        private void hint(char ch) {
            letter = String.valueOf(ch).toUpperCase();
            jumpTime = SystemClock.uptimeMillis();
        }

        // 5 = J, 5 5 = K, same as writing a text
        private void jump(int d) {
            String set = T9[d];
            boolean same = d == jumpKey && SystemClock.uptimeMillis() - jumpTime < 1200;
            int start = same ? jumpAt + 1 : 0;
            if (d == 1) {
                sel = 0;
                return;
            }
            for (int j = 0; j < set.length(); j++) {
                int a = (start + j) % set.length();
                for (int i = 0; i < list.size(); i++) {
                    if (first(name(i)) != set.charAt(a)) continue;
                    sel = i;
                    jumpKey = d;
                    jumpAt = a;
                    hint(set.charAt(a));
                    return;
                }
            }
        }

        private void open() {
            Object o = list.get(sel);
            if (o instanceof Song) {
                List<Song> l = new ArrayList<Song>();
                for (Object x : list) l.add((Song) x);
                host.play(l, sel, false);
                push(new Now());
                return;
            }
            Group g = (Group) o;
            if (artists) {
                List<Group> al = Library.albums(getContext(), g.songs);
                if (al.size() > 1) {
                    // first row plays the whole lot
                    Group all = new Group();
                    all.title = host.str(R.string.all_songs);
                    all.sub = g.sub;
                    all.songs.addAll(g.songs);
                    al.add(0, all);
                    push(new Items(g.title, al, false));
                    return;
                }
            }
            push(new Items(g.title, g.songs, false));
        }

        @Override
        void draw(Canvas c) {
            Theme t = Theme.now;
            box(c, 0, 0, 240, h - BAR, 0, background());
            int n = list.size();
            sel = Math.max(0, Math.min(sel, n - 1));
            boolean pics = !artists && n > 0 && list.get(0) instanceof Group;
            float rh = pics ? 44 : 38, room = h - BAR - HEAD;
            float max = Math.max(0, n * rh - room);
            float want = Math.max(0, Math.min(max, sel * rh + rh / 2 - room / 2));
            scroll = scroll < 0 || !host.effects() ? want : ease(scroll, want, 16);
            Song cur = host.peek(0);
            c.save();
            c.clipRect(0, HEAD, 240, h - BAR);
            for (int i = (int) (scroll / rh); i < n && i * rh - scroll < room; i++) {
                float y = HEAD + i * rh - scroll;
                boolean f = i == sel;
                if (f) box(c, 0, y, 240, y + rh, 0, t.sel);
                else box(c, 10, y + rh - 1, 230, y + rh, 0, t.line);
                int ink = f ? t.selText : t.text, dim = f ? t.selSub : t.sub;
                Object o = list.get(i);
                float x = 10;
                if (o instanceof Song) {
                    Song s = (Song) o;
                    boolean on = cur != null && cur.id == s.id && s.id >= 0;
                    if (on) bars(c, 216, y + rh / 2 + 5, f ? ink : t.accent);
                    else text(c, time(s.dur), 230, y + 16, 11, REGULAR, dim, Paint.Align.RIGHT, 50);
                    text(c, s.title, x, y + 17, 14, REGULAR, on && !f ? t.accent : ink, Paint.Align.LEFT, 180);
                    text(c, s.artist, x, y + 31, 11, REGULAR, dim, Paint.Align.LEFT, 200);
                } else {
                    Group g = (Group) o;
                    if (pics) {
                        Cover v = host.cover(g.songs.get(0), true);
                        if (v != null) bitmap(c, v.art, 6, y + 4, 36);
                        else box(c, 6, y + 4, 42, y + 40, 0, t.line);
                        x = 50;
                    }
                    text(c, g.title, x, y + rh / 2 - 1, 14, REGULAR, ink, Paint.Align.LEFT, 214 - x);
                    text(c, g.sub, x, y + rh / 2 + 13, 11, REGULAR, dim, Paint.Align.LEFT, 214 - x);
                    chevron(c, 227, y + rh / 2, dim);
                }
            }
            int shown = (int) (room / rh);
            scrollbar(c, (int) (scroll / rh), shown, n, HEAD + 2, h - BAR - 2);
            c.restore();
            head(c, this);

            float left = (900 - (SystemClock.uptimeMillis() - jumpTime)) / 250f;
            if (letter != null && left > 0) {
                int a = (int) (255 * Math.min(1, left));
                box(c, 92, h / 2 - 30, 148, h / 2 + 26, 6, (a * 200 / 255) << 24 | 0x15171A);
                text(c, letter, 120, h / 2 + 11, 36, LIGHT, a << 24 | 0xFFFFFF, Paint.Align.CENTER, 60);
                frame(60);
            }
        }
    }

    private static char first(String s) {
        if (s.length() == 0) return ' ';
        char ch = Character.toLowerCase(Normalizer.normalize(s.substring(0, 1), Normalizer.Form.NFD).charAt(0));
        // this one has no decomposition
        return ch == 'ł' ? 'l' : ch;
    }


    class Flow extends Page {
        private int sel;
        private float at;

        Flow() {
            Song s = host.peek(0);
            List<Group> l = host.albums();
            for (int i = 0; s != null && i < l.size(); i++)
                if (l.get(i).songs.get(0).albumId == s.albumId) at = sel = i;
        }

        @Override
        String title() {
            return host.str(R.string.cover_flow);
        }

        @Override
        String sub() {
            return (sel + 1) + "/" + host.albums().size();
        }

        @Override
        boolean glass() {
            return true;
        }

        @Override
        void key(int k) {
            List<Group> l = host.albums();
            if (l.isEmpty()) return;
            int step = repeats > 20 ? 3 : 1;
            if (k == K_LEFT || k == K_UP) sel = Math.max(0, sel - step);
            else if (k == K_RIGHT || k == K_DOWN) sel = Math.min(l.size() - 1, sel + step);
            else if (k == K_OK) push(new Items(l.get(sel).title, l.get(sel).songs, false));
        }

        @Override
        void draw(Canvas c) {
            Theme t = Theme.now;
            List<Group> l = host.albums();
            if (l.isEmpty()) {
                box(c, 0, 0, 240, h, 0, background());
                return;
            }
            sel = Math.min(sel, l.size() - 1);
            at = ease(at, sel, 9);
            backdrop(c, host.cover(l.get(sel).songs.get(0), true), true);
            head(c, this);
            float size = Math.min(128, (h - BAR - HEAD) * 0.52f), mid = HEAD + 14 + size / 2;
            int near = Math.round(at);
            // far ones first, middle one on top
            for (int i = 4; i >= 0; i--)
                for (int s = -1; s <= 1; s += 2) {
                    int j = near + i * s;
                    if (j < 0 || j >= l.size() || i == 0 && s > 0) continue;
                    cover(c, tall(l.get(j).songs.get(0), true), mid, size, j - at, size * 0.72f, size * 0.26f);
                }
            Group g = l.get(sel);
            text(c, g.title, 120, h - BAR - 34, 16, REGULAR, t.text, Paint.Align.CENTER, 224);
            text(c, g.sub, 120, h - BAR - 17, 12, REGULAR, t.glassSub, Paint.Align.CENTER, 224);
        }
    }


    class Now extends Page {
        private Song shown;
        private int shownAt;
        private float fly, zoom = 1, volume;
        private long volumeTime = -5000, titleTime;
        private int pressed, scrub = -1;
        private boolean held;

        @Override
        String title() {
            return host.str(R.string.now_playing);
        }

        @Override
        String sub() {
            return host.count() == 0 ? null : (host.index() + 1) + "/" + host.count();
        }

        @Override
        String mid() {
            return host.str(host.playing() ? R.string.pause : R.string.play);
        }

        @Override
        String left() {
            return host.str(R.string.options);
        }

        @Override
        void soft() {
            push(new Options());
        }

        @Override
        boolean glass() {
            return true;
        }

        @Override
        void key(int k) {
            if (k == K_OK) {
                host.toggle();
            } else if (k == K_UP || k == K_DOWN) {
                host.volumeKey(k == K_UP ? 1 : -1);
                volumeTime = SystemClock.uptimeMillis();
            } else if (k == K_LEFT || k == K_RIGHT) {
                // short press is skip, that waits for key up. held is seeking
                if (repeats == 0) {
                    pressed = k;
                    held = false;
                    return;
                }
                if (pressed != k) return;
                held = true;
                if (scrub < 0) scrub = host.pos();
                int d = 1000 + Math.min(9000, repeats * 80);
                scrub = Math.max(0, Math.min(host.dur(), scrub + (k == K_LEFT ? -d : d)));
            } else if (k >= K_DIGIT) {
                host.seek((int) (host.dur() / 10L * (k - K_DIGIT)));
            }
        }

        @Override
        void up(int k) {
            if (k != pressed) return;
            pressed = 0;
            if (held) host.seek(scrub);
            else host.skip(k == K_LEFT ? -1 : 1);
            scrub = -1;
        }

        @Override
        void draw(Canvas c) {
            Theme t = Theme.now;
            Song s = host.peek(0);
            if (s == null) {
                box(c, 0, 0, 240, h, 0, background());
                head(c, this);
                return;
            }
            if (s != shown) {
                int n = host.count(), d = host.index() - shownAt;
                if (shown != null) fly = (d > 0) == (Math.abs(d) < n - 1 || n == 2 && d > 0) ? 1 : -1;
                shown = s;
                titleTime = SystemClock.uptimeMillis();
            }
            shownAt = host.index();
            if (!host.effects()) fly = 0;
            fly = ease(fly, 0, 8);
            zoom = ease(zoom, host.playing() ? 1 : 0.9f, 9);

            backdrop(c, host.cover(s, false), host.playing());
            head(c, this);

            float size = Math.min(132, (h - BAR - HEAD) * 0.53f), mid = HEAD + 6 + size / 2;
            for (int i = 2; i >= 0; i--)
                for (int k = -1; k <= 1; k += 2) {
                    if (i == 0 && k > 0) continue;
                    float d = i * k + fly;
                    cover(c, tall(host.peek(i * k), false), mid, size * (i == 0 ? zoom : 0.9f), d, size * 0.78f, size * 0.4f);
                }

            float y = h - BAR - 74;
            marquee(c, s.title, y, t.text);
            text(c, s.artist, 120, y + 17, 12, REGULAR, t.glassSub, Paint.Align.CENTER, 220);

            // the bar turns into volume for a moment, just like the wheel did
            y = h - BAR - 34;
            if (SystemClock.uptimeMillis() - volumeTime < 1500) {
                float v = host.volume() / (float) Math.max(1, host.maxVolume());
                volume = ease(volume, v, 20);
                line(c, y, volume, t.glassTrack, t.text);
                glyph(c, G_VOL, 12, y + 7, 16, t.text);
                text(c, host.volume() + "/" + host.maxVolume(), 228, y + 20, 11, REGULAR, t.text, Paint.Align.RIGHT, 60);
                frame(100);
                return;
            }
            volume = host.volume() / (float) Math.max(1, host.maxVolume());
            int dur = host.dur(), pos = scrub >= 0 ? scrub : host.pos();
            line(c, y, dur > 0 ? pos / (float) dur : 0, t.glassTrack, t.accent);
            text(c, time(pos), 12, y + 20, 11, REGULAR, t.text, Paint.Align.LEFT, 60);
            text(c, "-" + time(dur - pos), 228, y + 20, 11, REGULAR, t.text, Paint.Align.RIGHT, 60);
            int off = t.glassSub & 0xFFFFFF | 0x70000000;
            glyph(c, G_SHUFFLE, 98, y + 7, 17, host.shuffle() ? t.accent : off);
            glyph(c, host.repeat() == Player.REPEAT_ONE ? G_ONE : G_REPEAT, 125, y + 7, 17,
                    host.repeat() == Player.REPEAT_OFF ? off : t.accent);
            if (host.playing()) frame(500);
        }

        private void marquee(Canvas c, String s, float y, int color) {
            type(17, REGULAR);
            float w = paint.measureText(s);
            if (w <= 220) {
                text(c, s, 120, y, 17, REGULAR, color, Paint.Align.CENTER, 1000);
                return;
            }
            float gap = 40, t = (SystemClock.uptimeMillis() - titleTime) / 1000f, trip = (w + gap) / 32;
            float x = Math.max(0, t % (trip + 2) - 2) * 32;
            c.save();
            c.clipRect(10, y - 20, 230, y + 8);
            text(c, s, 10 - x, y, 17, REGULAR, color, Paint.Align.LEFT, 10000);
            text(c, s, 10 - x + w + gap, y, 17, REGULAR, color, Paint.Align.LEFT, 10000);
            c.restore();
            frame(x == 0 ? 60 : 30);
        }
    }


    class Options extends Page {
        private int sel;

        private final Song song = host.peek(0);
        private final int[] ids = song == null
                ? new int[]{R.string.shuffle, R.string.repeat, R.string.effects, R.string.rescan}
                : new int[]{R.string.shuffle, R.string.repeat, R.string.go_album, R.string.go_artist, R.string.effects, R.string.rescan};

        @Override
        String title() {
            return host.str(R.string.options);
        }

        private String value(int id) {
            if (id == R.string.shuffle) return host.str(host.shuffle() ? R.string.on : R.string.off);
            if (id == R.string.repeat) return repeatName();
            if (id == R.string.effects) return host.str(host.effects() ? R.string.on : R.string.off);
            return null;
        }

        private void group(List<Group> l) {
            for (Group g : l)
                for (Song s : g.songs)
                    if (s.id == song.id) {
                        Items i = new Items(g.title, g.songs, false);
                        i.sel = g.songs.indexOf(s);
                        push(i);
                        return;
                    }
        }

        @Override
        void key(int k) {
            int n = ids.length, id = ids[sel];
            if (k == K_UP) sel = (sel + n - 1) % n;
            else if (k == K_DOWN) sel = (sel + 1) % n;
            else if (k != K_OK) return;
            else if (id == R.string.shuffle) host.flipShuffle();
            else if (id == R.string.repeat) host.cycleRepeat();
            else if (id == R.string.effects) host.flipEffects();
            else if (id == R.string.go_album) group(host.albums());
            else if (id == R.string.go_artist) group(host.artists());
            else {
                host.rescan();
                say(host.str(R.string.scanning));
            }
        }

        @Override
        void draw(Canvas c) {
            Theme t = Theme.now;
            box(c, 0, 0, 240, h - BAR, 0, background());
            head(c, this);
            float rh = Math.min(40, (h - BAR - HEAD) / ids.length);
            for (int i = 0; i < ids.length; i++) {
                float y = HEAD + i * rh;
                boolean f = i == sel;
                if (f) box(c, 0, y, 240, y + rh, 0, t.sel);
                else box(c, 10, y + rh - 1, 230, y + rh, 0, t.line);
                String v = value(ids[i]);
                text(c, host.str(ids[i]), 12, y + rh / 2 + 5, 15, REGULAR, f ? t.selText : t.text, Paint.Align.LEFT, v == null ? 214 : 150);
                if (v != null) text(c, v, 230, y + rh / 2 + 5, 12, REGULAR, f ? t.selText : t.accent, Paint.Align.RIGHT, 70);
            }
        }
    }
}
