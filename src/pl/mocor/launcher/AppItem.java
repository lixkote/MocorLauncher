package pl.mocor.launcher;

import android.graphics.Bitmap;

public class AppItem {
    public String label;
    public String pkg;
    public String cls;
    public Bitmap icon;
    public boolean system;
    public boolean hidden;

    public String key() {
        return pkg + "/" + cls;
    }
}
