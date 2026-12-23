package pl.mocor.launcher;

public class Theme {
    static final Theme HOLO = new Theme(), MOCOR = new Theme(), DARK = new Theme();
    static final Theme[] ALL = {MOCOR, DARK, HOLO};
    static Theme now = HOLO;

    String id;
    // which icon set, m_ = kitkat flat, h_ = square ones
    String icons = "m_";
    boolean mocor = true;
    int drawer, panel, strip;
    int text, sub, line, accent;
    int sel, row, selText = 0xFFFFFFFF, selSub = 0xFFE3F0FC;
    int cell;
    int bar, barText, track, trackSel = 0x66FFFFFF;
    int homeRail, homeBar;
    // blue strip behind the toggles, 0 = separate dark cards
    int tiles;
    int card;
    // tint over the blurred cover in the player
    int glass, glassSub, glassTrack;

    static {
        Theme t = HOLO;
        t.id = "holo";
        t.icons = "h_";
        t.mocor = false;
        t.drawer = 0xE0101214;
        t.panel = 0xF215171A;
        t.text = t.barText = 0xFFFFFFFF;
        t.sub = 0xFFA0A6AB;
        t.line = 0xFF2A2D31;
        t.accent = 0xFF33B5E5;
        t.sel = 0xFF1F87AD;
        t.row = 0xFF175A73;
        t.cell = 0x6633B5E5;
        t.bar = 0xFF0B0C0E;
        t.track = 0xFF45494D;
        t.trackSel = 0xFF0D3543;
        t.homeRail = 0x59000000;
        t.homeBar = 0x8C000000;
        t.card = 0xFF25282C;
        t.glass = 0x960C0E10;
        t.glassSub = 0xFFC9CFD3;
        t.glassTrack = 0x59FFFFFF;

        // eyeballed from photos of the stock settings and calculator
        t = MOCOR;
        t.id = "mocor";
        t.drawer = t.panel = t.bar = 0xFFF1F2F4;
        t.strip = 0xFF23273B;
        t.text = t.barText = 0xFF333945;
        t.sub = 0xFF69707D;
        t.line = 0xFFD3D6DB;
        t.accent = t.sel = t.row = 0xFF1C82DC;
        t.cell = 0xFFC3DFF8;
        t.track = 0xFFC9CDD3;
        t.homeRail = 0x4D000000;
        t.tiles = 0xFF1C82DC;
        t.glass = 0xB3F1F2F4;
        t.glassSub = 0xFF4A515E;
        t.glassTrack = 0x40000000;

        t = DARK;
        t.id = "mocor_dark";
        t.drawer = t.panel = t.bar = 0xFF1B1D24;
        t.strip = 0xFF111319;
        t.text = t.barText = 0xFFE9EBEF;
        t.sub = 0xFF9AA1AE;
        t.line = 0xFF30333D;
        t.accent = 0xFF4AA3F0;
        t.sel = t.row = 0xFF1A6DB8;
        t.cell = 0xFF21476B;
        t.track = 0xFF434753;
        t.homeRail = 0x99000000;
        t.homeBar = 0x73000000;
        t.card = 0xFF292C35;
        t.glass = 0x9E14161C;
        t.glassSub = 0xFFC6CCD6;
        t.glassTrack = 0x59FFFFFF;
    }

    static Theme find(String id) {
        for (Theme t : ALL) if (t.id.equals(id)) return t;
        return HOLO;
    }
}
