package pl.mocor.launcher;

// plain multitap, no dictionary. knows nothing about android so it can be tested on a pc
public class Typer {
    interface Out {
        // replaces the letter being picked
        void compose(String s);
        // that letter is final now
        void finish();
        void commit(String s);
        // start of a sentence
        boolean caps();
    }

    static final int LOWER = 0, ONCE = 1, CAPS = 2, NUM = 3;
    private static final String[] PL = {" 0\n", ".,?!-:;'\"@/()1", "abcąć2", "defę3", "ghi4", "jklł5", "mnoóń6", "pqrsś7", "tuv8", "wxyzżź9"};
    private static final String[] EN = {" 0\n", ".,?!-:;'\"@/()1", "abc2", "def3", "ghi4", "jkl5", "mno6", "pqrs7", "tuv8", "wxyz9"};
    static final String[][] SYMBOLS = {
            {".", ",", "?", "!", ":", ";", "-", "'", "\""},
            {"@", "/", "_", "#", "*", "+", "=", "&", "%"},
            {"(", ")", "[", "]", "{", "}", "<", ">", "|"},
            {"€", "$", "£", "°", "~", "^", "\\", "§", "„"},
            {":)", ":(", ":D", ";)", ":P", "xD", "<3", ":*", ":/"},
    };

    private final Out out;
    boolean polish = true;
    int mode;
    // user picked the mode by hand, so autocaps keeps off for one letter
    private boolean manual;
    int key = -1, at;
    private boolean upper;
    int page = -1, cell = 4;

    Typer(Out o) {
        out = o;
    }

    String letters() {
        return key < 0 ? "" : (polish ? PL : EN)[key];
    }

    String shown(int i) {
        String s = letters().substring(i, i + 1);
        // turkish and friends would mess this up with the default locale
        return upper ? s.toUpperCase(java.util.Locale.ENGLISH) : s;
    }

    void reset() {
        key = -1;
        page = -1;
        manual = false;
        if (mode == ONCE) mode = LOWER;
        auto();
    }

    // call after the text or cursor changed
    void auto() {
        if (key >= 0 || manual || mode == CAPS || mode == NUM) return;
        mode = out.caps() ? ONCE : LOWER;
    }

    void digit(int d) {
        if (page >= 0) {
            if (d >= 1) pick(d - 1);
            return;
        }
        if (mode == NUM) {
            out.commit(String.valueOf(d));
            return;
        }
        if (d == key) {
            at = (at + 1) % letters().length();
        } else {
            done();
            key = d;
            at = 0;
            upper = mode == ONCE || mode == CAPS;
        }
        out.compose(shown(at));
    }

    // held key is the number itself
    void hold(int d) {
        if (page >= 0 || mode == NUM) return;
        if (key != d) done();
        key = -1;
        out.compose(String.valueOf(d));
        out.finish();
        used();
    }

    // timeout or another key
    void done() {
        if (key < 0) return;
        key = -1;
        out.finish();
        used();
    }

    private void used() {
        manual = false;
        if (mode == ONCE) mode = LOWER;
        auto();
    }

    void pound() {
        if (page >= 0) {
            page = (page + SYMBOLS.length - 1) % SYMBOLS.length;
            return;
        }
        // letter still open, just flip that one
        if (key >= 0) {
            upper = !upper;
            out.compose(shown(at));
            return;
        }
        mode = (mode + 1) % 4;
        manual = true;
    }

    void language() {
        done();
        polish = !polish;
    }

    void star() {
        done();
        page++;
        cell = 4;
        if (page >= SYMBOLS.length) page = 0;
    }

    void pick(int i) {
        out.commit(SYMBOLS[page][i]);
        page = -1;
        used();
    }

    void move(int dx, int dy) {
        int x = cell % 3 + dx, y = cell / 3 + dy;
        if (x < 0 || x > 2) {
            page = (page + dx + SYMBOLS.length) % SYMBOLS.length;
            x = (x + 3) % 3;
        }
        cell = (y + 3) % 3 * 3 + x;
    }
}
