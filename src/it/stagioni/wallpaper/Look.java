package it.stagioni.wallpaper;

import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;

/** Colori e forme dell'interfaccia: gli stessi valori dei temi di Voltly. */
final class Look {
    static final String[] IDS = {"auto", "light", "dark", "amoled", "dynamic"};
    static final String[] NAMES = {"Automatico", "Chiaro", "Scuro", "Amoled", "Dinamico"};
    final int bg, card, text, muted, label, line, edge, glass, sel, track, accent, onAccent, ok, okSoft;
    final boolean light;
    final float radius = 28; // dp, angoli delle schede

    private Look(boolean light, long... c) {
        this.light = light;
        bg = (int) c[0]; card = (int) c[1]; text = (int) c[2]; muted = (int) c[3]; label = (int) c[4]; line = (int) c[5]; edge = (int) c[6]; glass = (int) c[7]; sel = (int) c[8]; track = (int) c[9]; accent = (int) c[10]; onAccent = (int) c[11]; ok = (int) c[12]; okSoft = (int) c[13];
    }

    static String id(Context c) { String t = Weather.prefs(c).getString("theme", "auto"); for (String s : IDS) if (s.equals(t)) return t; return "auto"; }

    static Look of(Context c) {
        boolean night = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        switch (id(c)) {
            case "amoled": return new Look(false, 0xff000000, 0xff000000, 0xfffafaff, 0xff9b9ba4, 0xffd2d2d9, 0xff222227, 0x26ffffff, 0xf0000000, 0x21ffffff, 0xff26262c, 0xff3e91ff, 0xffffffff, 0xff3ddc84, 0x2b3ddc84);
            case "dynamic": // senza colori di sistema (prima di Android 12) resta chiaro o scuro, come Automatico
                DynamicColors.Result r = DynamicColors.forDevice(Build.VERSION.SDK_INT, (g, t) -> c.getResources().getColor(SYSTEM_COLORS[g][t], c.getTheme()), night);
                if (r != null) return new Look(!night, r.bg, r.card, r.text, r.muted, r.label, r.line, r.edge, r.glass, r.sel, r.track, r.accent, 0xffffffff, night ? 0xff3ddc84 : 0xff179a58, night ? 0x2b3ddc84 : 0x24179a58);
                break;
            case "dark": night = true; break;
            case "light": night = false; break;
            default:
        }
        return night
            ? new Look(false, 0xff000000, 0xff17171a, 0xfffafaff, 0xff9b9ba4, 0xffd2d2d9, 0xff29292e, 0x0fffffff, 0xed242429, 0x21ffffff, 0xff2d2d33, 0xff3e91ff, 0xffffffff, 0xff3ddc84, 0x2b3ddc84)
            : new Look(true, 0xfff2f2f4, 0xfffcfcfe, 0xff0b0b0d, 0xff6b6b74, 0xff33333a, 0xffe9e9ed, 0xe6ffffff, 0xebfafafd, 0x12000000, 0xffe3e3e8, 0xff0a6cff, 0xffffffff, 0xff179a58, 0x24179a58);
    }
    /** Cambia quando cambia un colore: serve per accorgersi, tornando nell'app, che la tavolozza di Android non è più la stessa. */
    int signature() { return java.util.Arrays.hashCode(new int[]{bg, card, text, muted, label, line, edge, glass, sel, track, accent}); }

    // Toni 0, 10, 50, 100, 200, 300, 400, 500, 600, 700, 800, 900, 1000 di ogni gruppo (stesso ordine di DynamicColors).
    private static final int[][] SYSTEM_COLORS = {
            {android.R.color.system_accent1_0, android.R.color.system_accent1_10, android.R.color.system_accent1_50,
                    android.R.color.system_accent1_100, android.R.color.system_accent1_200, android.R.color.system_accent1_300,
                    android.R.color.system_accent1_400, android.R.color.system_accent1_500, android.R.color.system_accent1_600,
                    android.R.color.system_accent1_700, android.R.color.system_accent1_800, android.R.color.system_accent1_900,
                    android.R.color.system_accent1_1000},
            {android.R.color.system_accent2_0, android.R.color.system_accent2_10, android.R.color.system_accent2_50,
                    android.R.color.system_accent2_100, android.R.color.system_accent2_200, android.R.color.system_accent2_300,
                    android.R.color.system_accent2_400, android.R.color.system_accent2_500, android.R.color.system_accent2_600,
                    android.R.color.system_accent2_700, android.R.color.system_accent2_800, android.R.color.system_accent2_900,
                    android.R.color.system_accent2_1000},
            {android.R.color.system_neutral1_0, android.R.color.system_neutral1_10, android.R.color.system_neutral1_50,
                    android.R.color.system_neutral1_100, android.R.color.system_neutral1_200, android.R.color.system_neutral1_300,
                    android.R.color.system_neutral1_400, android.R.color.system_neutral1_500, android.R.color.system_neutral1_600,
                    android.R.color.system_neutral1_700, android.R.color.system_neutral1_800, android.R.color.system_neutral1_900,
                    android.R.color.system_neutral1_1000},
            {android.R.color.system_neutral2_0, android.R.color.system_neutral2_10, android.R.color.system_neutral2_50,
                    android.R.color.system_neutral2_100, android.R.color.system_neutral2_200, android.R.color.system_neutral2_300,
                    android.R.color.system_neutral2_400, android.R.color.system_neutral2_500, android.R.color.system_neutral2_600,
                    android.R.color.system_neutral2_700, android.R.color.system_neutral2_800, android.R.color.system_neutral2_900,
                    android.R.color.system_neutral2_1000},
    };
}
