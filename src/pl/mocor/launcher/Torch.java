package pl.mocor.launcher;

import android.graphics.SurfaceTexture;
import android.hardware.Camera;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;

// no torch api on 4.4, gotta hold the whole camera
@SuppressWarnings("deprecation")
public class Torch {
    interface Fail {
        void failed();
    }

    static volatile int state = Host.OFF;
    private static Camera cam;
    private static SurfaceTexture tex;
    private static Handler bg;

    static void set(final boolean on, final Fail fail) {
        if (bg == null) {
            HandlerThread t = new HandlerThread("torch");
            t.start();
            bg = new Handler(t.getLooper());
        }
        state = Host.BUSY;
        bg.post(new Runnable() {
            public void run() {
                close();
                if (!on) return;
                try {
                    cam = Camera.open();
                    Camera.Parameters p = cam.getParameters();
                    if (p.getSupportedFlashModes() == null
                            || !p.getSupportedFlashModes().contains(Camera.Parameters.FLASH_MODE_TORCH))
                        throw new RuntimeException("no torch");
                    p.setFlashMode(Camera.Parameters.FLASH_MODE_TORCH);
                    cam.setParameters(p);
                    // some spreadtrum hals keep the led off until preview runs
                    tex = new SurfaceTexture(0);
                    cam.setPreviewTexture(tex);
                    cam.startPreview();
                    state = Host.ON;
                } catch (Exception e) {
                    close();
                    if (fail != null) new Handler(Looper.getMainLooper()).post(new Runnable() {
                        public void run() {
                            fail.failed();
                        }
                    });
                }
            }
        });
    }

    // waits a bit, so the camera app doesnt start with the camera still taken
    static void release() {
        if (state == Host.OFF) return;
        set(false, null);
        final Object lock = new Object();
        synchronized (lock) {
            bg.post(new Runnable() {
                public void run() {
                    synchronized (lock) {
                        lock.notify();
                    }
                }
            });
            try {
                lock.wait(1500);
            } catch (InterruptedException e) {
            }
        }
    }

    private static void close() {
        if (cam != null) {
            try {
                cam.stopPreview();
            } catch (Exception e) {
            }
            cam.release();
            cam = null;
        }
        if (tex != null) {
            tex.release();
            tex = null;
        }
        state = Host.OFF;
    }
}
