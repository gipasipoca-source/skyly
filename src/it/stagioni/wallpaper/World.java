package it.stagioni.wallpaper;

import android.content.Context;
import java.util.Calendar;

/** Traduce "adesso, qui" nello stato della scena. Le scelte di prova (null = reale) servono solo all'anteprima. */
final class World {
    Integer tryDay, tryCode; Double tryElev;

    static int seasonDay(long now, double lat) { // nell'emisfero sud le stagioni sono sfasate di sei mesi
        Calendar k = Calendar.getInstance(); k.setTimeInMillis(now); int d = k.get(Calendar.DAY_OF_YEAR);
        return lat >= 0 ? Math.min(d, 365) : (d + 181) % 365 + 1;
    }

    /** Lo sfondo scelto: vale sia per l'anteprima sia per lo sfondo vero. */
    static int kind(Context c) { int k = Weather.prefs(c).getInt("scene", 0); return k >= 0 && k < Land.NAMES.length ? k : 0; }
    static void setKind(Context c, int k) { Weather.prefs(c).edit().putInt("scene", k).apply(); }

    /** Fotogrammi al secondo: 30 o 60, a scelta. */
    static int fps(Context c) { int f = Weather.prefs(c).getInt("fps", 30); return f == 60 || f == 120 ? f : 30; }
    static void setFps(Context c, int f) { Weather.prefs(c).edit().putInt("fps", f).apply(); }
    /** Con il risparmio energetico lo sfondo scende a 10, a meno che non si sia scelto di tenere i fotogrammi. */
    static boolean keepFps(Context c) { return Weather.prefs(c).getBoolean("fpsSaver", false); }
    static void setKeepFps(Context c, boolean k) { Weather.prefs(c).edit().putBoolean("fpsSaver", k).apply(); }
    static int target(int fps, boolean saver, boolean keep) { return saver && !keep ? 10 : fps; }

    /** Colori che Android può usare per la sua tavolozza: cambiano solo con lo sfondo scelto e, dove conta, con la stagione. */
    static int[] palette(int kind, int day) {
        int s = day >= 75 && day < 150 ? 0 : day >= 150 && day < 265 ? 1 : day >= 265 && day < 335 ? 2 : 3; // primavera, estate, autunno, inverno
        switch (kind) {
            case Land.MARE: return new int[]{0xff2583ab, 0xffd9775a, 0xffe6d2a4};
            case Land.CITTA: return new int[]{0xffc9744f, 0xff6d8f82, 0xffe6b980};
            case Land.LAGO: return new int[]{0xff2f7f8a, 0xffb4603f, 0xff6b9440};
            case Land.SPAZIO: return new int[]{0xff2f62c8, 0xffffb45c, 0xff1d8f6a};
            case Land.COLLINE: return new int[]{new int[]{0xff7fae45, 0xff5f9134, 0xffc8692c, 0xff8a6a4c}[s], 0xffb4603f, 0xff3c5a35};
            case Land.GIAPPONE: return new int[]{new int[]{0xffe58fb1, 0xff4d8a38, 0xffc6402c, 0xff66789a}[s], 0xffc8402f, 0xff66789a};
            case Land.VILLAGGIO: return new int[]{s == 3 ? 0xff5f82b5 : 0xff4f8a45, 0xff8a5a38, 0xff28503a};
            case Land.DESERTO: return new int[]{0xffd9924c, 0xffa8523a, 0xff4f7a38};
            case Land.CASCATA: return new int[]{new int[]{0xff6fae44, 0xff3f7f6a, 0xffd8812c, 0xff6a8bb0}[s], 0xff2f7f8a, 0xff8a5d3c};
            case Land.DRAGHI: return new int[]{0xff6a55b8, 0xff3f8f9a, 0xffe8bf4a};
            default: return new int[]{new int[]{0xffe79ab6, 0xff4d8a38, 0xffd8812c, 0xff6a8bb0}[s], 0xffb0563c, 0xff6d8088};
        }
    }

    /** Colori da dichiarare ad Android: le tinte dello sfondo, ma scure. Orologio e scritte della schermata di blocco si regolano su queste e diventano chiari; con le tinte medie il sistema li faceva scuri. La tavolozza guarda la tinta e non cambia. */
    static int[] colors(int kind, int day) {
        int[] k = palette(kind, day); float[] q = new float[3];
        for (int i = 0; i < k.length; i++) { android.graphics.Color.colorToHSV(k[i], q); q[1] = Math.min(1, q[1] * 1.3f); q[2] = .30f - .06f * i; k[i] = android.graphics.Color.HSVToColor(q); }
        return k;
    }
    static android.app.WallpaperColors wallpaperColors(int kind, int day) {
        int[] k = colors(kind, day);
        if (android.os.Build.VERSION.SDK_INT >= 31) return new android.app.WallpaperColors(android.graphics.Color.valueOf(k[0]), android.graphics.Color.valueOf(k[1]), android.graphics.Color.valueOf(k[2]), android.app.WallpaperColors.HINT_SUPPORTS_DARK_THEME);
        android.graphics.Bitmap m = android.graphics.Bitmap.createBitmap(20, 20, android.graphics.Bitmap.Config.ARGB_8888); // prima di Android 12 il segnale "sfondo scuro" lo ricava solo il sistema, da un'immagine
        for (int y = 0; y < 20; y++) for (int x = 0; x < 20; x++) m.setPixel(x, y, y < 11 ? k[0] : y < 16 ? k[1] : k[2]);
        return android.app.WallpaperColors.fromBitmap(m);
    }

