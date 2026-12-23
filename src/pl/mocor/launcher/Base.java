package pl.mocor.launcher;

// the bit both the launcher and the player have to give to a screen
public interface Base {
    String str(int id);
    int softKey(boolean left);
    void call();
    void volumeKey(int dir);
}
