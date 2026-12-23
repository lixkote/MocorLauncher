package pl.mocor.launcher;

import java.util.List;

public interface PlayerHost extends Base {
    boolean loading();
    List<Song> songs();
    List<Group> albums();
    List<Group> artists();
    void rescan();

    Song peek(int d);
    int index();
    int count();
    boolean playing();
    int pos();
    int dur();
    boolean shuffle();
    int repeat();

    void play(List<Song> l, int i, boolean mix);
    void toggle();
    void skip(int d);
    void seek(int ms);
    void flipShuffle();
    void cycleRepeat();

    int volume();
    int maxVolume();
    // null while its loading
    Cover cover(Song s, boolean album);
    boolean effects();
    void flipEffects();
    void exit();
}
