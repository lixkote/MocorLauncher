package pl.mocor.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.KeyEvent;

// every firmware has its own idea of softkey codes, so just ask which one it is
public class CaptureView extends ScreenView {
    private final Host host;
    private final boolean left;
    private final Runnable done;
    private final Runnable timeout = new Runnable() {
        public void run() {
            done.run();
        }
    };

    public CaptureView(Context c, Host host, boolean left, Runnable done) {
        super(c, host);
        this.host = host;
        this.left = left;
        this.done = done;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        postDelayed(timeout, 8000);
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(timeout);
        super.onDetachedFromWindow();
    }

    @Override
    boolean raw(int code, boolean held) {
        boolean bad = held || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_CALL
                || code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN
                || (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_DPAD_CENTER)
                || code == host.softKey(!left);
        if (bad) return true;
        host.saveSoftKey(left, code);
        say(String.format(host.str(R.string.saved), name(code)));
        done.run();
        return true;
    }

    @Override
    void key(int k) {
    }

    @Override
    void paintScreen(Canvas c) {
        header(c, host.str(left ? R.string.soft_l : R.string.soft_r), null, 0);
        String s = host.str(left ? R.string.press_l : R.string.press_r);
        int cut = s.indexOf(' ', s.length() / 2);
        text(c, s.substring(0, cut), 120, h / 2 - 14, 16, REGULAR, Theme.now.text, Paint.Align.CENTER, 224);
        text(c, s.substring(cut + 1), 120, h / 2 + 8, 16, REGULAR, Theme.now.text, Paint.Align.CENTER, 224);
        text(c, host.str(R.string.press_note), 120, h / 2 + 34, 12, REGULAR, Theme.now.sub, Paint.Align.CENTER, 228);
        box(c, left ? 6 : 190, h - 6, left ? 50 : 234, h - 3, 1, Theme.now.accent);
    }
}
