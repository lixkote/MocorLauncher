package pl.mocor.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.inputmethodservice.InputMethodService;
import android.os.Handler;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;

import java.util.HashSet;
import java.util.Set;

public class KeyboardService extends InputMethodService implements Typer.Out {
    static final int[] SPEED = {600, 900, 1300};
    private final Handler ui = new Handler();
    private final Typer typer = new Typer(this);
    private Mouse mouse;
    // ups that belong to downs we ate
    private final Set<Integer> eaten = new HashSet<Integer>();
    private SharedPreferences prefs;
    private KeyStrip strip;
    private boolean text, number;
    private int action, wait;

    private final Runnable timeout = new Runnable() {
        public void run() {
            typer.done();
            draw();
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences("launcher", MODE_PRIVATE);
        mouse = new Mouse(this);
        typer.polish = prefs.getBoolean("kb_pl", true);
    }

    @Override
    public View onCreateInputView() {
        strip = new KeyStrip(this, typer);
        return strip;
    }

    // android hides keyboards when the phone has real keys, and thats all we got
    @Override
    public boolean onEvaluateInputViewShown() {
        return true;
    }

    @Override
    public boolean onEvaluateFullscreenMode() {
        return false;
    }

    @Override
    public boolean onShowInputRequested(int flags, boolean change) {
        return text;
    }

    @Override
    public void onStartInput(EditorInfo e, boolean again) {
        super.onStartInput(e, again);
        Theme.now = Theme.find(prefs.getString("theme", "holo"));
        ScreenView.anim = prefs.getBoolean("anim", true);
        wait = SPEED[prefs.getInt("kb_speed", 1)];
        int type = e.inputType & InputType.TYPE_MASK_CLASS;
        text = type == InputType.TYPE_CLASS_TEXT;
        number = type == InputType.TYPE_CLASS_NUMBER || type == InputType.TYPE_CLASS_PHONE || type == InputType.TYPE_CLASS_DATETIME;
        boolean lines = (e.inputType & InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0;
        action = lines || (e.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0 ? 0 : e.imeOptions & EditorInfo.IME_MASK_ACTION;
        if (text || number) mouse.typing(e.packageName == null ? "" : e.packageName);
        else mouse.done();
        ui.removeCallbacks(timeout);
        typer.reset();
        if (text) {
            InputMethodManager m = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            m.showSoftInputFromInputMethod(getWindow().getWindow().getAttributes().token, 0);
        } else if (isInputViewShown()) {
            requestHideSelf(0);
        }
        draw();
    }

    @Override
    public void onFinishInput() {
        ui.removeCallbacks(timeout);
        text = number = false;
        mouse.done();
        typer.reset();
        super.onFinishInput();
    }

    @Override
    public void onUpdateSelection(int a, int b, int c, int d, int e, int f) {
        super.onUpdateSelection(a, b, c, d, e, f);
        typer.auto();
        draw();
    }

    private int tall;

    private void draw() {
        if (strip == null) return;
        if (tall != typer.page) strip.requestLayout();
        tall = typer.page;
        strip.invalidate();
    }


    @Override
    public boolean onKeyDown(int code, KeyEvent e) {
        if (!press(code, e.getRepeatCount())) return false;
        eaten.add(code);
        draw();
        return true;
    }

    @Override
    public boolean onKeyUp(int code, KeyEvent e) {
        return eaten.remove(code);
    }

    private boolean press(int code, int held) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null || !text && !number) return false;
        if (held == 0) mouse.off();
        if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_DEL || code == KeyEvent.KEYCODE_CLEAR) return delete(ic, code, held);
        if (!text) return number(ic, code, held);

        if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) {
            int d = code - KeyEvent.KEYCODE_0;
            ui.removeCallbacks(timeout);
            if (held == 0) typer.digit(d);
            else if (held == 1) typer.hold(d);
            if (typer.key >= 0) ui.postDelayed(timeout, wait);
            return true;
        }
        if (code == KeyEvent.KEYCODE_STAR) {
            if (held == 0) typer.star();
            return true;
        }
        if (code == KeyEvent.KEYCODE_POUND) {
            // tap = case, hold = language. tap waits for nothing, so undo it when it turns out to be a hold
            if (held == 0) {
                before = typer.mode;
                typer.pound();
                ui.removeCallbacks(timeout);
                if (typer.key >= 0) ui.postDelayed(timeout, wait);
            } else if (held == 1) {
                typer.mode = before;
                typer.language();
                prefs.edit().putBoolean("kb_pl", typer.polish).apply();
            }
            return true;
        }

        if (typer.page >= 0) {
            switch (code) {
                case KeyEvent.KEYCODE_DPAD_LEFT: typer.move(-1, 0); return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT: typer.move(1, 0); return true;
                case KeyEvent.KEYCODE_DPAD_UP: typer.move(0, -1); return true;
                case KeyEvent.KEYCODE_DPAD_DOWN: typer.move(0, 1); return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER: if (held == 0) typer.pick(typer.cell); return true;
            }
        }

        if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) return false;
        boolean picking = typer.key >= 0;
        ui.removeCallbacks(timeout);
        typer.done();
        // right while picking just accepts the letter, same as on every old phone
        if (code == KeyEvent.KEYCODE_DPAD_RIGHT && picking) return true;
        if ((code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER)
                && action != EditorInfo.IME_ACTION_UNSPECIFIED && action != EditorInfo.IME_ACTION_NONE) {
            if (held == 0) ic.performEditorAction(action);
            return true;
        }
        draw();
        return false;
    }

    private int before;

    private boolean delete(InputConnection ic, int code, int held) {
        if (typer.page >= 0) {
            typer.page = -1;
            return true;
        }
        if (code == KeyEvent.KEYCODE_BACK && !prefs.getBoolean("kb_back", true)) {
            typer.done();
            return false;
        }
        ui.removeCallbacks(timeout);
        typer.done();
        CharSequence sel = ic.getSelectedText(0), left = ic.getTextBeforeCursor(2, 0);
        if (sel != null && sel.length() > 0) {
            ic.commitText("", 1);
            return true;
        }
        // nothing left: back is back again. but not while its still held, or you fly out of the app
        if (left == null || left.length() == 0) return held > 0;
        int n = left.length() == 2 && Character.isSurrogatePair(left.charAt(0), left.charAt(1)) ? 2 : 1;
        ic.deleteSurroundingText(n, 0);
        return true;
    }

    // number fields type digits on their own, they only miss the dot and minus
    private boolean number(InputConnection ic, int code, int held) {
        if ((getCurrentInputEditorInfo().inputType & InputType.TYPE_MASK_CLASS) != InputType.TYPE_CLASS_NUMBER) return false;
        if (code != KeyEvent.KEYCODE_STAR && code != KeyEvent.KEYCODE_POUND) return false;
        if (held == 0) ic.commitText(code == KeyEvent.KEYCODE_STAR ? "." : "-", 1);
        return true;
    }


    public void compose(String s) {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) ic.setComposingText(s, 1);
    }

    public void finish() {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) ic.finishComposingText();
    }

    public void commit(String s) {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) ic.commitText(s, 1);
    }

    public boolean caps() {
        InputConnection ic = getCurrentInputConnection();
        EditorInfo e = getCurrentInputEditorInfo();
        return text && ic != null && e != null && ic.getCursorCapsMode(e.inputType) != 0;
    }
}
