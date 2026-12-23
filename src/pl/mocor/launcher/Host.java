package pl.mocor.launcher;

import java.util.List;

// everything the screens need from the activity, so they dont touch the system themselves
public interface Host extends Base {
    int TILES = 7;
    int WIFI = 0, DATA = 1, BT = 2, TORCH = 3, PLANE = 4, GEAR = 5, BELL = 6;
    int OFF = 0, ON = 1, BUSY = 2, NONE = 3;
    int MEDIA = 1, RING = 2, BRIGHT = 3, PLAYER = 4;

    List<AppItem> apps();
    List<AppItem> pins();

    void launch(AppItem app);
    void notifications();
    void stockNotices();
    int noticeState();
    void noticeAccess();
    List<Notice> notices();
    int noticeCount();
    void openNotice(Notice n);
    void clearNotice(Notice n);
    void clearNotices();
    void home();
    void drawer();
    void quick();
    void options(AppItem app);

    void saveSoftKey(boolean left, int code);

    boolean clockInMiddle();
    String clock();
    String amPm();
    String day();
    String date();

    // null when theres no music around
    Media media();
    void mediaKey(int d);
    void openMedia();

    int tile(int i);
    void flip(int i);
    void tileSettings(int row, int i);
    int level(int row);
    int max(int row);
    void step(int row, int dir);
    boolean ringLocked();
    // Ringer.SOUND and so on
    int ring();
}
