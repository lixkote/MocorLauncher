package pl.mocor.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;

// the letter bar under the text, and the symbol pad
public class KeyStrip extends ScreenView {
    static final int LOW = 24, PAD = 96;
    private static final String[] MODES = {"abc", "Abc", "ABC", "123"};
    private final Typer typer;
    private float mark = -1;

    KeyStrip(Context c, Typer t) {
        super(c, null);
        typer = t;
        setFocusable(false);
        setFocusableInTouchMode(false);
    }

    @Override
    protected void onMeasure(int w, int hh) {
        int width = MeasureSpec.getSize(w);
        setMeasuredDimension(width, width * (typer.page >= 0 ? LOW + PAD : LOW) / 240);
    }

    @Override
    void key(int k) {
    }

    @Override
    void paintScreen(Canvas c) {
        Theme t = Theme.now;
        box(c, 0, 0, 240, h, 0, t.panel | 0xFF000000);
        box(c, 0, 0, 240, 1, 0, t.mocor ? t.line : t.accent);
        float y = h - LOW;
        if (typer.page >= 0) pad(c, t);
        else if (typer.key >= 0) letters(c, t);
        else idle(c, t);
        if (typer.page >= 0) {
            text(c, "* #", 10, y + 17, 12, BOLD, t.accent, Paint.Align.LEFT, 40);
            for (int i = 0; i < Typer.SYMBOLS.length; i++) {
                paint.setColor(i == typer.page ? t.accent : t.track);
                c.drawCircle(120 + (i - Typer.SYMBOLS.length / 2) * 9, y + 13, 2.5f, paint);
            }
            text(c, "1-9", 230, y + 17, 12, BOLD, t.accent, Paint.Align.RIGHT, 40);
        }
    }

    private void idle(Canvas c, Theme t) {
        mark = -1;
        box(c, 5, 4, 43, 21, 3, t.accent);
        text(c, MODES[typer.mode], 24, 17, 12, BOLD, WHITE, Paint.Align.CENTER, 36);
        text(c, typer.polish ? "PL" : "EN", 51, 17, 12, REGULAR, t.sub, Paint.Align.LEFT, 30);
        text(c, "#", 178, 17, 12, BOLD, t.accent, Paint.Align.RIGHT, 20);
        text(c, "Aa", 182, 17, 12, REGULAR, t.sub, Paint.Align.LEFT, 30);
        text(c, "*", 212, 19, 14, BOLD, t.accent, Paint.Align.RIGHT, 20);
        text(c, "?!", 216, 17, 12, REGULAR, t.sub, Paint.Align.LEFT, 30);
    }

    private void letters(Canvas c, Theme t) {
        int n = typer.letters().length();
        float w = Math.min(30, 236f / n), left = 120 - w * n / 2;
        mark = mark < 0 ? typer.at * w : glide(mark, typer.at * w, 30);
        box(c, left + mark + 0.5f, 3, left + mark + w - 0.5f, 22, 3, t.accent);
        for (int i = 0; i < n; i++) {
            String s = typer.shown(i);
            boolean f = i == typer.at;
            s = s.equals(" ") ? "␣" : s.equals("\n") ? "¶" : s;
            // no space glyph in roboto on 4.4, so draw one
            if (s.equals("␣")) {
                float x = left + w * i + w / 2;
                int col = f ? WHITE : t.text;
                box(c, x - 6, 16, x + 6, 17.5f, 0, col);
                box(c, x - 6, 12, x - 4.5f, 17, 0, col);
                box(c, x + 4.5f, 12, x + 6, 17, 0, col);
                continue;
            }
            text(c, s, left + w * i + w / 2, 18, 15, f ? BOLD : REGULAR, f ? WHITE : t.text, Paint.Align.CENTER, w + 8);
        }
    }

    // laid out like the keypad, so 5 is the middle one
    private void pad(Canvas c, Theme t) {
        for (int i = 0; i < 9; i++) {
            float x = 4 + i % 3 * 78, y = 3 + i / 3 * 31;
            boolean f = i == typer.cell;
            box(c, x, y, x + 76, y + 29, 3, f ? t.sel : t.mocor && t.card == 0 ? 0xFFE2E5E9 : t.card);
            text(c, "" + (i + 1), x + 5, y + 11, 9, REGULAR, f ? t.selSub : t.sub, Paint.Align.LEFT, 20);
            text(c, Typer.SYMBOLS[typer.page][i], x + 38, y + 20, 17, REGULAR, f ? t.selText : t.text, Paint.Align.CENTER, 60);
        }
    }
}