    /** Il tesoro dello scrigno di Draghi resta anche quando lo sfondo riparte. */
    private static int saved = -1;
    private static synchronized void treasure(Context c) { if (saved < 0) { saved = Weather.prefs(c).getInt("hoard", 0); Scene.hoard += saved; } if (Scene.hoard != saved) { saved = Scene.hoard; Weather.prefs(c).edit().putInt("hoard", saved).apply(); } }
    /** Ogni giorno alle 14, ora del telefono, il drago sfida il re folletto. Vince uno a caso e il suo volto resta sugli stendardi fino alle 14 del giorno dopo. */
    static final long HOUR = 3600_000L, DAY = 24 * HOUR;
    private static long since14(long now) { return Math.floorMod(now + java.util.TimeZone.getDefault().getOffset(now) - 14 * HOUR, DAY); }
    static long duelDay(long now) { return Math.floorDiv(now + java.util.TimeZone.getDefault().getOffset(now) - 14 * HOUR, DAY); }
    static boolean drakeWins(long day, long salt) { long n = day * 0x9E3779B97F4A7C15L ^ salt; n = (n ^ (n >>> 30)) * 0xBF58476D1CE4E5B9L; n = (n ^ (n >>> 27)) * 0x94D049BB133111EBL; return ((n ^ (n >>> 31)) & 1) == 0; }
    /** Se alle 14 lo schermo è spento, la sfida si vede alla prima accensione entro le 15; dopo, resta solo il risultato. */
    static synchronized void duel(Context c, Scene s, long now) {
        android.content.SharedPreferences p = Weather.prefs(c); long d = duelDay(now); boolean hour = since14(now) < HOUR;
        if (!p.contains("duelSalt")) p.edit().putLong("duelSalt", new java.util.Random().nextLong()).putLong("duelSince", hour ? d - 1 : d).apply(); // il primo giorno gli stendardi sono ancora quelli del re
        long salt = p.getLong("duelSalt", 0), first = p.getLong("duelSince", d), done = p.getLong("duelDone", -1); if (Scene.fought > done) { done = Scene.fought; p.edit().putLong("duelDone", done).apply(); }
        boolean due = hour && d > first && done < d; long shown = due ? d - 1 : d; s.flagDrake = shown > first && drakeWins(shown, salt); if (s.trial) return;
        s.wanted = due && !s.duel; s.duelDay = d; if (!s.duel) s.duelWin = drakeWins(d, salt);
    }
    void apply(Context c, Scene s) { treasure(c);
        long now = System.currentTimeMillis(); duel(c, s, now); Weather.Place p = Weather.placeOrGuess(c);
        Astro a = Astro.at(now, p.lat, p.lon);
        if (tryElev != null) { boolean night = tryElev < -10; a.sunElev = tryElev; a.sunX = tryElev < 5 ? .18 : .35; a.moonElev = night ? 38 : -20; a.moonX = .3; a.moonPhase = .4; }
        Sky k = tryCode == null ? Weather.current(c, now) : Sky.fromCode(tryCode);
        if (tryCode != null) { k.temp = k.snow > 0 ? -2 : 12; k.ground = k.snow > 0 ? .75f : 0; k.wind = k.storm ? .8f : .25f; }
        int day = tryDay != null ? tryDay : seasonDay(now, p.lat);
        if (tryDay != null) a.subLat = 23.44 * Math.sin((day - 80) / 365.0 * 2 * Math.PI) * (p.lat < 0 ? -1 : 1);
        if (tryElev != null) a.subLon = p.lon + (tryElev < -10 ? -150 : tryElev < 5 ? -84 : -28);
        Space.View v = new Space.View(); v.lat = p.lat; v.lon = p.lon; v.day = day; v.subLat = a.subLat; v.subLon = a.subLon; v.sky = k; Space.res = c.getApplicationContext().getResources();
        s.space = v; s.kind = kind(c); s.astro = a; s.sky = k; s.day = tryDay != null ? tryDay : seasonDay(now, p.lat);
    }
}
