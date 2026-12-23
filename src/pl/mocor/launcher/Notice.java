package pl.mocor.launcher;

import android.app.PendingIntent;
import android.graphics.Bitmap;

public class Notice {
    public String pkg;
    public String tag;
    public int id;
    public String app;
    public String title;
    public String text;
    public String time;
    public Bitmap icon;
    public boolean clearable;
    public boolean autoCancel;
    public PendingIntent intent;

    public String key() {
        return pkg + "|" + tag + "|" + id;
    }
}
