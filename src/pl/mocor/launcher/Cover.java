package pl.mocor.launcher;

import android.graphics.Bitmap;

public class Cover {
    static final int SIZE = 144;

    public Bitmap art;
    // art plus faded reflection baked in, so the 3d stuff is one quad
    public Bitmap tall;
    // tiny blurred one for the background, gpu stretches it
    public Bitmap blur;
}
