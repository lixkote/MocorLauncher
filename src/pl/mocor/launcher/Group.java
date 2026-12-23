package pl.mocor.launcher;

import java.util.ArrayList;
import java.util.List;

// an album or an artist
public class Group {
    public String title;
    public String sub;
    public final List<Song> songs = new ArrayList<Song>();
}
