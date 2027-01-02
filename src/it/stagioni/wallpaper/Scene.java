package it.stagioni.wallpaper;

import android.graphics.*;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Compone ogni fotogramma. draw() va chiamato sempre dallo stesso thread. */
final class Scene {
    // obiettivi impostati da fuori
    volatile Sky sky = new Sky();
    volatile Astro astro = new Astro();
    volatile int day = 1, kind = Land.VALLE;
    volatile float offset = .5f;
    volatile Space.View space = new Space.View();

    /** Schermata di blocco: il cielo dietro l'orologio, che è chiaro, si scurisce quanto basta per leggerlo. */
    volatile boolean locked; private float shade;
    /** Quando lo sfondo ricompare il velo c'è già, senza dissolvenza. */
    boolean ready() { return land != null && land.kind == kind && fade >= 1; }
    void calmSky(boolean on) { locked = on; shade = on ? 1 : 0; }

    private int w, h; private float U;
    private Land land, old; private volatile Land pending; private volatile boolean building; private float fade = 1;
    private ExecutorService pool;
    private boolean closed;
    private final boolean sync; // nei test il paesaggio si costruisce subito
    private boolean first = true;

    private float hz0 = .5f, cloud, rain, snow, fog, wind, elev, moonEl; // valori ammorbiditi
    double t, windRun; private double lastFlash = -99, nextFlash = 5; private int boltSeed;
    private static volatile Bitmap[] puffs; // uguali per tutti, calcolate una volta fuori dal thread di disegno
    private static synchronized void makePuffs() { if (puffs == null) { Bitmap[] b = new Bitmap[4]; for (int i = 0; i < 4; i++) b[i] = puff(i); puffs = b; } }
    private Bitmap flake;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final RectF rf = new RectF();
    private final Matrix mx = new Matrix();
    private final float[][] rnd = new float[260][6];
    /** Figure pronte, tinte dal pennello: goccia, alone e cerchio nell'acqua. Linee e sfumature disegnate a mano una per una rallentavano la pioggia. */
    private static final Bitmap DROP = mask(8, 64, 0), GLOW = mask(128, 128, 1), RING = mask(64, 64, 2);
    private CloudLayer layer; private float step = .033f;
    private static Bitmap mask(int w, int h, int k) {
        byte[] a = new byte[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) { float u = (x + .5f) / w * 2 - 1, v = (y + .5f) / h * 2 - 1, d = (float) Math.sqrt(u * u + v * v), f;
            if (k == 0) f = (1 - Land.smooth(.25f, 1, Math.abs(u))) * Land.smooth(-1, -.2f, v) * (1 - Land.smooth(.86f, 1, v));
            else if (k == 1) f = d < .25f ? 1 - d / .25f * .62f : d < .58f ? .38f - (d - .25f) / .33f * .28f : Math.max(0, .1f - (d - .58f) / .42f * .1f);
            else f = Land.smooth(.68f, .84f, d) * (1 - Land.smooth(.84f, .98f, d));
            a[y * w + x] = (byte) Math.round(f * 255); }
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8); java.nio.ByteBuffer z = java.nio.ByteBuffer.allocate(b.getRowBytes() * h); for (int y = 0; y < h; y++) { z.position(y * b.getRowBytes()); z.put(a, y * w, w); } z.rewind(); b.copyPixelsFromBuffer(z); return b;
    }

    /** Pescatori e altri visitatori, in ogni sfondo che ne ha: a volte ci sono e a volte no. Si decide ogni ora, in modo diverso per ogni sfondo. */
    static boolean around(int kind, long ms) { long n = (ms / 3600000L) * 0x9E3779B97F4A7C15L + kind * 0xC2B2AE3D27D4EB4FL; n = (n ^ (n >>> 30)) * 0xBF58476D1CE4E5B9L; n = (n ^ (n >>> 27)) * 0x94D049BB133111EBL; n ^= n >>> 31; return (n >>> 1) % 100 < 55; }
    private float guest; volatile long clock; private float here = -1; private int hereKind = -1; // clock: ora fissa per le prove, 0 = quella vera
    /** Quanto si vede il visitatore: arriva e va via in dissolvenza, e con il temporale non c'è. */
    private float visitor(int kind, float dt) {
        float to = !sky.storm && around(kind, clock != 0 ? clock : System.currentTimeMillis()) ? 1 : 0; if (here < 0 || hereKind != kind) { here = to; hereKind = kind; } else here += Math.max(-dt / 3, Math.min(dt / 3, to - here)); return here;
    }

    Scene(boolean sync) {
        this.sync = sync;
        Random r = new Random(4); for (float[] a : rnd) for (int i = 0; i < a.length; i++) a[i] = r.nextFloat();
    }

    void close() { closed = true; if (pool != null) pool.shutdownNow(); if (layer != null) layer.close(); }

    private ExecutorService pool() { if (pool == null) pool = Executors.newSingleThreadExecutor(); return pool; }

    void resize(int w, int h) {
        if (w == this.w && h == this.h) return;
        this.w = w; this.h = h; U = Math.min(w, h * .6f); land = null; old = null; pending = null;
        if (puffs == null) { if (sync) makePuffs(); else pool().execute(Scene::makePuffs); }
        if (flake == null) {
            flake = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888); Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
            q.setShader(new RadialGradient(16, 16, 16, new int[]{-1, 0xe0ffffff, 0x00ffffff}, new float[]{0, .35f, 1}, Shader.TileMode.CLAMP)); new Canvas(flake).drawCircle(16, 16, 16, q);
        }
    }

    private static Bitmap puff(int seed) { // nuvola: luminosità nel colore, densità in alfa
        int W = 512, H = 256; int[] px = new int[W * H]; float[] d = new float[W * H];
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            float u = x / (float) W * 2 - 1, v = y / (float) H * 2 - 1;
            float base = v > .35f ? (v - .35f) * 2.6f : 0;
            float env = 1 - (float) Math.sqrt(u * u * 1.15f + v * v * 1.1f) - base;
            float n = Land.fbm(u * 2.6f + seed * 13.7f + 50, v * 1.5f + seed * 5.1f + 50, 6) - .47f;
            d[y * W + x] = env * 1.05f + n * 1.7f - .12f;
        }
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            float v = d[y * W + x], a = Land.smooth(0, .30f, v);
            // niente bordi netti ai margini della tela
            a *= Land.smooth(0, 26, Math.min(Math.min(x, W - 1 - x), Math.min(y, H - 1 - y)));
            int lx = Math.max(0, x - 15), ly = Math.max(0, y - 20);
            float l = .72f + (v - d[ly * W + lx]) * .55f + (.5f - y / (float) H) * .42f;
            int g = Land.clamp((int) (l * 255));
            px[y * W + x] = (int) (a * 255) << 24 | g << 16 | g << 8 | g;
        }
        return Bitmap.createBitmap(px, W, H, Bitmap.Config.ARGB_8888);
    }

    // --- tavolozza secondo l'altezza del sole
    private static final float[] EL = {-18, -9, -4, 0, 5, 14, 40};
    private static final int[][] PAL = { // alto, centro, orizzonte, luce sul paesaggio
        {0x060b1f, 0x0e1838, 0x1d2b50, 0x3e4d78}, {0x101c45, 0x26346a, 0x57507f, 0x4a5480}, {0x22376f, 0x6a5b90, 0xe08a76, 0x7d759c},
        {0x34559a, 0xb7859c, 0xffa968, 0xd29c8c}, {0x3f78c0, 0xa6b9d0, 0xffd29a, 0xffdcb4}, {0x3c86d4, 0x86bdea, 0xdcebf0, 0xfff5e4}, {0x2c79d2, 0x72b3ec, 0xc9e6f7, 0xffffff}};
    private int pal(int k) {
        if (elev <= EL[0]) return 0xff000000 | PAL[0][k];
        for (int i = 1; i < EL.length; i++) if (elev < EL[i]) return Land.lerpColor(PAL[i - 1][k], PAL[i][k], (elev - EL[i - 1]) / (EL[i] - EL[i - 1]));
        return 0xff000000 | PAL[EL.length - 1][k];
    }
    private static int alpha(int c, float a) { return c & 0xffffff | Land.clamp((int) (a * 255)) << 24; }

    private ColorFilter light(int light, int haze, float hz) { // colore*luce*(1-f) + foschia*f
        float k = (1 - hz) / 255f;
        return new ColorMatrixColorFilter(new float[]{
            Color.red(light) * k, 0, 0, 0, Color.red(haze) * hz, 0, Color.green(light) * k, 0, 0, Color.green(haze) * hz,
            0, 0, Color.blue(light) * k, 0, Color.blue(haze) * hz, 0, 0, 0, 1, 0});
    }
    private ColorFilter ramp(int dark, int bright) {
        float r = Color.red(dark), g = Color.green(dark), b = Color.blue(dark);
        return new ColorMatrixColorFilter(new float[]{(Color.red(bright) - r) / 255, 0, 0, 0, r, 0, (Color.green(bright) - g) / 255, 0, 0, g, 0, 0, (Color.blue(bright) - b) / 255, 0, b, 0, 0, 0, 1, 0});
    }

    private static Land make(int kd, int w, int h, int d, int step, Space.View v) { return kd == Land.SPAZIO ? new Land(v, w, h) : new Land(kd, w, h, d, step); }

    private void ensureLand(float dt) {
        Sky s = sky; int step = Math.round(s.ground * 4), d = day, kd = kind; final Space.View v = space;
        Land got = pending;
        if (got != null) { pending = null; if (got.w == w && got.h == h) { old = land; land = got; fade = old == null || (old.kind == Land.SPAZIO) != (got.kind == Land.SPAZIO) ? 1 : 0; if (fade >= 1) old = null; } }
        if (!building && (land == null || land.kind != kd || (kd == Land.SPAZIO ? !land.key.equals(v.key()) : land.day != d || land.snowStep != step))) {
            final int fw = w, fh = h;
            if (sync) { land = make(kd, fw, fh, d, step, v); return; }
            building = true;
            pool().execute(() -> { try { pending = make(kd, fw, fh, d, step, v); } catch (OutOfMemoryError e) { pending = null; } finally { building = false; } });
        }
        if (fade < 1) { fade = Math.min(1, fade + dt / 2.5f); if (fade >= 1) old = null; }
    }

    void draw(Canvas c, float dt) {
        if (w == 0 || closed) return; float a9 = duel && !sky.storm && land != null && land.kind == Land.DRAGHI ? quake(bout()) : 0;
        if (a9 < .01f) { paint(c, dt); return; } float z = 1 + .022f * a9; c.save(); c.translate(w * .010f * a9 * (float) Math.sin(t * 61), w * .010f * a9 * (float) Math.sin(t * 73 + 1)); c.scale(z, z, w / 2f, h / 2f); paint(c, dt); c.restore(); // i colpi forti fanno tremare tutto
    }
    private void paint(Canvas c, float dt) {
        dt = Math.min(dt, .2f); t += dt; step += (Math.min(dt, .034f) - step) * .1f;
        Sky s = sky; Astro a = astro; float k = first ? 1 : 1 - (float) Math.exp(-dt / 1.6f); first = false;
        cloud += (s.cloud - cloud) * k; rain += (s.rain - rain) * k; snow += (s.snow - snow) * k; fog += (s.fog - fog) * k; wind += (s.wind - wind) * k;
        elev += ((float) a.sunElev - elev) * k; moonEl += ((float) a.moonElev - moonEl) * k;
        windRun += dt * (.25 + wind);
        shade += Math.max(-dt / .35f, Math.min(dt / .35f, (locked ? 1 : 0) - shade));
        ensureLand(dt); if (land != null && land.kind == Land.DRAGHI) challenge(dt, s.storm); guest = land == null ? 0 : visitor(land.kind, dt); if (land != null) hz0 += (Land.horizon(land.kind) - hz0) * (land.kind == Land.VALLE && hz0 == .5f ? 0 : t < .3 ? 1 : k);

        if (land == null ? kind == Land.SPAZIO : land.kind == Land.SPAZIO) { orbit(c, s, a); return; }
        float dayl = Land.smooth(-8, 8, elev), gloom = Land.smooth(.45f, 1, cloud) * (.72f + .28f * Math.max(rain, s.storm ? 1 : 0));
        int gt = Land.lerpColor(0x0c1222, s.storm ? 0x56606f : 0x7e8b9b, dayl), gb = Land.lerpColor(0x1c2436, s.storm ? 0x8e979f : 0xc0c8cf, dayl);
        int top = Land.lerpColor(pal(0), gt, gloom), mid = Land.lerpColor(pal(1), Land.lerpColor(gt, gb, .5f), gloom), hor = Land.lerpColor(pal(2), gb, gloom * .92f);
        if (land != null && land.kind == Land.DRAGHI) { float m = dayl * (1 - gloom) * .5f + .16f * (1 - dayl); top = Land.lerpColor(top, dayl > .5f ? 0x4a52d0 : 0x1a1450, m); mid = Land.lerpColor(mid, dayl > .5f ? 0xa98fe6 : 0x3a2a78, m); hor = Land.lerpColor(hor, dayl > .5f ? 0xffc4dc : 0x6a4a90, m); } // cielo da fiaba
        if (fog > 0) { int fc = Land.lerpColor(0x1b2334, 0xc6cdd2, dayl); top = Land.lerpColor(top, fc, fog * .6f); mid = Land.lerpColor(mid, fc, fog * .8f); hor = Land.lerpColor(hor, fc, fog * .9f); }
        int li = Land.lerpColor(pal(3), Land.mul(Land.lerpColor(0x2f3a56, 0xd3dae4, dayl), s.storm ? .74f : 1), gloom);
        float moonLight = Math.max(0, Land.smooth(0, 15, moonEl)) * (1 - dayl) * (1 - gloom) * (float) (1 - Math.cos(a.moonPhase * 2 * Math.PI)) / 2;
        li = Land.lerpColor(li, 0x7488b8, moonLight * .45f);
        float flash = flash(s, c);

        // cielo
        p.setAlpha(255); p.setShader(new LinearGradient(0, 0, 0, h * .68f, new int[]{top, mid, hor}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p); p.setShader(null);
        float px = -(offset - .5f) * w;
        float clear = 1 - Math.min(1, gloom + fog * .9f);
        if (elev < -3) stars(c, Land.smooth(-3, -13, elev) * clear, px * .02f);
        if (moonEl > -4) moon(c, a, clear * (1 - .55f * dayl), mid);
        if (elev > -8) sun(c, a, clear);
        if (cloud > .3f && w >= 700 && android.os.Build.VERSION.SDK_INT >= 29 && c.isHardwareAccelerated()) {
            if (layer == null) layer = new CloudLayer(); final int hc = hor, lc = li; layer.draw(c, w, Math.min(h, Math.round(h * .44f + U)), cloud > .75f ? 3 : 2, q -> clouds(q, dayl, hc, lc, px * .05f, s.storm));
        } else clouds(c, dayl, hor, li, px * .05f, s.storm);
        if (flash > 0) { p.setColor(alpha(0xdfe6ff, flash * .38f)); c.drawRect(0, 0, w, h * .8f, p); bolt(c, flash); li = Land.lerpColor(li, 0xe6ecff, flash * .6f); }

        if (elev > 2 && rain + snow < .1f && fog < .3f && !s.storm) birds(c, alpha(Land.lerpColor(hor, 0x26303c, .75f), .8f * Land.smooth(2, 8, elev)));

        if (land == null) return;
        if (old != null) { landscape(c, old, 1, li, hor, mid, px, dayl, s, a, clear); landscape(c, land, fade, li, hor, mid, px, dayl, s, a, clear); }
        else landscape(c, land, 1, li, hor, mid, px, dayl, s, a, clear);
        falling(c, li);
        if (rain > .02f) rain(c, dayl); if (snow > .02f) snow(c, dayl);
        if (shade > 0) veil(c, Land.lerpColor(Land.lerpColor(top, mid, .55f), Land.lerpColor(Land.lerpColor(0x222a3f, gloom > .5f ? 0xd2d9e0 : 0xffffff, dayl), 0xffc4a0, .8f * Land.smooth(-9, -1, elev) * (1 - Land.smooth(4, 14, elev)) * (1 - gloom)), .6f * Math.min(1, cloud * 1.6f)));
    }

    /** Quanto nero serve perché un azzurro chiaro, il colore che Android dà spesso all'orologio, abbia contrasto 4 a 1 sul colore k. */
    static float veilAlpha(int k) {
        double lum = .2126 * lin(Color.red(k)) + .7152 * lin(Color.green(k)) + .0722 * lin(Color.blue(k)), max = (.77 + .05) / 4 - .05;
        return lum <= max ? 0 : (float) Math.min(.58, 1 - Math.pow(max / lum, 1 / 2.2));
    }
    private static double lin(int v) { return Math.pow(v / 255.0, 2.2); }
    private void veil(Canvas c, int k) {
        float a = veilAlpha(k) * shade; if (a < .01f) return; p.setAlpha(255);
        p.setShader(new LinearGradient(0, 0, 0, h * .52f, new int[]{alpha(0x060d1c, a), alpha(0x060d1c, a), alpha(0x060d1c, a * .45f), 0x00060d1c}, new float[]{0, .55f, .80f, 1}, Shader.TileMode.CLAMP)); c.drawRect(0, 0, w, h * .52f, p); p.setShader(null);
    }

    private float flash(Sky s, Canvas c) { // un solo bagliore morbido, mai più di uno ogni 7 secondi
        if (s.storm && t > nextFlash) { lastFlash = t; boltSeed++; nextFlash = t + 7 + rnd[boltSeed % 260][0] * 12; }
        float d = (float) (t - lastFlash);
        return d < .08f ? d / .08f : d < .9f ? (float) Math.pow(1 - (d - .08f) / .82f, 2) : 0;
    }
    private void bolt(Canvas c, float f) {
        Random r = new Random(boltSeed * 77L); float x = w * (.15f + .7f * r.nextFloat()), y = h * .14f; Path q = new Path(); q.moveTo(x, y); Path side = new Path();
        while (y < h * .56f) { x += (r.nextFloat() - .5f) * U * .10f; y += U * (.02f + r.nextFloat() * .05f); q.lineTo(x, y);
            if (r.nextFloat() < .22f) { float sx = x, sy = y; side.moveTo(sx, sy); for (int i = 0; i < 4; i++) { sx += (r.nextFloat() - .3f) * U * .07f; sy += U * .03f; side.lineTo(sx, sy); } } }
        p.setStyle(Paint.Style.STROKE); p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(alpha(0xaebcff, f * .28f)); p.setStrokeWidth(U * .022f); c.drawPath(q, p);
        p.setColor(alpha(0xf4f6ff, f)); p.setStrokeWidth(U * .005f); c.drawPath(q, p); p.setStrokeWidth(U * .0022f); c.drawPath(side, p); p.setStyle(Paint.Style.FILL);
    }

    private void stars(Canvas c, float a, float px) {
        if (a <= .02f) return;
        for (int i = 0; i < 210; i++) {
            float[] r = rnd[i]; float tw = i % 4 == 0 ? .65f + .35f * (float) Math.sin(t * (.8 + r[3] * 2) + r[4] * 6) : 1, y = r[1] * h * .60f;
            p.setColor(alpha(r[5] < .3f ? 0xffe6c8 : 0xe4ecff, a * tw * (.25f + .75f * r[2] * r[2]) * (1 - y / (h * .72f))));
            c.drawCircle(((r[0] * 1.1f - .05f) * w + px), y, U * (.0011f + .0021f * r[2] * r[2] * r[2]), p);
        }
        double cyc = t % 47; if (cyc < .9) { // stella cadente
            int n = (int) (t / 47) % 200; float f = (float) cyc / .9f, x = w * (.2f + rnd[n][0] * .6f) + f * U * .35f, y = h * (.08f + rnd[n][1] * .2f) + f * U * .14f, l = U * .13f;
            p.setAlpha(255); p.setShader(new LinearGradient(x, y, x - l, y - l * .4f, alpha(0xffffff, a * (float) Math.sin(f * Math.PI)), 0x00ffffff, Shader.TileMode.CLAMP)); p.setStrokeWidth(U * .004f); c.drawLine(x, y, x - l, y - l * .4f, p); p.setShader(null);
        }
    }
    private float skyY(float el) { return h * (el < 0 ? hz0 - el * .010f : hz0 - (hz0 - .12f) * (1 - (float) Math.exp(-el / 25))); }

    private void glow(Canvas c, float x, float y, float r, int col, float a) {
        if (a <= .004f) return;
        if (r < U * .3f) { p.setShader(null); p.setColor(alpha(col, Math.min(1, a))); rf.set(x - r, y - r, x + r, y + r); c.drawBitmap(GLOW, null, rf, p); return; }
        p.setAlpha(255); p.setShader(new RadialGradient(x, y, r, new int[]{alpha(col, a), alpha(col, a * .38f), alpha(col, a * .1f), col & 0xffffff}, new float[]{0, .25f, .58f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(x - r, y - r, x + r, y + r, p); p.setShader(null);
    }
    private void sun(Canvas c, Astro a, float clear) {
        float x = (float) a.sunX * w, y = skyY(elev), low = 1 - Land.smooth(0, 16, elev);
        int col = Land.lerpColor(0xfff6da, 0xff9a4a, low);
        glow(c, x, y, U * (1.0f + .5f * low), col, (.42f + .28f * low) * clear * Land.smooth(-8, 1, elev));
        glow(c, x, y, U * .24f, 0xfff0cc, .75f * clear * Land.smooth(-2, 2, elev));
        p.setColor(alpha(Land.lerpColor(0xfffdf2, 0xffd9a0, low), Math.min(1, clear * 1.3f) * Land.smooth(-3, 0, elev))); c.drawCircle(x, y, U * .052f, p);
    }
    private void moon(Canvas c, Astro a, float al, int skyc) {
        moonAt(c, a, al * Land.smooth(-4, 3, moonEl), skyc, (float) a.moonX * w, skyY(moonEl), U * .044f);
    }
    private void moonAt(Canvas c, Astro a, float al, int skyc, float x, float y, float r) {
        if (al < .02f) return;
        float ill = (float) (1 - Math.cos(a.moonPhase * 2 * Math.PI)) / 2;
        glow(c, x, y, U * .36f, 0xbccdf5, .34f * al * ill);
        p.setColor(alpha(Land.lerpColor(skyc, 0x8a96b4, .16f), al * .8f)); c.drawCircle(x, y, r, p);
        // parte illuminata: semicerchio + terminatore ellittico
        boolean wax = a.moonPhase < .5; float e = (float) Math.cos(a.moonPhase * 2 * Math.PI) * r; // >0 falce, <0 gibbosa
        Path m = new Path(); rf.set(x - r, y - r, x + r, y + r); m.addArc(rf, -90, 180);
        rf.set(x - Math.abs(e), y - r, x + Math.abs(e), y + r); m.arcTo(rf, 90, e > 0 ? -180 : 180); m.close();
        c.save(); if (!wax) c.scale(-1, 1, x, y); c.rotate(18, x, y);
        p.setColor(alpha(0xf5f2e4, al)); c.drawPath(m, p); c.clipPath(m); p.setColor(alpha(0xc3c4c4, al * .55f));
        c.drawCircle(x + r * .3f, y - r * .3f, r * .28f, p); c.drawCircle(x + r * .52f, y + r * .15f, r * .2f, p); c.drawCircle(x - r * .25f, y + r * .25f, r * .3f, p); c.drawCircle(x - r * .3f, y - r * .45f, r * .17f, p); c.restore();
    }

    // --- spazio
    private void orbit(Canvas c, Sky s, Astro a) {
        p.setAlpha(255); p.setShader(new LinearGradient(0, 0, w * .4f, h, new int[]{0xff03040c, 0xff070b1f, 0xff0a1030}, null, Shader.TileMode.CLAMP)); c.drawRect(0, 0, w, h, p); p.setShader(null);
        float px = -(offset - .5f) * w;
        if (puffs != null) { // Via Lattea
            c.save(); c.rotate(-38, w * .5f, h * .28f); int[][] tone = {{0x2a2350, 0xb9a6e8}, {0x14284e, 0x8fb4ea}, {0x3a2040, 0xe0a8c8}};
            for (int i = 0; i < 7; i++) { p.setColorFilter(ramp(tone[i % 3][0], tone[i % 3][1])); p.setAlpha(18 + 6 * (i % 3)); float sz = Math.max(w, h * .5f) * (.75f + .3f * rnd[i][0]), x = w * .5f + (i - 3) * h * .13f - sz / 2 + px * .02f; rf.set(x, h * .28f - sz * .19f + rnd[i][1] * h * .03f, x + sz, h * .28f + sz * .19f + rnd[i][1] * h * .03f); c.drawBitmap(puffs[i % 4], null, rf, p); }
            p.setColorFilter(null); p.setAlpha(255); c.restore();
        }
        for (int i = 0; i < 520; i++) { float[] r = rnd[i % 260]; boolean two = i >= 260; float sx = two ? r[3] : r[0], sy = two ? r[4] : r[1], m = two ? r[5] * r[5] * .6f : r[2] * r[2]; float tw = i % 5 == 0 ? .6f + .4f * (float) Math.sin(t * (.7 + r[3] * 1.6) + r[4] * 6.28) : 1;
            if (i % 3 == 0) sy = .28f + (sx - .5f) * -.36f * w / (h * .46f) + (sy - .5f) * .16f; // più fitte lungo la Via Lattea
            p.setColor(alpha(r[5] < .2f ? 0xffd9b8 : r[5] > .8f ? 0xbcd2ff : 0xffffff, tw * (.38f + .62f * m))); c.drawCircle((sx * 1.1f - .05f) * w + px * .03f, sy * h * .9f, U * (.0013f + .0030f * m * m), p); }
        double cyc = t % 53; if (cyc < 1.1) { int n = (int) (t / 53) % 200; float f = (float) cyc / 1.1f, x = w * (.15f + rnd[n][0] * .5f) + f * U * .42f, y = h * (.05f + rnd[n][1] * .2f) + f * U * .20f, l = U * .15f; p.setShader(new LinearGradient(x, y, x - l, y - l * .47f, alpha(0xffffff, (float) Math.sin(f * Math.PI)), 0x00ffffff, Shader.TileMode.CLAMP)); p.setStrokeWidth(U * .004f); c.drawLine(x, y, x - l, y - l * .47f, p); p.setShader(null); }
        moonAt(c, a, 1, 0x060a1a, w * .78f + px * .05f, h * .155f, U * .062f);
        if (land == null) return;
        if (old != null && old.space != null) globe(c, old.space, 1, px, s); globe(c, land.space, old != null ? fade : 1, px, s);
        station(c, land.space, px);
    }
    private void globe(Canvas c, Space g, float al, float px, Sky s) {
        float dx = px * .08f; double[] u = g.sun; float len = (float) Math.sqrt(u[0] * u[0] + u[1] * u[1]);
        float dawn = Land.smooth(.30f, -.15f, (float) u[2]) * Land.smooth(-1, -.80f, (float) u[2]) * al; // il sole che spunta dal bordo
        float ex = g.cx + dx + (float) u[0] / Math.max(len, .01f) * g.R * 1.012f, ey = g.cy - (float) u[1] / Math.max(len, .01f) * g.R * 1.012f;
        if (dawn > .02f) { glow(c, ex, ey, U * .95f, 0x7fb4ff, .38f * dawn); glow(c, ex, ey, U * .42f, 0xffd9a0, .75f * dawn); }
        p.setAlpha(Land.clamp((int) (al * 255))); rf.set(dx, g.top, dx + g.earth.getWidth() * g.q, g.top + g.earth.getHeight() * g.q); float over = Math.abs(dx) / g.cx; c.save(); c.scale(1 + over, 1 + over, w * .5f, g.cy); c.drawBitmap(g.earth, null, rf, p); if (g.lights != null) c.drawBitmap(g.lights, dx, g.top, p);
        c.save(); c.rotate((float) Math.sin(t * .012) * 1.6f, g.cx + dx, g.cy); mx.setScale(g.q, g.q); mx.postTranslate(dx, g.top); g.veil.setLocalMatrix(mx); p.setShader(g.veil); c.drawRect(-w * .15f, g.top, w * 1.15f, rf.bottom + h * .06f, p); p.setShader(null); c.restore(); // il bordo delle nuvole si prolunga oltre lo schermo
        falls(c, g, g.locX + dx, al, s);
        c.restore(); if (dawn > .02f) { glow(c, ex, ey, U * .15f, 0xfff4dc, .95f * dawn); p.setColor(alpha(0xffffff, .75f * dawn)); rf.set(ex - U * .30f, ey - U * .0022f, ex + U * .30f, ey + U * .0022f); p.setShader(new RadialGradient(ex, ey, U * .30f, alpha(0xfff4dc, .8f * dawn), 0x00fff4dc, Shader.TileMode.CLAMP)); c.drawOval(rf, p); p.setShader(null); }
        p.setAlpha(255);
    }
    /** Pioggia, neve, nebbia e fulmini sopra il luogo scelto, visti dall'orbita. */
    private void falls(Canvas c, Space g, float x0, float al, Sky s) {
        float rx = g.R * .27f, ry = g.R * .20f, y0 = g.locY; p.setStrokeCap(Paint.Cap.ROUND);
        if (s.fog > 0 && puffs != null) { p.setColorFilter(ramp(0xaab4c4, 0xf4f6fa)); for (int i = 0; i < 4; i++) { float sz = g.R * (.42f + .10f * i), x = x0 - sz / 2 + (float) Math.sin(t * .10 + i * 1.7) * g.R * .05f, y = y0 + (i - 1.5f) * g.R * .055f; p.setAlpha(Land.clamp((int) (120 * s.fog * al))); rf.set(x, y - sz * .17f, x + sz, y + sz * .17f); c.drawBitmap(puffs[i], null, rf, p); } p.setColorFilter(null); }
        if (s.storm) for (int i = 0; i < 4; i++) { // il lampo accende la nube da dentro, a volte si vede la saetta
            double k = t / (1.5 + i * .73) + i * .37; int n = (int) k; float f = (float) (k - n), e = f < .04f ? f / .04f : (float) Math.pow(1 - f, 6); if (f > .10f && f < .15f) e = .95f; float[] r = rnd[(n * 7 + i * 41) % 260]; float x = x0 + (r[0] - .5f) * rx * 1.3f, y = y0 + (r[1] - .5f) * ry * 1.2f; if (e < .02f) continue;
            glow(c, x, y, U * (.16f + .12f * r[2]), 0x9fb4ff, .60f * e * al); glow(c, x, y, U * (.06f + .04f * r[2]), 0xf2f5ff, .95f * e * al);
            if (r[3] > .35f && e > .15f) { Path q = new Path(); float bx = x, by = y; q.moveTo(bx, by); for (int m = 0; m < 6; m++) { bx += (rnd[(n + m * 31 + i * 9) % 260][4] - .5f) * U * .042f; by += U * (.012f + .010f * r[4]); q.lineTo(bx, by); } p.setStyle(Paint.Style.STROKE); p.setStrokeJoin(Paint.Join.ROUND); p.setColor(alpha(0x9fb4ff, .45f * e * al)); p.setStrokeWidth(U * .010f); c.drawPath(q, p); p.setColor(alpha(0xffffff, e * al)); p.setStrokeWidth(U * .0032f); c.drawPath(q, p); p.setStyle(Paint.Style.FILL); }
        }
        if (s.rain > 0) { int n = (int) (110 + 150 * s.rain); float sl = .18f + .25f * wind, len = U * (.012f + .010f * s.rain); float wd = U * .0017f; c.save(); c.skew(-sl, 0);
            for (int i = 0; i < n; i++) { float[] r = rnd[i]; double ph = t * (.9 + .5 * r[2]) + r[3]; float f = (float) (ph % 1), a = r[0] * 6.283f, d = (float) Math.sqrt(r[1]), x = x0 + (float) Math.cos(a) * d * rx - f * U * .07f * sl, y = y0 + (float) Math.sin(a) * d * ry + (f - .4f) * U * .075f; p.setColor(alpha(0xcfe4ff, al * .85f * (float) Math.sin(f * Math.PI) * (1 - .45f * d))); x += sl * y; rf.set(x - wd, y - len, x + wd, y); c.drawBitmap(DROP, null, rf, p); } c.restore(); }
        if (s.snow > 0) { p.setColor(-1); int n = (int) (90 + 160 * s.snow); for (int i = 0; i < n; i++) { float[] r = rnd[i]; double ph = t * (.16 + .12 * r[2]) + r[3]; float f = (float) (ph % 1), a = r[0] * 6.283f, d = (float) Math.sqrt(r[1]), x = x0 + (float) Math.cos(a) * d * rx + (float) Math.sin(t * .8 + r[4] * 6) * U * .012f, y = y0 + (float) Math.sin(a) * d * ry + (f - .4f) * U * .11f, z = U * (.0028f + .0040f * r[5]); p.setAlpha(Land.clamp((int) (250 * al * Math.sin(f * Math.PI) * (1 - .4f * d)))); rf.set(x - z, y - z, x + z, y + z); c.drawBitmap(flake, null, rf, p); } }
        p.setAlpha(255);
    }
    /** Stazione spaziale: attraversa lo schermo in un paio di minuti. */
    private void station(Canvas c, Space g, float px) {
        double f = (t / 130 + .30) % 1; float x = (float) (-.25 + 1.5 * f) * w + px * .12f, y = g.cy - g.R * 1.0f - h * .035f + (float) Math.pow(f - .5, 2) * h * .16f, s = U * .085f; c.save(); c.translate(x, y); c.rotate(-14 + (float) (f - .5) * 26);
        p.setStyle(Paint.Style.FILL); p.setColor(0xffb9c0ca); c.drawRect(-s, -s * .022f, s, s * .022f, p);
        for (int i = 0; i < 4; i++) { float a = (new float[]{-.96f, -.66f, .66f, .96f})[i] * s; for (int k = -1; k <= 1; k += 2) { float y0 = k < 0 ? -s * .50f : s * .05f, y1 = k < 0 ? -s * .05f : s * .50f; p.setColor(0xffb9853a); c.drawRect(a - s * .10f, y0, a + s * .10f, y1, p); p.setColor(0xffe2b25c); c.drawRect(a - s * .10f, y0, a - s * .012f, y1, p); p.setColor(0xff6b4a20); p.setStrokeWidth(Math.max(1, s * .010f)); for (int m = 1; m < 5; m++) c.drawLine(a - s * .10f, y0 + (y1 - y0) * m / 5, a + s * .10f, y0 + (y1 - y0) * m / 5, p); } }
        p.setColor(0xffe9edf2); rf.set(-s * .34f, -s * .075f, s * .34f, s * .075f); c.drawRoundRect(rf, s * .07f, s * .07f, p); p.setColor(0xffaab3bf); c.drawRect(-s * .34f, s * .015f, s * .34f, s * .06f, p); p.setColor(0xffdfe4ea); rf.set(-s * .07f, -s * .30f, s * .07f, s * .30f); c.drawRoundRect(rf, s * .06f, s * .06f, p); p.setColor(0xffc7ced6); c.drawRect(s * .015f, -s * .27f, s * .07f, s * .27f, p);
        c.restore(); float b = (float) Math.pow(Math.max(0, Math.sin(t * 2.4)), 12); glow(c, x, y, U * .030f, 0xff6a5a, .8f * b);
    }

    private void clouds(Canvas c, float dayl, int hor, int li, float px, boolean storm) {
        if (cloud < .03f || puffs == null) return;
        float sunset = Land.smooth(-9, -1, elev) * (1 - Land.smooth(4, 14, elev)) * (1 - Land.smooth(.6f, 1, cloud));
        int hi = Land.lerpColor(Land.lerpColor(0x3a4668, 0xffffff, dayl), 0xffc4a0, sunset * .8f), lo = Land.lerpColor(Land.lerpColor(0x131b33, 0x93a5bd, dayl), 0x8d6a92, sunset * .8f);
        float dk = Land.smooth(.6f, 1, cloud) * (.35f + .4f * rain + (storm ? .25f : 0)); hi = Land.lerpColor(hi, Land.lerpColor(0x222a3f, 0xa3adb8, dayl), dk); lo = Land.lerpColor(lo, Land.lerpColor(0x0d1322, 0x4c5868, dayl), dk);
        p.setColorFilter(ramp(lo, hi));
        int n = 22; float want = 1 + cloud * (n - 1);
        for (int i = 0; i < n; i++) {
            float vis = Math.min(1, want - i); if (vis <= 0) break;
            float[] r = rnd[i + 30]; float size = U * (.42f + .55f * r[2]) * (.75f + cloud * 1.15f), hh = size * (.40f + .12f * r[3]);
            float span = w + size * 1.2f, x = (float) ((r[0] + i * .618f + windRun * (.004 + .006 * r[4])) % 1) * span - size * 1.1f;
            float y = h * (.02f + .40f * ((i * .382f + r[1] * .2f) % 1)) - hh * .3f;
            p.setAlpha(Land.clamp((int) (255 * vis * (.86f + .12f * cloud) * (1 - fog * .6f))));
            rf.set(x + px, y, x + px + size, y + hh); c.drawBitmap(puffs[i % 4], null, rf, p);
        }
        p.setColorFilter(null); p.setAlpha(255);
    }

    private void birds(Canvas c, int col) {
        double cyc = t % 38; if (cyc > 24) return; float f = (float) cyc / 24, bx = -U * .3f + f * (w + U * .6f), by = h * (.30f + .05f * (float) Math.sin(t / 38 * 2.1)) - f * h * .05f;
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(U * .0032f); p.setColor(col); p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 7; i++) { int side = i % 2 == 0 ? 1 : -1, rk = (i + 1) / 2; float x = bx - rk * U * .040f, y = by + side * rk * U * .022f, s = U * .013f, fl = (float) Math.sin(t * 7 + i * .9f) * s * .7f;
            Path q = new Path(); q.moveTo(x - s, y - fl); q.quadTo(x - s * .4f, y - s * .25f, x, y); q.quadTo(x + s * .4f, y - s * .25f, x + s, y - fl); c.drawPath(q, p); }
        p.setStyle(Paint.Style.FILL);
    }

    private void landscape(Canvas c, Land l, float alpha, int li, int hor, int mid, float px, float dayl, Sky s, Astro a, float clear) {
        int al = Land.clamp((int) (alpha * 255)); float x0 = -(l.lw - w) / 2f, wet = Math.max(rain, snow) * .16f;
        float[] hz = {.50f, .30f, .11f, 0}, par = {.03f, .055f, .10f, .17f};
        float night = 1 - Land.smooth(-7, 1, elev), dim = Math.max(night, Land.smooth(.8f, 1.6f, cloud + rain) * .8f);
        for (int i = 0; i < 4; i++) {
            float f = Math.min(.97f, hz[i] + wet * (1 - i * .28f) + fog * (.46f - i * .07f) * (i == 0 ? 1 : 1.05f)), x = x0 + px * par[i];
            p.setColorFilter(light(li, hor, f)); p.setAlpha(al);
            rf.set(x, l.top[i], x + l.lw, l.top[i] + l.layer[i].getHeight() * (l.lw / (float) l.layer[i].getWidth())); c.drawBitmap(l.layer[i], null, rf, p); if (i == 2 && l.flags != null && flag > .004f) { p.setAlpha((int) (al * flag)); for (int k = 0; k < 2; k++) { rf.set(l.flags[k] + x, l.flags[2], l.flags[k] + x + l.flag.getWidth(), l.flags[2] + l.flag.getHeight()); c.drawBitmap(l.flag, null, rf, p); } p.setAlpha(al); } p.setColorFilter(null);
            if (dim > .05f) for (float[] q : l.lights) if (q[4] == i) { // finestre e lampioni si accendono un po' alla volta
                float on = Land.smooth(q[6] * .55f, q[6] * .55f + .3f, dim) * alpha; if (on < .02f || q[6] > 1) continue;
                boolean far = i == 1 && q[5] == 0; p.setColor(alpha(far ? 0xe8b878 : 0xffc766, on * (far ? .7f : 1))); c.drawRect(q[0] + x, q[1], q[2] + x, q[3], p);
                if (q[5] > 0) glow(c, (q[0] + q[2]) / 2 + x, (q[1] + q[3]) / 2, q[5], 0xffb050, .42f * on);
            }
            float sm = Land.smooth(15, 8, s.temp) * (1 - .5f * wind);
            if (i == 2 && sm > 0 && l.smoke != null) for (int k = 0; k < 9; k++) { float f2 = (float) ((t * .10 + k / 9.0) % 1), ss = l.smoke[2]; p.setColor(alpha(Land.lerpColor(li, 0xffffff, .35f), .30f * sm * alpha * (1 - f2) * Math.min(1, f2 * 6)));
                c.drawCircle(l.smoke[0] + x + f2 * ss * (.35f + wind * 1.6f) + (float) Math.sin(t * .7 + f2 * 5) * ss * .08f * f2, l.smoke[1] - ss * f2 * 1.5f, ss * (.05f + .20f * f2), p); }
            if (i == 2 && l.beaconY > 0 && night > .05f) beacon(c, l.beaconX + x, l.beaconY, night * alpha);
            if (i == 2 && l.falls != null) cascade(c, l, alpha, li, hor, x);
            if (i == 2 && l.fire != null) { if (elev > -7 && !s.storm) caravan(c, l, alpha, li, hor, x); if (dim > .05f && rain < .3f) campfire(c, l.fire[0] + x, l.fire[1], dim * alpha * (1 - rain * 3.3f)); }
            if (i == 3 && l.kind == Land.CASCATA && guest > .01f && l == land) angler(c, l, alpha * guest, li, hor, x, x0 + px * par[2], dim, dayl);
            if (l.isles != null) { if (i == 0) isles(c, l, alpha, li, hor, px, dim, s); if (i == 2) portal(c, l, alpha, x, dim); if (i == 2 && duel && !s.storm) gate(c, l, alpha, li, hor, px * .08f, x, dim); if (i == 2) flock(c, alpha, li, hor, px * .08f, s.storm); if (i == 2) loot(c, alpha, li, hor, px * .08f, dim, s.storm); if ((i == 1 || i == 2) && !s.storm) dragon(c, alpha, li, hor, px * .08f, i == 2); if (i == 2 && duel && !s.storm) fight(c, l, alpha, li, hor, px * .08f, x, dim); double cy = cyc(); if (i == 2 && orb && !s.storm && passing(cy)) heist(c, alpha, li, hor, px * .08f, dim, cy - FLY, cy, LOOT[drawn % 2 * 2 + 1]); if (i == 3) { gems(c, l, alpha, li, x, dim); chest(c, l, alpha, li, hor, x, dim, s.storm); } }
            if (i == 1 && l.kind == Land.MARE && !s.storm && wind < .9f && fog < .5f) boat(c, alpha, li, l.waterY + h * .052f, dayl);
            if (i == l.waterAfter) water(c, l, alpha, li, hor, mid, x0, px, par, hz, wet, a, clear, dayl);
            if (fog > .02f && i < 3 && puffs != null) mist(c, i, hor, alpha);
        }
        // albero: tronco quasi fermo, chioma che ondeggia
        float x = x0 + px * par[3] + l.treeX, bw = l.trunk.getWidth(), bh = l.trunk.getHeight(), base = l.treeY + l.treeS * .04f;
        ColorFilter lf = light(li, hor, fog * .16f + wet * .2f);
        float amp = .004f + .022f * wind, s1 = (float) (Math.sin(t * (.9 + 0)) + .5 * Math.sin(t * 1.73)) * amp, s2 = (float) (Math.sin(t * 1.0 + .8) + .5 * Math.sin(t * 2.3 + 1)) * amp;
        p.setColorFilter(lf); p.setAlpha(al);
        if (l.leavesBack != null) sway(c, l.leavesBack, x, base, bw, bh, s2 * 1.25f);
        sway(c, l.trunk, x, base, bw, bh, s1);
        if (l.leavesFront != null) sway(c, l.leavesFront, x, base, bw, bh, s1 * 1.3f + s2 * .3f);
        p.setColorFilter(null); p.setAlpha(255);
        if (l.xmas != null && (l.day >= 342 || l.day <= 6)) { int[] cs = {0xffd070, 0xff6a50, 0x74d8ff, 0x8df08a, 0xffa0d8}; float on = (.45f + .55f * dim) * alpha; // lucine dall'8 dicembre all'Epifania
            for (int i = 0; i < l.xmas.length; i++) { float[] q = l.xmas[i]; float tw = .55f + .45f * (float) Math.sin(t * (1.1 + q[2]) + q[2] * 40), lx = x + (q[0] - s1 * q[1]) * l.treeS, ly = l.treeY + q[1] * l.treeS; int cl = cs[i % 5]; glow(c, lx, ly, l.treeS * .050f, cl, .75f * tw * on * (.25f + .75f * dim)); p.setColor(alpha(Land.lerpColor(cl, 0xffffff, .45f), on * (.6f + .4f * tw))); c.drawCircle(lx, ly, l.treeS * .0075f, p); }
            float ly = l.treeY - l.treeS * 1.045f, lx = x + s1 * l.treeS * 1.045f, q = l.treeS * .034f; glow(c, lx, ly, q * 4.5f, 0xffd070, .7f * dim * alpha); Path st = new Path(); for (int k = 0; k < 10; k++) { double an = Math.PI * k / 5 - Math.PI / 2; float rr = k % 2 == 0 ? q : q * .45f, sx = lx + (float) Math.cos(an) * rr, sy = ly + (float) Math.sin(an) * rr; if (k == 0) st.moveTo(sx, sy); else st.lineTo(sx, sy); } st.close(); p.setColor(alpha(0xffd86a, alpha)); c.drawPath(st, p); }
    }
    /** L'acqua che cade: scie che accelerano verso il basso; più piena con la pioggia, quasi ferma col gelo. */
    private void cascade(Canvas c, Land l, float al, int li, int hor, float x0) {
        float[] q = l.falls; float ice = Land.smooth(-2, -9, sky.temp), full = (1 + .22f * rain) * (1 - .35f * ice); int hi = Land.lerpColor(Land.lerpColor(li, 0xffffff, .22f), hor, .08f + fog * .3f), lo = Land.lerpColor(tint(0xff86a8ba, li), hor, .10f + fog * .3f);
        float hh = q[2] - q[1]; c.save(); c.clipRect(x0 + q[0] - q[3] * 1.6f, q[1], x0 + q[0] + q[3] * 1.6f, q[2] + U * .006f);
        for (int i = 0; i < 190; i++) { float[] r = rnd[(i * 3 + 57) % 260]; int k = i < 44 ? 0 : i < 104 ? 1 : 2; float top = k == 0 ? 0 : k == 1 ? Falls.S1 : Falls.S2, bot = k == 0 ? Falls.S1 : k == 1 ? Falls.S2 : 1; double ph = t * (.75 + .5 * r[2]) * (1 - .75 * ice) + r[1] + i * .137; int n = (int) ph; float f = (float) (ph - n), g = f * (.45f + .55f * f), u = (((r[0] + n * .618f) % 1) * 2 - 1) * .80f, len = (bot - top) * hh * (.22f + .34f * f) * (.7f + .6f * r[4]), v = top + (bot - top) * g, x = x0 + q[0] + (Falls.mid(v) + u * Falls.half(v) * full) * U, y = q[1] + hh * v + len * .5f, wd = U * (.0013f + .0027f * r[5]);
            p.setColor(alpha(i % 4 == 0 ? lo : hi, al * (i % 4 == 0 ? .40f : .66f) * Math.min(1, f * 5) * (1 - .35f * u * u))); rf.set(x - wd, y - len, x + wd, y); c.drawBitmap(DROP, null, rf, p); } c.restore();
        for (int i = 0; i < 34; i++) { float[] r = rnd[i + 200]; float f = (float) ((t * (.32 + .2 * r[1]) + r[2]) % 1), v = i % 4 == 0 ? Falls.S1 + .01f : i % 4 == 1 ? Falls.S2 + .01f : 1, s = U * (.012f + .030f * f) * full * (v == 1 ? 1.6f : 1), x = x0 + q[0] + (Falls.mid(v) + (r[0] * 2 - 1) * Falls.half(v) * 1.15f) * U + (r[3] - .5f) * U * .05f * f, y = q[1] + hh * v - U * (.004f + .038f * f * (.4f + r[4])); glow(c, x, y, s * 1.5f, hi & 0xffffff, al * .50f * (1 - f) * Math.min(1, f * 5) * (1 - .7f * ice)); }
        if (puffs != null) { p.setColorFilter(ramp(Land.lerpColor(hi, hor, .5f), hi)); for (int i = 0; i < 4; i++) { float f = (float) ((t * .045 + i / 4.0) % 1), sz = q[3] * (2.2f + 1.6f * f), x = x0 + q[0] + (rnd[i][0] - .5f) * q[3] * 1.2f + f * wind * U * .15f, y = q[2] - U * (.012f + .085f * f); p.setAlpha(Land.clamp((int) (150 * al * Math.sin(f * Math.PI) * (1 - .8f * ice)))); rf.set(x - sz / 2, y - sz * .17f, x + sz / 2, y + sz * .17f); c.drawBitmap(puffs[i], null, rf, p); } p.setColorFilter(null); p.setAlpha(255); } // vapore
    }
    /** Schiuma e cerchi dove la cascata entra nel laghetto, vapore e, col sole, l'arcobaleno. */
    private void foam(Canvas c, Land l, float al, int li, int hor, float x0, float clear) {
        float[] q = l.falls; float cx = x0 + q[0], y0 = q[2], ice = Land.smooth(-2, -9, sky.temp); int hi = Land.lerpColor(Land.lerpColor(li, 0xffffff, .22f), hor, .10f); p.setStyle(Paint.Style.STROKE);
        for (int k = 0; k < 6; k++) { float f = (float) ((t * .16 + k / 6.0) % 1), a = q[3] * (1.0f + 2.4f * f), b = U * (.008f + .085f * f); p.setStrokeWidth(U * (.0045f - .0025f * f)); p.setColor(alpha(hi, al * .50f * (1 - f) * Math.min(1, f * 6) * (1 - .8f * ice))); rf.set(cx - a, y0 - b, cx + a, y0 + b); c.drawArc(rf, 8 + 20 * rnd[k][0], 144 - 30 * rnd[k][1], false, p); } p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 46; i++) { float[] r = rnd[i + 120]; float f = (float) ((t * (.10 + .08 * r[1]) + r[2]) % 1), sx = (r[0] * 2 - 1) * q[3] * (1.15f + 1.1f * f), y = y0 + U * (.003f + .095f * f * f + .012f * r[4]), z = U * (.006f + .014f * r[3]) * (1 - .4f * f); p.setColor(alpha(hi, al * .75f * (1 - f) * (1 - .8f * ice))); rf.set(cx + sx - z * 1.7f, y - z * .28f, cx + sx + z * 1.7f, y + z * .28f); c.drawOval(rf, p); }
        float sun = Land.smooth(6, 14, elev) * clear * (1 - Math.min(1, (rain + snow) * 2)) * (1 - ice) * al; if (sun < .05f) return;
        int[] col = {0xff5a50, 0xffa040, 0xffe860, 0x70d870, 0x58a8ff, 0xa070e8}; p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(U * .0075f); float R = U * .215f, ax = cx + U * .07f, ay = y0 + U * .012f;
        for (int k = 0; k < 6; k++) { float z = R - k * U * .0068f; p.setShader(new LinearGradient(0, ay - R, 0, ay, alpha(col[k], .16f * sun), alpha(col[k], .42f * sun), Shader.TileMode.CLAMP)); rf.set(ax - z, ay - z, ax + z, ay + z); c.drawArc(rf, 192, 156, false, p); } p.setShader(null); p.setStyle(Paint.Style.FILL);
    }
    /** Pescatore seduto su un masso della riva; con la pioggia apre l'ombrellone, di notte accende la lanterna. */
    private void angler(Canvas c, Land l, float al, int li, int hor, float x0, float xw, float dim, float dayl) {
        float s = U * .17f, x = x0 + l.lw * Falls.SEAT, y = l.ridge(3, Falls.SEAT) * h + U * .040f; boolean cold = sky.temp < 12; float br = (float) Math.sin(t * 1.1) * s * .006f, lamp = dim * al; p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); Path q = new Path();
        int trouser = fc(0xff3c4c66, li, hor, al), coat = fc(cold ? 0xff3f6b52 : 0xffc9574a, li, hor, al), coatD = fc(cold ? 0xff335843 : 0xffa9463b, li, hor, al), skin = fc(0xffe6b48f, li, hor, al), boot = fc(0xff4a3526, li, hor, al);
        float hx = x - s * .02f, hy = y - s * .27f; // bacino, sul masso
        float um = Math.min(1, rain * 6); if (um > .02f) { float ux = x - s * .22f, uy = y - s * 1.50f; p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(s * .026f); p.setColor(fc(0xff6a5a48, li, hor, al * um)); c.drawLine(ux - s * .10f, y, ux, uy + s * .05f, p); p.setStyle(Paint.Style.FILL);
            for (int k = 0; k < 5; k++) { float a = -1 + k * .4f, b = a + .4f; q.reset(); q.moveTo(ux, uy - s * .20f); q.quadTo(ux + a * s * .52f, uy - s * .17f, ux + a * s * .68f, uy + s * .10f); q.quadTo(ux + (a + b) / 2 * s * .68f, uy + s * .05f, ux + b * s * .68f, uy + s * .10f); q.quadTo(ux + b * s * .52f, uy - s * .17f, ux, uy - s * .20f); q.close(); p.setColor(fc(k % 2 == 0 ? 0xff3f7a5a : 0xffe9e2cf, li, hor, al * um)); c.drawPath(q, p); } }
        // gambe: una distesa, una piegata
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(s * .105f); p.setColor(fc(0xff334158, li, hor, al)); q.reset(); q.moveTo(hx, hy); q.lineTo(x + s * .30f, y - s * .24f); q.lineTo(x + s * .42f, y - s * .01f); c.drawPath(q, p); p.setColor(boot); p.setStrokeWidth(s * .085f); c.drawLine(x + s * .42f, y + s * .005f, x + s * .50f, y + s * .010f, p);
        p.setStrokeWidth(s * .115f); p.setColor(trouser); q.reset(); q.moveTo(hx, hy + s * .01f); q.lineTo(x + s * .24f, y - s * .33f); q.lineTo(x + s * .25f, y - s * .02f); c.drawPath(q, p); p.setColor(boot); p.setStrokeWidth(s * .090f); c.drawLine(x + s * .25f, y + s * .015f, x + s * .34f, y + s * .020f, p);
        // busto un po' chino, testa, cappello
        p.setStyle(Paint.Style.FILL); q.reset(); q.moveTo(hx - s * .125f, hy + s * .06f); q.cubicTo(hx - s * .17f, hy - s * .18f, hx - s * .11f, hy - s * .38f + br, hx + s * .03f, hy - s * .43f + br); q.cubicTo(hx + s * .13f, hy - s * .40f + br, hx + s * .14f, hy - s * .18f, hx + s * .11f, hy + s * .06f); q.close(); p.setColor(coat); c.drawPath(q, p);
        float kx = hx + s * .065f, ky = hy - s * .535f + br; p.setColor(skin); c.drawRect(kx - s * .045f, ky, kx + s * .025f, ky + s * .13f, p); c.drawCircle(kx, ky, s * .092f, p); c.drawCircle(kx + s * .088f, ky + s * .012f, s * .020f, p); p.setColor(fc(0xff5b4030, li, hor, al)); rf.set(kx - s * .096f, ky - s * .085f, kx + s * .01f, ky + s * .055f); c.drawArc(rf, 100, 175, true, p);
        if (cold) { p.setColor(fc(0xffc4423a, li, hor, al)); rf.set(kx - s * .102f, ky - s * .125f, kx + s * .098f, ky + s * .065f); c.drawArc(rf, 180, 180, true, p); p.setColor(fc(0xfff0e8da, li, hor, al)); rf.set(kx - s * .106f, ky - s * .050f, kx + s * .102f, ky - s * .012f); c.drawRoundRect(rf, s * .02f, s * .02f, p); c.drawCircle(kx, ky - s * .135f, s * .030f, p); p.setColor(fc(0xffc4423a, li, hor, al)); rf.set(kx - s * .075f, ky + s * .070f, kx + s * .065f, ky + s * .125f); c.drawRoundRect(rf, s * .025f, s * .025f, p); }
        else { p.setColor(fc(0xffe3c77e, li, hor, al)); rf.set(kx - s * .185f, ky - s * .070f, kx + s * .195f, ky - s * .025f); c.drawOval(rf, p); rf.set(kx - s * .088f, ky - s * .155f, kx + s * .088f, ky + s * .045f); c.drawArc(rf, 180, 180, true, p); p.setColor(fc(0xff8a5a38, li, hor, al)); c.drawRect(kx - s * .088f, ky - s * .070f, kx + s * .088f, ky - s * .048f, p); }
        // canna, braccio, lenza, galleggiante
        double bite = t % 23; float pull = bite > 20 && bite < 21.6 ? (float) Math.sin((bite - 20) / 1.6 * Math.PI) : 0, mx = hx + s * .36f, my = hy - s * .15f - pull * s * .05f, tx = x + s * 1.30f, ty = y - s * (1.00f + .10f * pull) + (float) Math.sin(t * .8) * s * .012f, fx = xw + l.lw * Falls.SEAT + s * 1.58f, fy = l.ridge(3, Falls.SEAT + .17f) * h - U * .060f + (float) Math.sin(t * 1.9) * s * .007f + pull * s * .035f;
        p.setStyle(Paint.Style.STROKE); p.setColor(fc(0xff6b4a2c, li, hor, al)); p.setStrokeWidth(s * .030f); q.reset(); q.moveTo(mx - s * .15f, my + s * .09f); q.quadTo(x + s * .85f, y - s * .86f, tx, ty); c.drawPath(q, p); p.setStrokeWidth(Math.max(1, s * .007f)); p.setColor(alpha(Land.lerpColor(tint(0xffeef2f4, li), hor, .2f), al * .8f)); q.reset(); q.moveTo(tx, ty); q.quadTo((tx + fx) / 2 - s * .04f, (ty + fy) / 2 + s * .10f * (1 - pull), fx, fy - s * .03f); c.drawPath(q, p);
        p.setColor(coatD); p.setStrokeWidth(s * .090f); q.reset(); q.moveTo(hx + s * .025f, hy - s * .33f + br); q.lineTo(hx + s * .15f, hy - s * .13f); q.lineTo(mx - s * .03f, my + s * .01f); c.drawPath(q, p); p.setStyle(Paint.Style.FILL); p.setColor(skin); c.drawCircle(mx, my, s * .042f, p);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(s * .010f); for (int k = 0; k < 2; k++) { float f = (float) ((t * .28 + k * .5) % 1), r = s * (.03f + (.16f + .12f * pull) * f); p.setColor(alpha(Land.lerpColor(hor, 0xffffff, .3f * dayl), al * .55f * (1 - f))); rf.set(fx - r, fy - r * .28f, fx + r, fy + r * .28f); c.drawOval(rf, p); } p.setStyle(Paint.Style.FILL); p.setColor(alpha(tint(0xffe2503c, li), al)); c.drawCircle(fx, fy - s * .010f, s * .024f, p); p.setColor(alpha(tint(0xffffffff, li), al)); c.drawCircle(fx, fy - s * .030f, s * .013f, p);
        // secchio e lanterna a terra
        float ex = x - s * .62f; p.setColor(fc(0xff5f7f92, li, hor, al)); q.reset(); q.moveTo(ex - s * .11f, y - s * .20f); q.lineTo(ex + s * .11f, y - s * .20f); q.lineTo(ex + s * .085f, y + s * .02f); q.lineTo(ex - s * .085f, y + s * .02f); q.close(); c.drawPath(q, p); p.setColor(fc(0xff86a6b8, li, hor, al)); rf.set(ex - s * .11f, y - s * .225f, ex + s * .11f, y - s * .175f); c.drawOval(rf, p); p.setColor(fc(0xff35505e, li, hor, al)); rf.set(ex - s * .09f, y - s * .215f, ex + s * .09f, y - s * .185f); c.drawOval(rf, p);
        float gx = x + s * .74f, gy = y + s * .05f; p.setColor(fc(0xff33302c, li, hor, al)); c.drawRect(gx - s * .055f, gy - s * .025f, gx + s * .055f, gy, p); c.drawRect(gx - s * .050f, gy - s * .175f, gx + s * .050f, gy - s * .150f, p); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(s * .012f); rf.set(gx - s * .045f, gy - s * .245f, gx + s * .045f, gy - s * .12f); c.drawArc(rf, 180, 180, false, p); p.setStyle(Paint.Style.FILL); p.setColor(fc(0xffd8d2b8, li, hor, al)); c.drawRect(gx - s * .038f, gy - s * .150f, gx + s * .038f, gy - s * .025f, p);
        if (lamp > .03f) { float fl = .93f + .07f * (float) Math.sin(t * 5.3) * (float) Math.sin(t * 3.1); glow(c, gx, gy - s * .09f, s * 1.15f, 0xffb050, .48f * lamp * fl); glow(c, gx, gy - s * .09f, s * .20f, 0xffe0a0, .85f * lamp * fl); p.setColor(alpha(0xfff0c0, lamp)); c.drawCircle(gx, gy - s * .088f, s * .030f, p); }
    }
    /** Isole sospese: salgono e scendono piano, ognuna col suo passo. */
    private void isles(Canvas c, Land l, float al, int li, int hor, float px, float dim, Sky s) {
        float[][] q = {{.20f, .405f, .045f}, {.83f, .375f, .035f}, {.53f, .440f, .025f}};
        for (int k = 2; k >= 0; k--) { Bitmap b = l.isles[k]; float x = w * q[k][0] + px * q[k][2], y = h * q[k][1] + (float) Math.sin(t * (.34 + .07 * k) + k * 2.1) * U * .016f, bw = b.getWidth(), bh = b.getHeight(); p.setColorFilter(light(li, hor, Math.min(.95f, (k == 2 ? .34f : .20f) + fog * .5f + Math.max(rain, snow) * .12f))); p.setAlpha(Land.clamp((int) (255 * al))); c.drawBitmap(b, x - bw / 2, y - bh / 2, p); p.setColorFilter(null);
            if (k == 1 && dim > .05f) { float z = bw / 1.1f, wx = x + z * .015f, wy = y - bh / 2 + z * .525f; p.setColor(alpha(0xffc766, dim * al)); c.drawRect(wx - z * .020f, wy - z * .055f, wx + z * .020f, wy + z * .020f, p); glow(c, wx, wy, z * .26f, 0xffb050, .5f * dim * al); } }
        p.setAlpha(255);
    }
    /** Portale: dentro l'arco di pietra si vede il cielo di un altro mondo, con la luce dell'ora: azzurro tenue di giorno, caldo al tramonto, blu scuro con le stelle di notte. */
    private int hour(int day, int dusk, int night) { float n = 1 - Land.smooth(-11, -2, elev), d = 1 - Land.smooth(3, 13, elev); return Land.lerpColor(Land.lerpColor(day, dusk, d), night, n); }
    private void portal(Canvas c, Land l, float al, float x0, float dim) {
        float s = l.portal[2], x = l.portal[0] + x0, y = l.portal[1] - s * .50f, a = s * .298f, b = s * .478f, pu = .88f + .12f * (float) Math.sin(t * 1.6); c.save(); Path e = Dragons.opening(x, l.portal[1], s, .008f); rf.set(x - a * 1.1f, y - b * 1.1f, x + a * 1.1f, y + b * 1.1f); c.clipPath(e);
        p.setAlpha(255); p.setStyle(Paint.Style.FILL); float top = y - b, low = l.portal[1]; p.setShader(new LinearGradient(0, top, 0, low, new int[]{alpha(hour(0x3f86c4, 0x5a5490, 0x0c1638), al), alpha(hour(0x6fabd6, 0xb8708c, 0x172a5c), al), alpha(hour(0xa9cde2, 0xe8a070, 0x28457e), al), alpha(hour(0x95c0da, 0xd88a62, 0x203a6c), al)}, new float[]{0, .48f, .80f, 1}, Shader.TileMode.CLAMP)); c.drawRect(x - a * 1.2f, top - s * .05f, x + a * 1.2f, low, p); p.setShader(null);
        float nt = 1 - Land.smooth(-11, -2, elev); if (nt > .02f) for (int k = 0; k < 16; k++) { float[] r = rnd[k + 27]; float tw = .55f + .45f * (float) Math.sin(t * (.8 + r[0]) + k * 2.1); glow(c, x + a * 1.9f * (r[1] - .5f), top + s * (.05f + .58f * r[2]), s * (.014f + .012f * r[3]), 0xe8f0ff, .9f * tw * nt * al); } // stelle
        glow(c, x + a * .38f, y - b * .30f, s * .22f * pu, hour(0xfffbe8, 0xffd9a0, 0xc8d8ff), (.50f - .15f * nt) * al); // il cielo di un altro mondo: sole, nuvole che passano, monti lontani
        for (int k = 0; k < 4; k++) { float z = s * (.075f + .020f * (k % 3)), cx = x - a * 1.9f + (float) ((k * .31 + t * (.010 + .004 * k)) % 1) * a * 3.8f, cy = top + s * (.25f + .135f * k); for (int m = 0; m < 2; m++) { p.setColor(alpha(m == 0 ? hour(0xa6c4d8, 0xb87888, 0x1f3262) : hour(0xdbe7ee, 0xf0b898, 0x2e4680), al * (1 - .35f * nt))); for (int q = -2; q <= 2; q++) { float r = z * (1 - .22f * Math.abs(q)) * (q == 1 ? 1.12f : 1) * (m == 0 ? 1 : .86f); c.drawCircle(cx + q * z * .78f, cy - r * .55f - m * z * .10f, r, p); } } }
        for (int k = 0; k < 2; k++) { Path q = new Path(); q.moveTo(x - a * 1.2f, low); for (int m = 0; m <= 24; m++) { float f = m / 24f; q.lineTo(x + a * 1.2f * (f * 2 - 1), low - s * ((k == 0 ? .17f : .085f) + (k == 0 ? .055f : .030f) * (float) Math.sin(f * (k == 0 ? 11 : 7) + k * 2 + .6))); } q.lineTo(x + a * 1.2f, low); q.close(); p.setColor(alpha(k == 0 ? hour(0x74a5c8, 0xa0668a, 0x14264e) : hour(0x5288b2, 0x744c7a, 0x0d1a3a), al)); c.drawPath(q, p); }
        float sh = (float) ((t * .11) % 1) * 2.6f - 1.3f; for (int k = 0; k < 2; k++) { float u = x + a * (sh + k * .30f), z = a * (k == 0 ? .16f : .06f); Path q = new Path(); q.moveTo(u + s * .16f, top - s * .05f); q.lineTo(u + s * .16f + z, top - s * .05f); q.lineTo(u - s * .16f + z, low); q.lineTo(u - s * .16f, low); q.close(); p.setColor(alpha(0xffffff, (.12f - .06f * nt) * al)); c.drawPath(q, p); } c.restore(); // riflesso magico che attraversa il varco
        glow(c, x, y, s * .95f, hour(0x6cb8e8, 0xffb080, 0x4a70c8), (.10f + .06f * dim) * al * pu);
        for (int i = 0; i < 12; i++) { float[] r = rnd[i + 15]; float f = (float) ((t * (.14 + .12 * r[0]) + r[1]) % 1); double an = r[2] * 6.28 + f * 2; float d = .6f + .7f * f; glow(c, x + (float) Math.cos(an) * a * 1.3f * d, y + (float) Math.sin(an) * b * d - s * .15f * f, s * .030f, 0xd8f4ff, al * (float) Math.sin(f * Math.PI) * .9f); }
        jewel(c, l, al, x0);
    }
    /** Quanto brilla la gemma del portale, da 0 a 1. Di notte si accende piano e si spegne ancora più piano, a intervalli sempre diversi; di giorno un luccichio breve e raro. */
    static float shine(double t, boolean night) {
        double slot = night ? 18 : 31; long n = (long) Math.floor(t / slot); java.util.Random r = new java.util.Random(n * 7919 + (night ? 17 : 91)); r.nextInt(); double a = r.nextDouble(), b = r.nextDouble(), d = r.nextDouble(); if (night ? d < .22 : d < .15) return 0;
        double len = night ? 4.2 + 2.6 * b : 1.1, u = (t - n * slot - a * (slot - len)) / len; if (u <= 0 || u >= 1) return 0; return (float) (u < .38 ? Land.smooth(0, .38f, (float) u) : 1 - Land.smooth(.38f, 1, (float) u)) * (night ? .70f + .30f * (float) d : 1);
    }
    private void jewel(Canvas c, Land l, float al, float x0) {
        float night = 1 - Land.smooth(-7, 1, elev), g = shine(t, true) * night * al, q = shine(t, false) * (1 - night) * al, s = l.portal[2], x = l.portal[0] + x0, base = l.portal[1], y = base - s * 1.105f; if (g < .01f && q < .01f) return; p.setShader(null); p.setStyle(Paint.Style.FILL);
        if (g >= .01f) { glow(c, x, y, s * .95f, 0x35d8dc, .55f * g); for (int i = 0; i < 15; i++) { float e = (i - 7) / 7f; float[] m = Dragons.gate(x, base, s, .5f + .27f * e, .088f); glow(c, m[0], m[1], s * .17f, 0x6af0f0, .50f * g * (1 - .85f * Math.abs(e))); } // la luce sfiora la cornice
            facet(c, 0xff5fe6ee, g, x, y - s * .135f, x + s * .070f, y - s * .005f, x, y + s * .135f, x - s * .070f, y - s * .005f); facet(c, 0xffe6ffff, g, x, y - s * .135f, x, y + s * .005f, x - s * .070f, y - s * .005f); glow(c, x, y, s * .30f, 0xb8ffff, .95f * g); glow(c, x, y, s * .11f, 0xffffff, g); }
        float k = Math.max(q, Land.smooth(.55f, 1, g) * .8f), z = s * (.16f + .10f * g) * k, sx = x - s * .022f, sy = y - s * .045f; if (k > .03f) { glow(c, sx, sy, z * .9f, 0xffffff, .85f * k); p.setColor(alpha(0xffffff, k)); float n = s * .008f; facet(c, 0xffffffff, k, sx - z, sy, sx, sy - n, sx + z, sy, sx, sy + n); facet(c, 0xffffffff, k, sx, sy - z, sx + n, sy, sx, sy + z, sx - n, sy); } // stellina
    }
    /** Gemme che ruotano appena sopra l'erba, con un riflesso ogni tanto. */
    private void gems(Canvas c, Land l, float al, int li, float x0, float dim) {
        int lt = Land.lerpColor(li, 0xffffff, .25f + .25f * dim);
        for (int k = 0; k < l.gems.length; k++) gem(c, l.gems[k], k, al, lt, x0, dim);
    }
    private void gem(Canvas c, float[] q, int k, float al, int lt, float x0, float dim) {
        int[] col = {0xe23b4e, 0x35b85a, 0x9a4fe0, 0xf2b92e, 0x3a8cf0}; { float s = q[2], x = q[0] + x0, y = q[1] - s * (1.25f + .16f * (float) Math.sin(t * 1.5 + k * 1.3)), turn = (float) Math.sin(t * .9 + k * .8) * .5f; int g = tint(0xff000000 | col[k % 5], lt); glow(c, x, y, s * 2.3f, col[k % 5], (.14f + .30f * dim) * al); float a = s * .62f, m = turn * a; // facce: sinistra chiara, centro, destra scura, corona sopra
            facet(c, Land.lerpColor(g, 0xffffff, .30f), al, x - a, y - s * .28f, x - a * .42f + m * .5f, y - s * .28f, x, y + s * .95f); facet(c, g, al, x - a * .42f + m * .5f, y - s * .28f, x + a * .42f + m * .5f, y - s * .28f, x, y + s * .95f); facet(c, Land.mul(g, .62f), al, x + a * .42f + m * .5f, y - s * .28f, x + a, y - s * .28f, x, y + s * .95f);
            facet(c, Land.lerpColor(g, 0xffffff, .55f), al, x - a, y - s * .28f, x - a * .55f, y - s * .72f, x + m * .3f, y - s * .72f, x - a * .42f + m * .5f, y - s * .28f); facet(c, Land.lerpColor(g, 0xffffff, .32f), al, x + m * .3f, y - s * .72f, x + a * .55f, y - s * .72f, x + a * .42f + m * .5f, y - s * .28f, x - a * .42f + m * .5f, y - s * .28f); facet(c, Land.mul(g, .85f), al, x + a * .55f, y - s * .72f, x + a, y - s * .28f, x + a * .42f + m * .5f, y - s * .28f);
            float sp = (float) Math.pow(Math.max(0, Math.sin(t * 1.1 + k * 2.4)), 14) * al; if (sp > .03f) { float z = s * .75f * sp, sx = x - a * .45f, sy = y - s * .42f; glow(c, sx, sy, z, 0xffffff, .8f * sp); p.setColor(alpha(0xffffff, sp)); c.drawRect(sx - z, sy - s * .018f, sx + z, sy + s * .018f, p); c.drawRect(sx - s * .018f, sy - z, sx + s * .018f, sy + z, p); } }
    }
    /** Gemme del prato: a ogni atterraggio il drago ne raccoglie due; ricompaiono quando è di nuovo in volo. {spostamento dal centro, altezza nello schermo} */
    private static final float[][] LOOT = {{.215f, .803f}, {-.150f, .806f}, {.165f, .788f}, {-.105f, .786f}};
    static final double JOIN = 3.6, FLY = (4 * Math.PI - 1.9) / .2 + 2 * JOIN, STAY = 32, GRAB1 = 6.5, DROP1 = 12.3, GRAB2 = 17.6, DROP2 = 22.9, CHASE = 4.6; // secondi di volo, a terra, quando prende le due gemme e le lascia nello scrigno; l'inseguimento del ladro sposta tutto più in là
    private double grab2() { return orb ? GRAB2 + CHASE : GRAB2; }
    private double drop2() { return orb ? DROP2 + CHASE : DROP2; }
    static double rare = .15, herd = .5; private int drawn = -1; boolean chase; private boolean orb; // circa un atterraggio su sette porta la sfera
    private static final float[][] IMP = {{5.5f, 9, .760f}, {6.2f, 9, .762f}, {10.3f, 0, 0}, {12.6f, 0, 0}, {15.3f, .305f, .777f}, {15.9f, .315f, .797f}, {19.6f, -.225f, .803f}, {20.1f, -.235f, .801f}, {21.1f, 9, .762f}, {21.7f, 9, .760f}}; // secondi dall'atterraggio, posto (0 = accanto alla sfera, 9 = nel portale)
    /** Sfera di smeraldo sfaccettata che gira, chiusa fra due anelli d'oro incrociati. */
    private void orb(Canvas c, float x, float y, float r, float al, float dim) {
        glow(c, x, y, r * (3.2f + .4f * (float) Math.sin(t * 2.3)), 0x58ff9a, (.42f + .28f * dim) * al); p.setAlpha(255); p.setStyle(Paint.Style.FILL); float g = r * .84f; double turn = t * .9; ring(c, x, y, r, al, turn, false);
        p.setColor(alpha(0x0f7a3a, al)); c.drawCircle(x, y, g * .97f, p); int n = 10, m = 6;
        for (int i = 0; i < m; i++) for (int k = 0; k < n; k++) { double sh = (i % 2) * .5; float[] v0 = ball(i, m, k + sh, n, turn), v1 = ball(i, m, k + 1 + sh, n, turn), v2 = ball(i + 1, m, k + 1 + sh, n, turn), v3 = ball(i + 1, m, k + sh, n, turn); face(c, x, y, g, al, v0, v1, v3); face(c, x, y, g, al, v1, v2, v3); }
        ring(c, x, y, r, al, turn, true); glow(c, x - r * .34f, y - r * .40f, r * .42f, 0xffffff, .75f * al);
    }
    private static float[] ball(int i, int m, double k, int n, double turn) { double la = Math.PI * i / m, lo = 2 * Math.PI * k / n + turn; float a = (float) (Math.sin(la) * Math.cos(lo)), b = (float) -Math.cos(la), d = (float) (Math.sin(la) * Math.sin(lo)); return new float[]{a * .94f - b * .34f, a * .34f + b * .94f, d}; } // asse un po' inclinato
    private void face(Canvas c, float x, float y, float r, float al, float[] a, float[] b, float[] d) {
        float ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2], vx = d[0] - a[0], vy = d[1] - a[1], vz = d[2] - a[2], nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx, l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz); if (l < 1e-5f) return; float o = nx * a[0] + ny * a[1] + nz * a[2] < 0 ? -1 / l : 1 / l; nx *= o; ny *= o; nz *= o; if (nz <= 0) return;
        float li = Math.max(0, -.48f * nx - .68f * ny + .555f * nz); int col = li < .55f ? Land.lerpColor(0xff0a5a2c, 0xff1fb455, li / .55f) : Land.lerpColor(0xff1fb455, 0xff9dffb8, (li - .55f) / .45f); facet(c, col, al, x + a[0] * r, y + a[1] * r, x + b[0] * r, y + b[1] * r, x + d[0] * r, y + d[1] * r);
    }
    /** Anelli: prima la metà dietro la sfera, poi quella davanti. */
    private void ring(Canvas c, float x, float y, float r, float al, double turn, boolean front) {
        for (int w = 0; w < 2; w++) for (int k = 0; k < 20; k++) { float[][] v = new float[4][]; float z = 0; for (int i = 0; i < 4; i++) { double an = 2 * Math.PI * (k + (i == 1 || i == 2 ? 1 : 0)) / 20; float e = i < 2 ? -.15f : .15f, a, b, d; if (w == 0) { a = (float) Math.cos(an); d = (float) Math.sin(an); b = e; } else { float m = (float) Math.cos(an); b = (float) Math.sin(an); a = m * (float) Math.cos(turn) - e * (float) Math.sin(turn); d = m * (float) Math.sin(turn) + e * (float) Math.cos(turn); } v[i] = new float[]{a * .94f - b * .34f, a * .34f + b * .94f, d}; z += d; }
            if (z > 0 != front) continue; float mx = (v[0][0] + v[2][0]) / 2, my = (v[0][1] + v[2][1]) / 2, mz = z / 4, li = front ? Math.max(0, -.48f * mx - .68f * my + .555f * mz) : .12f; int col = li < .5f ? Land.lerpColor(0xff8a5a12, 0xffe9b02c, li / .5f) : Land.lerpColor(0xffe9b02c, 0xfffff0a0, (li - .5f) / .5f); facet(c, col, al, x + v[0][0] * r, y + v[0][1] * r, x + v[1][0] * r, y + v[1][1] * r, x + v[2][0] * r, y + v[2][1] * r, x + v[3][0] * r, y + v[3][1] * r); }
    }
    /** L'orologio del drago: la sfida delle 14 lo porta avanti, così atterra subito. */
    private double skip, hopT = -99, seenT = -99; private final float[] hop = new float[7]; private boolean woke = true, skipped;
    private double clock() { return t + 10 + skip; }
    private double cyc() { return clock() % (FLY + STAY); }
    void wake() { woke = true; }
    /** La sfida: la decide World (ogni giorno alle 14). wanted: da fare appena il drago può scendere; flagDrake: il volto giusto sugli stendardi in questo momento. */
    boolean wanted, duelWin, flagDrake, duel, trial; long duelDay; static volatile long fought = -1; private boolean flagWas; float flag = -1;
    static final double APPROACH = 6.5, BANNER = 29, HOLD = 10; private double held; // HOLD: secondi di sfida in più rispetto a una sosta normale
    private double bout() { return cyc() - FLY + held; } // secondi di sfida, dall'atterraggio
    /** Solo per vederla nella scheda Prova: non cambia gli stendardi veri. */
    void tryDuel() { trial = true; wanted = true; duelWin = Math.random() < .5; }
    private void challenge(float dt, boolean storm) {
        double cy = cyc(); skipped &= cy > 30; if (wanted && !duel && !storm && drawn >= 0) {
            boolean near = cy >= FLY - 9 && cy < FLY - 1, free = woke || cy > 9 && cy < FLY - 9 && Math.cos(.95 + .2 * (cy - JOIN)) > .35;
            if (near || free) { if (!near) { if (!woke) hopT = t; else buzzT = -1; skip += FLY - APPROACH - cy; skipped = true; } duel = true; held = 0; wanted = false; flagWas = flagDrake; orb = false; chase = false; } }
        if (drawn >= 0) woke = false; boolean now = flagDrake; if (duel) { if (held < HOLD && cyc() - FLY >= 14) { skip -= dt; held += dt; } boolean told = bout() >= BANNER; now = told ? duelWin : flagWas; if (told && !trial && fought < duelDay) fought = duelDay; }
        flag = flag < 0 ? now ? 1 : 0 : Math.max(0, Math.min(1, flag + (now ? dt : -dt) / 1.4f));
    }
    /** Un getto di fuoco o di magia fra due punti. */
    private void jet(Canvas c, float x0, float y0, float x1, float y1, float r, float a, int c0, int c1, int c2, int seed) {
        if (a < .02f) return; p.setShader(null); p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); int[] cols = {c2, c1, c0}; for (int n = 0; n < 3; n++) { Path q = new Path(); q.moveTo(x0, y0); for (int i = 1; i <= 8; i++) { float f = i / 8f; q.lineTo(x0 + (x1 - x0) * f, y0 + (y1 - y0) * f + (float) Math.sin(t * 19 - i * 1.5 + seed) * r * .22f * f); } p.setStrokeWidth(r * (1.05f - .36f * n) * (1 + .12f * (float) Math.sin(t * 31 + n))); p.setColor(alpha(cols[n], a * (.34f + .24f * n))); c.drawPath(q, p); } p.setStyle(Paint.Style.FILL);
        for (int k = 0; k < 30; k++) { float f = (float) ((t * 2.3 + k / 30.0) % 1), q = (float) Math.sin(t * 11 + k * 2.4 + seed) * r * (.15f + .75f * f); glow(c, x0 + (x1 - x0) * f, y0 + (y1 - y0) * f + q, r * (.60f + 1.05f * f), k % 3 == 0 ? c0 : k % 3 == 1 ? c1 : c2, .95f * a * (1 - .45f * f)); }
    }
    private void burst(Canvas c, float x, float y, float r, double s, double at, int c0, int c1, float al) {
        float f = (float) ((s - at) / .9); if (f <= 0 || f >= 1) return; glow(c, x, y, r * (.6f + 1.1f * f), c0, (1 - f) * al); for (int k = 0; k < 16; k++) { double an = k * .393 + at; float d = r * 1.9f * (1 - (1 - f) * (1 - f)) * (.6f + .4f * rnd[k][0]); glow(c, x + (float) Math.cos(an) * d, y + (float) Math.sin(an) * d * .8f + r * .7f * f * f, r * .20f * (1 - .5f * f), k % 2 == 0 ? c0 : c1, (1 - f) * al); }
    }
    private final Drake king = new Drake(); { king.king = true; }
    private static final double[][] SHOCK = {{7.72, .3}, {8.72, .5}, {10.75, 1}, {13.9, .3}, {14.5, .4}, {15.05, .4}, {15.6, .6}, {16.62, .9}, {17.45, .3}, {19.33, .55}, {19.98, .55}, {20.63, .5}, {21.15, .95}, {26, 1.5}, {26.9, .35}};
    /** Quanto trema la scena: un colpo secco che si spegne in mezzo secondo, e un brontolio mentre fuoco e magia si spingono. */
    private static float quake(double s) { float a = .22f * curve(s, q(22.6, 23.5, 25.8, 26), q(0, .5, 1, 0)); for (double[] k : SHOCK) { double d = s - k[0]; if (d >= 0 && d < .6) a = Math.max(a, (float) (k[1] * (1 - d / .6) * (1 - d / .6))); } return a; }
    private float kX, kY, kHop, kTilt, tipX, tipY, kDim; private boolean kDown; private double out() { return duelWin ? 33 : 35.4; }
    private boolean indoors(double s) { return s < 2.9 || s > out() - .55; }
    /** Il portone del castello si spalanca: nel buio si accendono due occhi, poi il re esce, grande uguale da lontano e da vicino. */
    private void gate(Canvas c, Land l, float al, int li, int hor, float dx, float lx, float dim) {
        double s = bout(), e = out(); float open = curve(s, q(1, 1.8, 4.2, 5), q(0, 1, 1, 0)) + curve(s, q(e - 1.9, e - 1.2, e + .1, e + .7), q(0, 1, 1, 0)); if (open <= .003f || l.door == null) return;
        float x = l.door[0] + lx, y = l.door[1], a = l.door[2], hh = l.door[3]; Path o = Dragons.gate(x, y, a, hh); c.save(); c.clipPath(o); p.setShader(null); p.setStyle(Paint.Style.FILL); p.setColor(alpha(Land.lerpColor(0x1a1020, 0x2c1a24, 1 - dim), al)); c.drawRect(x - a, y - hh, x + a, y, p); glow(c, x, y - hh * .35f, a * 1.5f, 0xff9a40, .30f * al); p.setColor(alpha(0x6a4a3a, al)); c.drawRect(x - a, y - hh * .05f, x + a, y, p); // l'atrio
        if (indoors(s)) { if (s > 1.9 && s < 2.9 || s > e - .6 && s < e) king(c, l, al, li, hor, dx, lx); if (s > 1.3 && s < 2.5) for (int k = -1; k <= 1; k += 2) { float on = curve(s, q(1.3, 1.5, 2.2, 2.5), q(0, 1, 1, 0)); glow(c, x + k * a * .24f, y - hh * .60f, a * .30f, 0xffe060, on * al); glow(c, x + k * a * .24f, y - hh * .60f, a * .12f, 0xffffff, on * al); } } c.restore();
        double an = open * 1.95; int day = Land.lerpColor(li, 0xffffff, .05f); for (int k = -1; k <= 1; k += 2) { float hx = x + k * a, fx = hx - k * a * (float) Math.cos(an), dn = a * .30f * (float) Math.sin(an), t0 = y - hh * .62f, t1 = y - hh * (Math.cos(an) > 0 ? .62f + .38f * (float) Math.cos(an) : .62f) - dn * .3f, sh = .62f + .38f * (float) Math.abs(Math.cos(an));
            p.setColor(alpha(tint(Land.mul(0xff7a4c2c, sh), day), al)); Path d = new Path(); d.moveTo(hx, y); d.lineTo(hx, t0); d.quadTo((hx + fx) / 2, Math.min(t0, t1) - hh * .05f, fx, t1); d.lineTo(fx, y + dn); d.close(); c.drawPath(d, p); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(hh * .05f); p.setColor(alpha(tint(Land.mul(0xffe0b548, sh), day), al)); for (int m = 0; m < 2; m++) { float v = .31f + .36f * m; c.drawLine(hx, y - hh * v, fx, y + dn - (hh + dn) * v, p); } p.setStyle(Paint.Style.FILL); } // i due battenti
    }
    /** Il re in questo momento: {secondo, posto, riga, salto per arrivarci, gradi all'arrivo, gradi alla partenza}. Il posto 9 è la soglia del castello. */
    private static final float[][] KING = {{1.9f, 9, 0, 0, 0, 0}, {2.35f, 9, 0, 0, 0, 0}, {3.2f, 9, .014f, 0, 0, 0}, {5.5f, -.205f, .803f, 0, 0, 0}, {10.75f, -.205f, .803f, 0, 0, 0}, {11.45f, -.335f, .803f, .075f, -435, -75}, {11.95f, -.335f, .803f, 0, -75, -75}, {12.4f, -.335f, .803f, 0, 0, 0}, {13, -.335f, .803f, 0, 0, 0}, {13.9f, .050f, .803f, .190f, 360, 0}, {14.5f, .060f, .803f, 0, 0, 0}, {15.05f, .070f, .803f, 0, 0, 0}, {15.6f, .082f, .803f, 0, 0, 0}, {16.62f, .082f, .803f, 0, 0, 0}, {17.45f, -.285f, .803f, .125f, -795, -75}, {17.95f, -.285f, .803f, 0, -75, -75}, {18.4f, -.285f, .803f, 0, 0, 0}, {19, -.285f, .803f, 0, 0, 0}, {19.42f, -.150f, .803f, .020f, 360, 0}, {19.65f, -.150f, .803f, 0, 0, 0}, {20.07f, -.265f, .803f, .020f, -360, 0}, {21.15f, -.265f, .803f, 0, 0, 0}, {21.5f, -.265f, .803f, .030f, 0, 0}, {22.1f, -.210f, .803f, 0, 0, 0}, {22.6f, -.210f, .803f, 0, 0, 0}, {26, -.232f, .803f, 0, 0, 0}};
    private static final float[][] LOSES = {{26.95f, -.345f, .803f, .150f, -795, -75}, {28.9f, -.345f, .803f, 0, -75, -75}, {29.5f, -.345f, .803f, 0, 0, 0}, {29.9f, -.345f, .803f, 0, 0, 0}, {32.3f, 9, .014f, 0, 0, 0}, {33, 9, 0, 0, 0, 0}}, WINS = {{27.2f, -.205f, .803f, 0, 0, 0}, {31.9f, -.205f, .803f, 0, 0, 0}, {34.6f, 9, .014f, 0, 0, 0}, {35.4f, 9, 0, 0, 0, 0}};
    private void king(Canvas c, Land l, float al, int li, int hor, float dx, float lx) {
        double s = bout(); float[][] tail = duelWin ? LOSES : WINS; int n = KING.length, i = 0; while (i < n + tail.length - 2 && s >= (i + 1 < n ? KING[i + 1] : tail[i + 1 - n])[0]) i++; float[] a = i < n ? KING[i] : tail[i - n], b = i + 1 < n ? KING[i + 1] : tail[i + 1 - n];
        float ds = (l.door[0] + lx - w * .5f - dx) / U, dy = l.door[1] / h, ax = a[1] == 9 ? ds : a[1], bx = b[1] == 9 ? ds : b[1], ay = a[1] == 9 ? dy + a[2] : a[2], by = b[1] == 9 ? dy + b[2] : b[2], lin = (float) Math.max(0, Math.min(1, (s - a[0]) / (b[0] - a[0]))), f = b[3] > 0 ? lin : Land.smooth(0, 1, lin), x = ax + (bx - ax) * f, y = ay + (by - ay) * f;
        boolean home = s > (duelWin ? 29.7 : 31.9), stroll = a[1] == 9 != (b[1] == 9); if (stroll) { float bend = 4 * f * (1 - f); x += .035f * bend; f = lin; } // segue la curva del sentiero
        float k = U * .118f, dist = Math.abs(bx - ax) + Math.abs(by - ay) * h / U, going = b[3] > 0 || dist < .004f ? 0 : Math.min(1, 8 * lin * (1 - lin)) * (home && duelWin ? 1.4f : 1); double face = s < 3.2 ? -1.35 : -.30; if (s >= 3.2 && s < 5.5) face = -2.2 + 1.90 * Land.smooth(4.7f, 5.4f, (float) s) + .85 * (1 - Land.smooth(3.2f, 3.6f, (float) s)); if (home) { float turn = Land.smooth(duelWin ? 29.7f : 31.9f, duelWin ? 30.1f : 32.3f, (float) s); face = -.30 + 1.45 * turn; }
        kX = w * .5f + dx + U * x; kY = h * y; kHop = U * b[3] * 4 * lin * (1 - lin); kTilt = a[5] + (b[4] - a[5]) * (b[3] > 0 ? lin : f); kDown = a[5] == -75 && b[5] == -75 || a[5] == -75; if (!duelWin && s > 27.3 && s < 31.6) kHop = U * .036f * (float) Math.abs(Math.sin((s - 27.3) * Math.PI / .62)); // balla per la vittoria
        float swing = 0; for (double z : new double[]{14.5, 15.05, 15.6}) swing = Math.max(swing, curve(s, q(z - .38, z - .12, z + .02, z + .12), q(0, 1, .25, 0))); for (double z : new double[]{7.3, 7.75, 8.33}) swing = Math.max(swing, curve(s, q(z - .26, z - .08, z + .06, z + .2), q(0, .95, .3, 0))); // alza lo scettro e lo cala
        float arms = Math.max(swing, curve(s, q(5.7, 6.1, 6.7, 7), q(0, .95, .95, 0)) + curve(s, q(12.95, 13.2, 13.7, 14), q(0, .8, .8, .3)) + curve(s, q(20.2, 20.4, 21, 21.3), q(0, .55, .55, 0)) + curve(s, q(22.2, 22.5, 26, 26.3), q(0, .35, .35, 0)) + (duelWin ? 0 : curve(s, q(26.8, 27.2, 31.3, 31.7), q(0, 1, 1, 0)))), flail = b[3] > .07f && b[4] < -100 ? 1 : 0;
        float sq = curve(s, q(12.75, 12.95, 13.05), q(0, .16, 0)) + curve(s, q(13.88, 13.98, 14.2), q(0, .18, 0)) + curve(s, q(21.13, 21.16, 21.2), q(0, .1, 0)), on = Math.min(1, arms); int lt = Land.lerpColor(li, 0xffffff, .10f); float in = (float) Math.max(0, Math.min(1, indoors(s) ? s < 4 ? (s - 1.9) * .9 : (out() - s) / .55 : 1)); lt = Land.lerpColor(0x1c1018, lt, .12f + .88f * in);
        if (!indoors(s)) { float z = k * .28f * (1 - Math.min(.5f, kHop / U * 3)); p.setShader(null); p.setStyle(Paint.Style.FILL); p.setColor(alpha(0x101808, .28f * al)); rf.set(kX - z, kY - z * .18f, kX + z, kY + z * .25f); c.drawOval(rf, p); }
        if (kHop > U * .03f && flail > 0) for (int m = 1; m < 7; m++) { float l9 = lin - m * .035f; if (l9 > 0) glow(c, w * .5f + dx + U * (ax + (bx - ax) * l9), kY - k * .4f - U * b[3] * 4 * l9 * (1 - l9), k * (.42f - .04f * m), 0xffd9a0, .30f * al); } // scia del volo
        float q = Math.min(150, k * 1.3f), zq = k / q; king.imp(q, (float) Math.cos(face), (float) Math.sin(face), flail > 0 ? 1 : going, flail > 0 ? t2(21) : (float) (dist * f * U / k / .52f * 2 * Math.PI), on, t, tint(0xffffffff, lt), hor, .04f + fog * .35f, al); p.setAlpha(255); p.setShader(null); p.setFilterBitmap(true); p.setColor(0xffffffff); float foot = kY - kHop, top = foot - (Drake.UP + .46f) * k; rf.set(kX - Drake.L * k, top, kX - Drake.L * k + king.bmp.getWidth() * zq, top + king.bmp.getHeight() * zq);
        float pv = kDown ? k * .12f : Math.abs(kTilt) > 1 ? k * (.12f + .30f * Math.min(1, kHop / (U * .02f))) : 0; c.save(); if (kTilt != 0) c.rotate(kTilt, kX, foot - pv); if (sq > 0) c.scale(1 + sq * .6f, 1 - sq, kX, kY); c.drawBitmap(king.bmp, null, rf, p); c.restore();
        double r9 = Math.toRadians(kTilt); float ox = king.mouth[0] * k, oy = king.mouth[1] * k - .46f * k + pv; tipX = kX + (float) (ox * Math.cos(r9) - oy * Math.sin(r9)); tipY = foot - pv + (float) (ox * Math.sin(r9) + oy * Math.cos(r9)); glow(c, tipX, tipY, k * (.15f + .24f * on), 0x52ccff, (.45f + .4f * on) * al * in);
        if (kDown && kHop == 0 && b[5] == -75) for (int m = 0; m < 4; m++) { double an = t * 4 + m * Math.PI / 2; glow(c, kX - k * .48f + (float) Math.cos(an) * k * .22f, kY - k * .42f + (float) Math.sin(an) * k * .07f, k * .07f, 0xfff0a0, al); } // stelline
    }
    private float t2(double v) { return (float) (t * v % (2 * Math.PI)); }
    private static final int F0 = 0xfff0a0, F1 = 0xffb040, F2 = 0xff6a28, M0 = 0xe0fbff, M1 = 0x52ccff, M2 = 0x4a50f0;
    /** Una palla di fuoco o di magia che vola, con la sua coda. u: da 0 a 1. */
    private void shot(Canvas c, float x0, float y0, float x1, float y1, double u, float r, float arc, boolean fire, float al) {
        if (u <= 0 || u >= 1) return; for (int n = 9; n >= 0; n--) { float v = Math.max(0, (float) u - n * .035f); glow(c, x0 + (x1 - x0) * v + (float) Math.sin(t * 30 + n * 2) * r * .05f * n, y0 + (y1 - y0) * v - arc * 4 * v * (1 - v), r * (1.25f - .09f * n), n == 0 ? fire ? F0 : M0 : n % 2 == 0 ? fire ? F1 : M1 : fire ? F2 : M2, al * (1 - n * .09f)); } float v = (float) u; glow(c, x0 + (x1 - x0) * v, y0 + (y1 - y0) * v - arc * 4 * v * (1 - v), r * .6f, 0xffffff, al);
    }
    /** Un colpo che arriva: lampo, anello d'urto, scintille e, a terra, zolle e polvere. */
    private void boom(Canvas c, float x, float y, float gy, float r, double s, double at, int c0, int c1, boolean dirt, int lt, float al) {
        float f = (float) ((s - at) / (dirt ? 1.15 : .75)); if (f <= 0 || f >= 1) return; float e = 1 - (1 - f) * (1 - f) * (1 - f), o = 1 - f; p.setShader(null);
        if (dirt) { p.setStyle(Paint.Style.STROKE); for (int k = 0; k < 2; k++) { float z = r * (2.9f - .8f * k) * e; p.setStrokeWidth(r * .22f * o); p.setColor(alpha(k == 0 ? c0 : 0xffffff, .55f * o * al)); rf.set(x - z, gy - z * .24f, x + z, gy + z * .24f); c.drawOval(rf, p); } p.setStyle(Paint.Style.FILL); // onda d'urto sul prato
            for (int k = 0; k < 10; k++) { float[] z = rnd[(k * 3 + (int) (at * 7)) % 50]; float d = (k - 4.5f) / 4.5f * r * 1.9f * e, q = r * (.20f + .34f * e) * (.7f + .6f * z[0]); p.setColor(alpha(tint(0xffd9c9a4, lt), .42f * o * al)); c.drawCircle(x + d, gy - q * .6f - r * .5f * e * z[1], q, p); }
            for (int k = 0; k < 14; k++) { float[] z = rnd[(k * 5 + (int) (at * 3)) % 50]; float d = (z[0] - .5f) * r * 4.6f * f, up = r * (2.2f + 2.6f * z[1]) * 4 * f * (1 - f) * .55f, q = r * (.07f + .09f * z[2]); p.setColor(alpha(tint(k % 3 == 0 ? 0xff5f9a3c : 0xff6a4a2e, lt), Math.min(1, 3 * o) * al)); c.save(); c.rotate(t2(5) * 57 + k * 40, x + d, gy - up); c.drawRect(x + d - q, gy - up - q * .7f, x + d + q, gy - up + q * .7f, p); c.restore(); } } // zolle
        p.setStyle(Paint.Style.FILL); if (c0 != 0xe8dcc0) { float hot = Math.max(0, 1 - f * 1.5f); for (int n = 0; n < 3; n++) for (int k = 0; k < 9; k++) { float[] z = rnd[(k * 7 + (int) (at * 9)) % 50]; double an = k * .698 + z[0]; float d = r * (.35f + 1.05f * z[1]) * e * (1 - .22f * n), q = r * (.62f + .30f * z[2]) * (1 - .28f * n) * (.45f + .55f * e) * (.4f + .6f * hot); p.setColor(alpha(n == 0 ? c1 : n == 1 ? c0 : 0xffffff, Math.min(1, 2.2f * hot) * (n == 2 ? .75f : .88f) * al)); if (hot > 0) c.drawCircle(x + (float) Math.cos(an) * d, y + (float) Math.sin(an) * d * .75f - r * .5f * f, q * (n == 2 ? .62f : 1), p); } } // nuvola di fuoco o di magia, a batuffoli
        glow(c, x, y, r * (1.6f + 2.1f * e), c0, o * al); glow(c, x, y, r * (.9f + .5f * e), 0xffffff, o * o * o * al);
        for (int k = 0; k < 18; k++) { double an = k * .349 + at; float[] z = rnd[(k + (int) at) % 50]; float d = r * (1.2f + 1.7f * z[0]) * e; glow(c, x + (float) Math.cos(an) * d, y + (float) Math.sin(an) * d * .85f + r * .9f * f * f, r * .24f * (1 - .5f * f), k % 2 == 0 ? c0 : c1, o * al); }
    }
    /** Scia curva di un colpo: dello scettro o della coda. */
    private void slash(Canvas c, float x, float y, float rx, float ry, float from, float sweep, double u, int col, float al) {
        if (u <= 0 || u >= 1) return; float f = (float) u, o = 1 - f; p.setShader(null); p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); for (int n = 0; n < 3; n++) { float e = Math.min(1, 1.8f * f); p.setStrokeWidth(rx * (.30f - .10f * n) * o); p.setColor(alpha(n == 2 ? 0xffffff : col, o * (.35f + .2f * n) * al)); rf.set(x - rx, y - ry, x + rx, y + ry); c.drawArc(rf, from + sweep * e * .35f, sweep * e * .65f, false, p); } p.setStyle(Paint.Style.FILL);
    }
    private void roar(Canvas c, float x, float y, float r, float dir, float a) { if (a < .02f) return; p.setShader(null); p.setStyle(Paint.Style.STROKE); for (int n = 0; n < 4; n++) { float f = (float) ((t * 1.5 + n / 4.0) % 1), z = r * (.4f + 3 * f); p.setStrokeWidth(r * .13f * (1 - f)); p.setColor(alpha(0xfff6e0, .55f * (1 - f) * a)); rf.set(x - z, y - z, x + z, y + z); c.drawArc(rf, dir - 38, 76, false, p); } p.setStyle(Paint.Style.FILL); }
    /** Il re folletto esce dal castello e combatte col drago: magie e schivate, la carica, il salto sopra le fiamme, scettro, coda, palle di fuoco dall'alto e la spinta finale. Chi perde se ne va, e sugli stendardi resta il volto di chi ha vinto. */
    private void fight(Canvas c, Land l, float al, int li, int hor, float dx, float lx, float dim) {
        double s = bout(); if (s < 2.9 || s > 36 || l.door == null) return; int lt = Land.lerpColor(li, 0xffffff, .10f); float gy = h * .806f, O = w * .5f + dx, mx = dgX + drake.mouth[0] * dgS, my = dgY + drake.mouth[1] * dgS, r = dgS * .21f, body = dgX - dgS * .25f, by = dgY - dgS * .05f;
        // erba che brucia dove passa il fuoco
        for (int k = 0; k < 7; k++) { double at = k < 4 ? 12.95 + k * .1 : new double[]{19.33, 19.98, 20.63}[k - 4]; float u = (float) ((s - at) / 5.5); if (u <= 0 || u >= 1) continue; float x = O + U * (k < 4 ? -.30f + .085f * k : new float[]{-.285f, -.150f, -.300f}[k - 4]), y = gy + U * .006f * (k % 3 - 1), z = U * .030f; p.setShader(null); p.setStyle(Paint.Style.FILL); p.setColor(alpha(0x1c140c, .45f * Math.min(1, 4 * (1 - u)) * al)); rf.set(x - z, y - z * .25f, x + z, y + z * .25f); c.drawOval(rf, p); float q = Math.min(1, u * 12) * (1 - Land.smooth(.35f, .8f, u)); glow(c, x, y - z * .5f, z * 2.2f, F2, .55f * q * al); for (int m = 0; m < 10; m++) { int side = m % 5 - 2; float in = m < 5 ? 1 : .55f, ht = z * (1.35f - .28f * Math.abs(side)) * q * in * (.85f + .25f * (float) Math.sin(t * (9 + side) + k * 2 + side * 3)), fx = x + side * z * .36f, sw = z * .18f * (float) Math.sin(t * 8 + side + k), b = z * .26f * in; Path fl = new Path(); fl.moveTo(fx - b, y); fl.quadTo(fx - b * 1.2f, y - ht * .5f, fx + sw, y - ht); fl.quadTo(fx + b * 1.3f, y - ht * .5f, fx + b, y); fl.close(); p.setColor(alpha(m < 5 ? F1 : F0, .9f * Math.min(1, 2 * q) * al)); c.drawPath(fl, p); } }
        if (!indoors(s)) king(c, l, al, li, hor, dx, lx); float k = U * .118f, kc = kY - kHop - k * .42f;
        roar(c, mx, my, dgS * .5f, 185, curve(s, q(5.7, 6, 6.8, 7.1), q(0, 1, 1, 0)) * al); if (duelWin) roar(c, mx, my, dgS * .6f, 215, curve(s, q(27.6, 28, 30.8, 31.4), q(0, 1, 1, 0)) * al);
        // tre magie: una la schiva con un balzo, una la ferma a mezz'aria col fuoco, la terza arriva
        float x1 = O + U * .30f, x2 = (tipX + mx) / 2, y2 = (tipY + my) / 2; shot(c, tipX, tipY, x1, gy - r * .3f, (s - 7.3) / .42, r, U * .01f, false, al); boom(c, x1, gy - r * .4f, gy, r * 1.3f, s, 7.72, M1, M2, true, lt, al);
        shot(c, tipX, tipY, x2, y2, (s - 7.8) / .32, r, 0, false, al); shot(c, mx, my, x2, y2, (s - 7.9) / .22, r * .9f, 0, true, al); boom(c, x2, y2, gy, r * 1.5f, s, 8.12, M1, F1, false, lt, al); shot(c, tipX, tipY, body, by, (s - 8.34) / .38, r * 1.3f, U * .035f, false, al); boom(c, body, by, gy, r * 2, s, 8.72, M1, M0, false, lt, al);
        boom(c, O - U * .185f, gy - U * .05f, gy, r * 2.5f, s, 10.75, 0xfff0c0, F1, true, lt, al); boom(c, O - U * .335f, gy, gy, r * 1.1f, s, 11.45, 0xe8dcc0, 0xffffff, true, lt, al); boom(c, dgX, gy, gy, r * 1.2f, s, 12.3, 0xe8dcc0, 0xffffff, true, lt, al); // la testata, e il balzo indietro
        float hot = curve(s, q(12.75, 12.95, 13.9, 14.15), q(0, 1, 1, 0)); if (hot > 0) { float ex = O - U * (.33f - .05f * (float) Math.sin((s - 12.9) * 4)); jet(c, mx, my, ex, gy - r * .3f, r * 1.25f, hot * al, F0, F1, F2, 0); for (int n = 0; n < 7; n++) { float f = (float) ((t * 2.2 + n / 7.0) % 1); glow(c, ex + (n - 3) * r * .55f, gy - r * 2.2f * f, r * (1.3f - .7f * f), n % 2 == 0 ? F1 : F2, hot * (1 - f) * al); } } // fiammata radente: lui la salta
        for (int n = 0; n < 3; n++) { double at = new double[]{14.5, 15.05, 15.6}[n]; float X = O + U * (.095f + .010f * n), Y = gy - U * .065f; slash(c, kX + k * .18f, kY - k * .42f, k * .72f, k * .72f, n == 1 ? 70 : -110, n == 1 ? -150 : 150, (s - at + .07) / .34, M1, al); boom(c, X, Y, gy, r * (n == 2 ? 1.7f : 1.15f), s, at, M1, 0xffe070, n == 2, lt, al); } // tre colpi di scettro
        slash(c, dgX, gy - U * .035f, dgS * 1.25f, dgS * .40f, -10, 215, (s - 16.3) / .55, 0xd9b0ff, al); boom(c, O + U * .070f, gy - U * .05f, gy, r * 2.1f, s, 16.62, 0xfff0c0, 0xc890ff, true, lt, al); boom(c, O - U * .285f, gy, gy, r * 1.1f, s, 17.45, 0xe8dcc0, 0xffffff, true, lt, al); // la coda
        for (int n = 0; n < 3; n++) { double at = 18.98 + .65 * n; float X = O + U * new float[]{-.285f, -.150f, -.235f}[n], Y = n == 2 ? kY - k * .45f : gy - r * .2f; shot(c, mx, my, X, Y, (s - at) / .35, r * 1.35f, 0, true, al); boom(c, X, Y, gy, r * (n == 2 ? 1.5f : 2), s, at + .35, F1, F2, n < 2, lt, al); } // palle di fuoco dall'alto
        float guard = curve(s, q(20.25, 20.45, 20.95, 21.15), q(0, 1, 1, 0)); if (guard > 0) { p.setShader(null); p.setStyle(Paint.Style.STROKE); for (int n = 0; n < 3; n++) { float z = k * (.66f + .01f * (float) Math.sin(t * 20)); p.setStrokeWidth(k * (.075f - .02f * n)); p.setColor(alpha(n == 0 ? M2 : n == 1 ? M1 : M0, guard * al * (.5f + .2f * n))); rf.set(kX - z, kY - k * .42f - z, kX + z, kY - k * .42f + z); c.drawArc(rf, -75, 125, false, p); } p.setStyle(Paint.Style.FILL); }
        boom(c, dgX, gy, gy, r * 2.8f, s, 21.15, 0xfff0c0, 0xe8dcc0, true, lt, al); // piomba giù
        float both = curve(s, q(22.4, 22.75, 25.85, 26.05), q(0, 1, 1, 0)); if (both > 0) { float m = .5f + curve(s, q(22.7, 23.6, 24.6, 25.3, 26, 26.1), duelWin ? q(0, .10, .33, .12, -.47, -.47) : q(0, -.10, -.33, -.12, .47, .47)) + .025f * (float) Math.sin(s * 9), grow = .8f + .7f * Land.smooth(22.6f, 25.8f, (float) s); float X = tipX + (mx - tipX) * m, Y = tipY + (my - tipY) * m, z = dgS * .55f * grow; glow(c, X, gy, U * .30f * grow, 0xfff0d8, .35f * both * al); jet(c, mx, my, X, Y, r * 1.25f * grow, both * al, F0, F1, F2, 0); jet(c, tipX, tipY, X, Y, r * 1.1f * grow, both * al, M0, M1, M2, 3);
            glow(c, X, Y, z * (1.5f + .12f * (float) Math.sin(t * 23)), 0xffffff, .95f * both * al); p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); for (int n = 0; n < 7; n++) { double an = n * .9 + Math.floor(t * 12) * 1.7; float px = X, py = Y; Path b = new Path(); b.moveTo(X, Y); for (int i = 1; i < 5; i++) { float d = z * .36f * i; px = X + (float) Math.cos(an + .5 * Math.sin(i * 2.3 + n + Math.floor(t * 12))) * d; py = Y + (float) Math.sin(an + .5 * Math.sin(i * 1.7 + n)) * d * .8f; b.lineTo(px, py); } p.setStrokeWidth(r * .11f); p.setColor(alpha(n % 2 == 0 ? M0 : F0, .8f * both * al)); c.drawPath(b, p); } p.setStyle(Paint.Style.FILL); // saette
            for (int n = 0; n < 16; n++) { float e = (float) ((t * 2.3 + n / 16.0) % 1); double an = n * 2.4; glow(c, X + (float) Math.cos(an) * z * 2.2f * e, Y + (float) Math.sin(an) * z * 1.7f * e, r * .34f, n % 2 == 0 ? F1 : M1, (1 - e) * both * al); } } // fuoco contro magia, sempre più forte
        float X = duelWin ? O - U * .232f : body, Y = duelWin ? gy - U * .05f : by; boom(c, X, Y, gy, r * 4.6f, s, 26, duelWin ? F1 : M1, duelWin ? F2 : M2, true, lt, al); boom(c, X, Y, gy, r * 2.6f, s, 26.12, 0xffffff, duelWin ? F0 : M0, false, lt, al); float fl = (float) (s - 26) / .7f; if (fl > 0 && fl < 1) { p.setShader(null); p.setStyle(Paint.Style.FILL); p.setColor(alpha(duelWin ? 0xfff0d0 : 0xe0f4ff, .30f * (1 - fl) * (1 - fl) * al)); c.drawRect(-w * .1f, -h * .1f, w * 1.1f, h * 1.1f, p); } // l'esplosione finale
        boom(c, O - U * .345f, gy, gy, r * 1.3f, s, duelWin ? 26.95 : 99, 0xe8dcc0, 0xffffff, true, lt, al); if (!duelWin) { float on = curve(s, q(27.2, 27.6, 31.2, 31.7), q(0, 1, 1, 0)); for (int n = 0; n < 22 && on > 0; n++) { float e = (float) ((t * .8 + n / 22.0) % 1); double an = n * 2.1 + t * 3; glow(c, tipX + (float) Math.cos(an) * k * (.15f + .75f * e), tipY - k * 1.6f * 4 * e * (1 - e) * .6f + k * 1.1f * e * e, k * .13f * (1.2f - e), n % 3 == 0 ? M0 : n % 3 == 1 ? M1 : M2, on * (1 - e) * al); } } // fontana di magia
        double v = s - BANNER; if (v > -.1 && v < 4.5 && l.flags != null) for (int n = 0; n < 2; n++) { float fx = l.flags[n] + lx + l.flag.getWidth() / 2f, fy = l.flags[2], fw = l.flag.getWidth(), fh = l.flag.getHeight(); glow(c, fx, fy + fh * .5f, fh * .9f, duelWin ? 0xc890ff : 0xff8a70, .75f * (float) Math.max(0, 1 - Math.abs(v - .7) / .8) * al); // festa attorno agli stendardi
            for (int j = 0; j < 22; j++) { float[] z = rnd[(j + n * 7) % 50]; float e = (float) (v / 3.2 - z[0] * .35); if (e <= 0 || e >= 1) continue; int[] col = duelWin ? new int[]{0x9a5fe6, 0x2fb5b0, 0xffd45a} : new int[]{0xe2523c, 0xffd45a, 0xf4f0ff}; float px = fx + (z[1] - .5f) * fw * 2.6f + (float) Math.sin(t * 3 + j) * fw * .10f, py = fy - fh * .15f + fh * 1.5f * e, d = fw * .055f; p.setColor(alpha(col[j % 3], al * Math.min(1, 4 * (1 - e)))); c.save(); c.rotate((float) (t * 190 + j * 50), px, py); c.drawRect(px - d, py - d * .45f, px + d, py + d * .45f, p); c.restore(); } }
        p.setStyle(Paint.Style.FILL);
    }
    /** La sfera e il ladro: esce dal portale, la prende, il drago sputa una fiammata, lui la molla e scappa. s: secondi dall'atterraggio. */
    private final Drake thief = new Drake();
    private static boolean passing(double cy) { return cy - FLY > 15.5 && cy - FLY < 20.2; } // quando il ladro passa davanti al drago
    private void heist(Canvas c, float al, int li, int hor, float dx, float dim, double s, double cy, float[] spot) {
        float ox = w * .5f + dx + U * spot[0], oy = h * spot[1], r = U * .019f, in = Land.smooth(27, 28.5f, (float) cy), up = s >= grab2() ? 1 : 0; float bx = ox, by = oy - r, hands = 0;
        if (s > IMP[0][0] && s < IMP[9][0]) {
            int i = 0; while (s >= IMP[i + 1][0]) i++; float[] a = IMP[i], b = IMP[i + 1]; float f0 = Land.smooth(a[0], b[0], (float) s), lin = (float) ((s - a[0]) / (b[0] - a[0])), f = s > 12.6 && s < 19.6 ? .35f * f0 + .65f * lin : f0, sx = spot[0] - .058f, door = land != null && land.portal != null ? (land.portal[0] - land.lw / 2f) / U : -.335f, x0 = a[2] == 0 ? sx : a[1] == 9 ? door : a[1], x1 = b[2] == 0 ? sx : b[1] == 9 ? door : b[1], y0 = a[2] == 0 ? spot[1] + .002f : a[2], y1 = b[2] == 0 ? spot[1] + .002f : b[2], x = x0 + (x1 - x0) * f, y = y0 + (y1 - y0) * f;
            float show = Land.smooth(5.5f, 6.2f, (float) s) * (1 - Land.smooth(21.1f, 21.7f, (float) s)), k = U * .080f * (.78f + .22f * Land.smooth(.755f, .80f, y)) * (.4f + .6f * show), walk = s > 12.6 && s < 21.1 ? 1.5f * Math.min(1, 12 * (float) Math.min(s - 12.6, 21.1 - s)) : Math.abs(x1 - x0) > .02f ? Math.min(1, 8 * lin * (1 - lin)) : 0; double yaw = -.35 - 2.5 * Land.smooth(15.3f, 15.9f, (float) s); hands = Land.smooth(11.1f, 11.8f, (float) s) * (1 - Land.smooth(19.6f, 19.8f, (float) s)); float hop = (float) Math.max(0, Math.sin((s - 19.6) / .5 * Math.PI)) * (s > 19.6 && s < 20.1 ? U * .035f : 0), X = w * .5f + dx + U * x, Y = h * y;
            p.setStyle(Paint.Style.FILL); p.setColor(alpha(0x101808, .26f * al * show)); rf.set(X - k * .24f, Y - k * .05f, X + k * .24f, Y + k * .07f); c.drawOval(rf, p); if (show < 1) glow(c, X, Y - k * .4f, k * 1.2f, 0x9fdcff, .8f * (1 - show) * al);
            float q = Math.min(150, k * 1.4f), zq; thief.imp(q, (float) Math.cos(yaw), (float) Math.sin(yaw), walk, (float) ((s > 12.6 ? Math.abs(x - x0) / 1.05f + (s > 15.3 && s < 15.9 ? (s - 15.3) * .09 : 0) : Math.abs(x - x0) / .52f) * U / k * 2 * Math.PI), Math.max(hands, hop > 0 ? 1 : 0), t, tint(0xffffffff, Land.lerpColor(li, 0xffffff, .10f)), hor, .04f + fog * .35f, al * show); zq = k / q; p.setAlpha(255); p.setFilterBitmap(true); p.setColor(0xffffffff); rf.set(X - Drake.L * k, Y - hop - (Drake.UP + .46f) * k, X - Drake.L * k + thief.bmp.getWidth() * zq, Y - hop - (Drake.UP + .46f) * k + thief.bmp.getHeight() * zq); c.drawBitmap(thief.bmp, null, rf, p);
            bx = ox + (X - ox) * hands; by = oy - r + (Y - k * .84f - r * .7f - oy + r) * hands; // in mano al ladro
            if (s > 19.6) { float back = Land.smooth(19.6f, 21.0f, (float) s), fall = (float) Math.min(1, (s - 19.6) / .45); float fx = w * .5f + dx - U * .225f, fy = h * .803f - U * .0672f - r * 1.7f; bx = fx + (ox - fx) * back; by = fy + (oy - r - fy) * fall * fall - (fall >= 1 ? U * .012f * (float) Math.abs(Math.sin((s - 20.05) * 5)) * (1 - back) : 0); }
        }
        if (in > 0 && up < 1) { if (hands < .5f) { p.setStyle(Paint.Style.FILL); p.setColor(alpha(0x101808, .25f * al * in * (1 - up))); rf.set(bx - r, oy - r * .2f, bx + r, oy + r * .25f); c.drawOval(rf, p); } orb(c, bx, by - U * .05f * up, r * in * (1 - up * up), al, dim); }
    }
    private float chestX, dgBase, dropX, dropY; private int fell; static int hoard; // gemme messe da parte: World le salva
    static final int FULL = 40;
    /** Lo scrigno: si apre quando il drago torna, e il tesoro dentro cresce a ogni gemma. */
    private void chest(Canvas c, Land l, float al, int li, int hor, float x0, float dim, boolean storm) {
        float s = l.chest[2], x = l.chest[0] + x0, y = l.chest[1], full = Math.min(1, hoard / (float) FULL), snow = l.snow * .9f; chestX = x; double g = storm || duel ? -1 : cyc() - FLY; int done = g >= drop2() + .35 ? 2 : g >= DROP1 + .35 ? 1 : 0; if (done > fell) hoard += done - fell; fell = done;
        float o = Math.max(.16f * full, Land.smooth(9.6f, 10.8f, (float) g) * (1 - Land.smooth((float) drop2() + 1.7f, (float) drop2() + 2.9f, (float) g))), e = s * (-.41f - .50f * (float) Math.sin(o * Math.PI / 2)), cap = s * (.31f - .25f * o), hinge = -s * .50f; int wood = fc(0xff8d5630, li, hor, al), dark = fc(0xff4a2a14, li, hor, al), gold = fc(0xffe2b443, li, hor, al), shine = fc(0xfff2d372, li, hor, al);
        p.setStyle(Paint.Style.FILL); p.setAlpha(255); p.setColor(dark); c.drawRect(x - s * .50f, y + hinge, x + s * .50f, y - s * .30f, p); // dentro
        if (e < hinge) { facet(c, 0xff000000 | fc(0xff6a3d1f, li, hor, 1), al, x - s * .47f, y + hinge, x + s * .47f, y + hinge, x + s * .53f, y + e, x - s * .53f, y + e); for (int k = -1; k <= 1; k += 2) facet(c, 0xff000000 | fc(0xffa8802c, li, hor, 1), al, x + k * s * .33f, y + hinge, x + k * s * .41f, y + hinge, x + k * s * .445f, y + e, x + k * s * .355f, y + e); } // sotto il coperchio
        if (o > .02f) { glow(c, x, y - s * .50f, s * (.55f + .25f * full), 0xffd060, o * (.16f + .30f * dim + .12f * full) * al); pile(c, x, y - s * .38f, s, full, al, Land.lerpColor(li, 0xffffff, .2f + .3f * dim), dim); }
        // il coperchio, con la neve e la serratura
        Path q = new Path(); q.moveTo(x - s * .53f, y + e); q.cubicTo(x - s * .53f, y + e - cap * 1.33f, x + s * .53f, y + e - cap * 1.33f, x + s * .53f, y + e); q.close(); p.setColor(fc(Land.lerpColor(0xffa76538, 0xfff4f8ff, snow), li, hor, al)); c.drawPath(q, p); p.setColor(gold); for (int k = -1; k <= 1; k += 2) c.drawRect(x + k * s * .40f - s * .045f, y + e - cap * .68f, x + k * s * .40f + s * .045f, y + e, p); c.drawRect(x - s * .54f, y + e - s * .045f, x + s * .54f, y + e + s * .010f, p);
        // quello che sta cadendo
        for (int k = 0; k < 2; k++) { double f = (g - (k == 0 ? DROP1 : drop2())) / .35; if (f < 0 || f > 3.4) continue; boolean magic = orb && k == 1; if (f < 1) { float u = (float) f, r = U * (magic ? .019f : .0165f), X = dropX + (x - dropX) * u, Y = dropY + (y - s * .36f - dropY) * u * u; if (magic) orb(c, X, Y, r, al, dim); else gem(c, new float[]{X, Y + r * 1.25f, r}, drawn % 2 * 2 + k + 1, al, Land.lerpColor(li, 0xffffff, .25f + .25f * dim), 0, dim); }
            else { float z = (float) (f - 1) / 2.4f, big = magic ? 1.8f : 1; glow(c, x, y - s * .5f, s * (.3f + .4f * z) * big, magic ? 0x60f09a : 0xfff2c0, .9f * (1 - z) * al); for (int i = 0; i < 12; i++) { double an = -Math.PI * (i + .5) / 12; glow(c, x + (float) Math.cos(an) * s * .8f * z * big, y - s * .45f + (float) Math.sin(an) * s * .7f * z * big, U * .011f, i % 2 == 0 ? 0xffe9a0 : 0xffffff, (1 - z) * al); } } }
        // davanti: assi, fasce e toppa
        p.setAlpha(255); p.setStyle(Paint.Style.FILL); p.setShader(new LinearGradient(0, y - s * .42f, 0, y, fc(0xff9b5f35, li, hor, al), fc(0xff653e22, li, hor, al), Shader.TileMode.CLAMP)); c.drawRect(x - s * .50f, y - s * .40f, x + s * .50f, y, p); p.setShader(null); p.setColor(fc(0xff5f3718, li, hor, al)); for (int k = 1; k < 4; k++) c.drawRect(x - s * .50f, y - s * .105f * k, x + s * .50f, y - s * .105f * k + s * .012f, p);
        p.setColor(gold); for (int k = -1; k <= 1; k += 2) c.drawRect(x + k * s * .40f - s * .045f, y - s * .40f, x + k * s * .40f + s * .045f, y, p); c.drawRect(x - s * .52f, y - s * .415f, x + s * .52f, y - s * .375f, p); p.setColor(shine); rf.set(x - s * .09f, y - s * .40f, x + s * .09f, y - s * .25f); c.drawRoundRect(rf, s * .03f, s * .03f, p); rf.set(x - s * .07f, y + e - s * .07f, x + s * .07f, y + e + s * .05f); c.drawRoundRect(rf, s * .03f, s * .03f, p); p.setColor(fc(0xff5a3a1a, li, hor, al)); c.drawCircle(x, y - s * .345f, s * .025f, p); c.drawRect(x - s * .010f, y - s * .345f, x + s * .010f, y - s * .28f, p);
    }
    /** Monete d'oro e gemme: più ce ne sono, più il mucchio è alto. */
    private void pile(Canvas c, float x, float y, float s, float full, float al, int lt, float dim) {
        float hp = s * (.07f + .17f * full), a = s * .46f; Path q = new Path(); q.moveTo(x - a, y + s * .05f); q.cubicTo(x - a * .8f, y - hp * 1.3f, x + a * .8f, y - hp * 1.3f, x + a, y + s * .05f); q.close(); p.setColor(alpha(tint(0xffc98f22, lt), al)); c.drawPath(q, p);
        for (int k = 0; k < 26; k++) { float[] r = rnd[k + 5]; float u = r[0] * 2 - 1, top = hp * .95f * (1 - u * u), v = top * (.15f + .85f * r[1]), m = s * .034f; p.setColor(alpha(tint(0xff9a6a14, lt), al)); rf.set(x + u * a * .92f - m, y - v - m * .5f, x + u * a * .92f + m, y - v + m * .8f); c.drawOval(rf, p); p.setColor(alpha(tint(k % 3 == 0 ? 0xffffe28a : 0xfff0bd3c, lt), al)); rf.offset(0, -m * .25f); c.drawOval(rf, p); }
        int n = Math.min(13, (hoard + 1) / 2); for (int k = 0; k < n; k++) { float u = ((k * 7) % 13 - 6) / 7f, top = hp * .95f * (1 - u * u), z = s * .050f; gem(c, new float[]{x + u * a, y - top * (.55f + .45f * rnd[k][2]) + z * 1.5f, z}, k, al, lt, 0, dim * .4f); }
    }
    /** Le pecore: brucano e saltellano nel prato, ognuna nella sua fila dietro al drago; se lui arriva vicino scappano, di notte dormono. */
    final class Sheep {
        final Drake body = new Drake(); final int kind; final float lane; float y; float x, z, yaw = -.6f, face = -.6f, graze, v, f = 1, squash; private double wait, drawn = -1; private int hops; private float q = 1, high, len; private boolean scared; private float calmFor; int jumps; private boolean first = true;
        Sheep(int kind, float x, float y) { this.kind = kind; this.x = x; this.y = lane = y; wait = .6 + kind * 1.1; }
        /** Inseguita: corre a balzelli verso il punto voluto, sempre un po' più avanti del drago. */
        void run(float dt, float want, float top, float row, boolean cheer) {
            float go = Math.max(-top * dt, Math.min(top * dt, (want - x) * Math.min(1, 9 * dt))); x += go; boolean moves = Math.abs(want - x) > .008f; if (moves) face = go > 0 ? -.30f : -2.84f; y += Math.max(-.03f * dt, Math.min(.03f * dt, row - y)); if (!moves) face = kind == 1 ? -.9f : -2.1f;
            if (f >= 1 && (moves || cheer)) { f = 0; jumps++; len = .27f; high = .021f; squash = .6f; } if (f < 1) { f = Math.min(1, f + dt / len); z = high * 4 * f * (1 - f); } yaw += Math.max(-11 * dt, Math.min(11 * dt, face - yaw)); graze = Math.max(0, graze - 4 * dt); squash = Math.max(0, squash - dt * 6); hops = 0; wait = 1.5; scared = true;
        }
        void step(float dt, float danger, boolean calm) {
            if (f >= 1) y += Math.max(-.006f * dt, Math.min(.006f * dt, lane - y));
            boolean near = Math.abs(danger - x) < .135f; if (calm && first) wait = 15 + Math.random() * 60; first = false;
            calmFor = near && hops == 0 ? calmFor + dt : 0; if (near && f >= 1 && (!scared || calmFor > .7f && Math.abs(danger - x) < .11f)) { scared = true; calmFor = 0; hops = 3; wait = .06 * kind; float away = x > danger ? 1 : -1; if (x + away * .12f > EAST || x + away * .12f < WEST) away = -away; v = away; }
            if (!near && hops == 0) scared = false;
            if (f < 1) { f = Math.min(1, f + dt / len); x = Math.max(Math.min(WEST, x), Math.min(Math.max(EAST, x), x + v * dt)); z = high * 4 * f * (1 - f); if (f >= 1) { z = 0; squash = 1; hops--; wait = hops > 0 ? .10 : (calm ? 40 : 2) + Math.random() * (calm ? 60 : 5); if (hops == 0) face = Math.random() < .5 ? -.75f : -2.4f; } }
            else if ((wait -= dt) <= 0) {
                if (hops == 0) { hops = 2 + (int) (Math.random() * 4); v = Math.random() < .5 ? -1 : 1; for (int k = 0; k < 2; k++) { float to = x + v * .034f * hops; boolean ok = to > WEST && to < EAST; for (Sheep o : sheep) if (o != this && Math.abs(o.x - to) < .065f) ok = false; if (ok) break; v = -v; } if (x + v * .034f * hops < WEST || x + v * .034f * hops > EAST) v = -v; }
                v = Math.signum(v) * (scared ? .125f : .075f); face = v > 0 ? -.30f : -2.84f; if (Math.abs(face - yaw) < .5f && graze < .2f) { f = 0; jumps++; len = scared ? .34f : .44f; high = (scared ? .030f : .024f) * (.85f + .3f * (float) Math.random()); }
            }
            yaw += Math.max(-7 * dt, Math.min(7 * dt, face - yaw)); squash = Math.max(0, squash - dt * 6); boolean eat = f >= 1 && hops == 0 && !near && wait > 1; graze += Math.max(-3.5f * dt, Math.min(1.6f * dt, (eat ? 1 : 0) - graze));
        }
        void draw(Canvas c, float al, int li, int hor, float dx, boolean sleepy) {
            float k = U * .066f * (.72f + .28f * Land.smooth(.755f, .80f, y)), X = w * .5f + dx + U * x, Y = h * y, up = U * z, sh = .30f * (1 - 7 * z); p.setStyle(Paint.Style.FILL); p.setColor(alpha(0x101808, .30f * (1 - 9 * z) * al)); rf.set(X - k * sh, Y - k * .06f, X + k * sh, Y + k * .07f); c.drawOval(rf, p);
            double gap = f < 1 || Math.abs(face - yaw) > .01f ? .030 : .066; if (body.bmp == null || Math.abs(t - drawn) >= gap) { drawn = t; q = Math.min(fast ? 75 : 110, k * 1.2f); float air = f < 1 ? Math.min(1, 6 * f * (1 - f)) : 0; body.sheep(q, (float) Math.cos(yaw), (float) Math.sin(yaw), kind, graze, air, f < 1 ? .30f * (1 - 2 * f) : 0, sleepy && f >= 1, t, tint(0xffffffff, Land.lerpColor(li, 0xffffff, .10f)), hor, .06f + fog * .35f); }
            float g = k / q, sy = 1 - .14f * squash + (f < 1 ? .05f : 0), sx = 1 + .10f * squash, top = (Drake.UP + .47f) * k * sy; p.setAlpha(Land.clamp((int) (al * 255))); p.setFilterBitmap(true); rf.set(X - Drake.L * k * sx, Y - up - top, X + (body.bmp.getWidth() * g - Drake.L * k) * sx, Y - up - top + body.bmp.getHeight() * g * sy); c.drawBitmap(body.bmp, null, rf, p); p.setAlpha(255);
        }
    }
    private static final float WEST = -.165f, EAST = .245f; final Sheep[] sheep = {new Sheep(0, .085f, .762f), new Sheep(1, .205f, .771f), new Sheep(2, -.045f, .779f)}; private final Sheep[] order = sheep.clone(); Sheep prey; private double flockT = -1;
    private void flock(Canvas c, float al, int li, int hor, float dx, boolean storm) {
        float dt = flockT < 0 ? 0 : (float) Math.max(0, Math.min(.1, t - flockT)); flockT = t; double cy = cyc(); boolean near = !storm && (cy > FLY - .9 || cy < .5), night = elev < -6; float danger = near ? (dgX - w * .5f - dx) / U : 99;
        double g = cy - FLY; if (!chase || storm || g < 21.5 || g > 31.6) prey = null; else if (prey == null && g < 23) for (Sheep s : sheep) if (prey == null || Math.abs(s.x - danger - .15f) < Math.abs(prey.x - danger - .15f)) prey = s;
        for (Sheep s : sheep) { if (dt > 0) { if (s == prey) s.run(dt, Math.max(-.40f, Math.min(.34f, danger + (g < 25.1 || g > 28.3 ? .165f : -.165f))), g < 23.8 ? .20f : .46f, .798f, false); else if (duel && !storm && g > -2 && bout() < 35.5) s.run(dt, new float[]{.215f, .285f, .150f}[s.kind], .30f, new float[]{.741f, .746f, .750f}[s.kind], bout() > BANNER && bout() < 32.5); else s.step(dt, danger, night || storm); } }
        boolean swap; do { swap = false; for (int i = 0; i < 2; i++) if (order[i].y > order[i + 1].y) { Sheep a = order[i]; order[i] = order[i + 1]; order[i + 1] = a; swap = true; } } while (swap); for (Sheep s : order) s.draw(c, al, li, hor, dx, night); // le più vicine davanti
    }
    private void loot(Canvas c, float al, int li, int hor, float dx, float dim, boolean storm) {
        double turn = clock() / (FLY + STAY), cy = cyc(); int n = (int) turn; if (n != drawn) { drawn = n; duel = false; held = 0; if (trial && !wanted) trial = false; orb = Math.random() < rare; chase = !orb && elev > -6 && Math.random() < herd; } int lt = Land.lerpColor(li, 0xffffff, .25f + .25f * dim);
        for (int k = 0; k < 4; k++) { boolean magic = orb && !storm && k == n % 2 * 2 + 1; if (magic && !passing(cy)) heist(c, al, li, hor, dx, dim, cy - FLY, cy, LOOT[k]); double since = !magic && !storm && !duel && k / 2 == n % 2 ? cy - FLY - (k % 2 == 0 ? GRAB1 : GRAB2) : -1; boolean before = n > 0 && k / 2 == (n - 1) % 2; float in = before && !skipped ? Land.smooth(24, 26, (float) cy) : magic ? 1 - Land.smooth(25, 26.5f, (float) cy) : 1, x = w * .5f + U * LOOT[k][0] + dx, y = h * LOOT[k][1], z = since >= 0 ? 0 : U * .0165f * in;
            if (z > U * .001f) { p.setStyle(Paint.Style.FILL); p.setColor(alpha(0x101808, .22f * al * in)); rf.set(x - z, y - z * .2f, x + z, y + z * .25f); c.drawOval(rf, p); gem(c, new float[]{x, y, z}, k + 1, al, lt, 0, dim); } }
    }
    /** Passeggiata da una gemma all'altra: riempie {x, y, direzione, testa giù, passo, fase del passo} al secondo s dall'atterraggio. */
    private final float[] stroll = new float[8]; private float launch, launchV; // da dove e a che velocità spicca il volo
    private void stroll(double s, float idle, int n) {
        float a = U * LOOT[n % 2 * 2][0] - dgS * .80f, ay = h * (LOOT[n % 2 * 2][1] + .004f), b = U * LOOT[n % 2 * 2 + 1][0] + dgS * .80f, by = h * (LOOT[n % 2 * 2 + 1][1] + .004f), g = h * .808f, rt = -.22f, lf = -2.92f;
        float mid = chestX - dgBase, c1 = mid + dgS * .74f, c2 = mid - dgS * .74f; float[][] k = {{0, -U * .07f, g, rt}, {1, 0, g, rt}, {2.3f, 0, g, rt}, {5.5f, a, ay, rt}, {7.5f, a, ay, rt}, {8.6f, a, ay, lf}, {11.6f, c1, g, lf}, {13.2f, c1, g, lf}, {16.6f, b, by, lf}, {18.6f, b, by, lf}, {19.8f, b, by, rt}, {22.2f, c2, g, rt}, {23.8f, c2, g, rt}, {26.1f, U * .33f, g, rt}, {26.8f, U * .33f, g, lf}, {29.7f, -U * .31f, g, lf}, {30.4f, -U * .31f, g, rt}, {32, -U * .10f, g, rt}}; // alla fine una galoppata nel prato e la rincorsa per il decollo
        if (chase) k = new float[][]{k[0], k[1], k[2], k[3], k[4], k[5], k[6], k[7], k[8], k[9], k[10], k[11], k[12], {25.6f, U * .22f, g, rt}, {26.1f, U * .22f, g, lf}, {28.7f, -U * .31f, g, lf}, {29.2f, -U * .31f, g, rt}, {32, -U * .03f, g, rt}}; // dietro alla pecorella, avanti e indietro, e poi su in volo
        if (orb) { float z = (float) CHASE; k = new float[][]{k[0], k[1], k[2], k[3], k[4], k[5], k[6], {13.1f, c1, g, lf}, {13.7f, c1, g, rt}, {15.9f, U * .235f, h * .792f, rt}, {16.6f, U * .235f, h * .792f, lf}, {20.2f, b, by, lf}, {18.6f + z, b, by, lf}, {19.8f + z, b, by, rt}, {22.2f + z, c2, g, rt}, {23.8f + z, c2, g, rt}, {30.4f, c2, g, rt}, {32, U * .10f, g, rt}}; } // insegue il ladro, poi raccoglie la sfera
        if (duel) k = new float[][]{k[0], k[1], k[2], {4.6f, U * .17f, g, rt}, {5.3f, U * .17f, g, lf}, {9.75f, U * .17f, g, lf}, {10.75f, -U * .095f, g, lf}, {11.4f, -U * .10f, g, lf}, {12.3f, U * .17f, g, lf}, {duelWin ? 33.6f : 36.2f, U * .17f, g, lf}, {duelWin ? 36.8f : 39.2f, -U * .27f, g, lf}, {duelWin ? 37.4f : 39.5f, -U * .27f, g, rt}, {39.8f, -U * .27f, g, rt}, {42, -U * .01f, g, rt}};
        int i = 0; while (i < k.length - 2 && s >= k[i + 1][0]) i++; float[] p0 = k[i], p1 = k[i + 1]; float go = p1[1] - p0[1], lin = (float) Math.max(0, Math.min(1, (s - p0[0]) / (p1[0] - p0[0]))), f = i == 0 ? lin * (2 - lin) : i == k.length - 2 ? lin * lin : Land.smooth(p0[0], p1[0], (float) s); boolean off = i == k.length - 2; if (s >= 0) { launch = k[k.length - 1][1]; launchV = 2 * (launch - k[k.length - 2][1]) / (k[k.length - 1][0] - k[k.length - 2][0]); } stroll[0] = p0[1] + go * f; stroll[1] = p0[2] + (p1[2] - p0[2]) * f; stroll[2] = p0[3] + (p1[3] - p0[3]) * f;
        double e = s - (s > 15 ? grab2() - 1 : 5.5), o = s - (s > 18 ? drop2() - .7 : 11.6); stroll[3] = dip(e) + curve(o, OK, OV); stroll[6] = nose(e) + curve(o, OK, ON); boolean fastLeg = Math.abs(go) > 1 && (orb ? s > 13.7 && s < 20.2 || off : duel ? off || s > 9.75 && s < 10.75 || s > (duelWin ? 33.6 : 36.2) : s > 23.8); stroll[7] = fastLeg ? Math.min(1, off ? 5 * lin : 7 * lin * (1 - lin)) : 0; stroll[4] = Math.abs(go) > 1 || p0[3] != p1[3] ? Math.min(1, off ? 5 * lin : i == 0 ? 3 * (1 - lin) : 6 * lin * (1 - lin)) : 0; stroll[5] = (float) ((Math.abs(go) > 1 ? Math.abs(go) * f / dgS : Math.abs(p1[3] - p0[3]) * f * .35) * 2 * Math.PI / (fastLeg ? 1.25 : .44)); if (duel && s >= 0) brawl(s);
    }
    /** La sfida, dalla parte del drago: ruggisce, schiva con un balzo, carica a testa bassa, sputa fuoco, colpisce con la coda, si alza in volo e piomba giù. */
    private float lift, spread, rear, jawD;
    private static float hit(double s, double at) { return s <= at - .05 || s >= at + .6 ? 0 : s < at + .09 ? Land.smooth((float) at - .05f, (float) at + .09f, (float) s) : 1 - Land.smooth((float) at + .09f, (float) at + .6f, (float) s); }
    private static float[] q(double... a) { float[] o = new float[a.length]; for (int i = 0; i < o.length; i++) o[i] = (float) a[i]; return o; }
    private void brawl(double s) {
        float roar = curve(s, q(5.5, 6, 6.9, 7.2), q(0, 1, 1, 0)), blows = hit(s, 14.5) + hit(s, 15.05) + 1.3f * hit(s, 15.6), bolt = hit(s, 8.75), air = curve(s, q(18.35, 19, 20.9, 21.15), q(0, 1, 1, 0)), win = duelWin ? curve(s, q(27.2, 27.9, 31, 31.8), q(0, 1, 1, 0)) : 0, lost = duelWin ? 0 : curve(s, q(26, 26.5, 33.5, 35.5), q(0, 1, .8, 0)), spit = hit(s, 7.95) + hit(s, 18.98) + hit(s, 19.63) + hit(s, 20.28);
        stroll[3] = -.26f * roar - .28f * bolt - .30f * win + .78f * lost - .24f * blows + curve(s, q(7.05, 7.25, 7.4, 8.05), q(0, .3, -.1, 0)) + curve(s, q(9.35, 9.75, 10.72, 11, 11.5), q(0, .42, .46, -.34, 0)) + curve(s, q(12.25, 12.6, 12.85, 14, 14.3), q(0, -.26, .22, .24, 0)) + .12f * air + curve(s, q(21.05, 21.2, 21.8), q(0, .45, 0)) + curve(s, q(21.95, 22.3, 22.6, 26, 26.3), q(0, -.24, .14, .20, 0));
        stroll[6] = -.50f * roar + .35f * bolt - .60f * win + .45f * lost - .32f * blows + curve(s, q(9.35, 9.75, 10.72, 11, 11.5), q(0, .5, .5, -.6, 0)) + curve(s, q(12.25, 12.6, 12.85, 14, 14.3), q(0, -.3, .30, .30, 0)) + .50f * air - .2f * spit;
        jawD = Math.min(1, roar + .5f * bolt + win + .6f * blows + spit + curve(s, q(12.6, 12.75, 14, 14.2), q(0, 1, 1, 0)) + curve(s, q(22.35, 22.6, 26, 26.3), q(0, 1, 1, 0)) + .4f * curve(s, q(9.6, 9.9, 10.9, 11.2), q(0, 1, 1, 0)));
        lift = U * (curve(s, q(7.2, 7.55, 8), q(0, .075, 0)) + curve(s, q(11.45, 11.85, 12.3), q(0, .045, 0)) + .105f * air + (duelWin ? 0 : curve(s, q(26, 26.3, 26.7), q(0, .05, 0))));
        spread = Math.min(1, curve(s, q(7.15, 7.35, 7.9, 8.2), q(0, 1, .8, 0)) + .8f * roar + curve(s, q(11.3, 11.6, 12.2, 12.5), q(0, 1, .8, 0)) + curve(s, q(18.1, 18.4, 21.1, 21.6), q(0, 1, 1, 0)) + .85f * win + curve(s, q(25.95, 26.1, 26.8, 27.2), q(0, .9, .6, 0))); rear = .10f * roar + .22f * win + .16f * curve(s, q(18.3, 18.6, 20.8, 21.1), q(0, 1, .5, 0)) + .14f * bolt + .12f * blows - .05f * lost;
        stroll[0] += U * (.024f * bolt + .010f * Land.smooth(14.5f, 14.6f, (float) s) + .010f * Land.smooth(15.05f, 15.15f, (float) s) + .015f * Land.smooth(15.6f, 15.7f, (float) s) - .035f * Land.smooth(17.6f, 18.3f, (float) s) + .018f * curve(s, q(22.6, 25.8, 26.8, 27.6), q(0, 1, 1, 0)) + curve(s, q(16.1, 16.6, 17.2), q(0, -.022, 0)) + (duelWin ? 0 : curve(s, q(26, 26.7, 33, 35), q(0, .050, .045, 0))));
        stroll[2] += (float) (2 * Math.PI) * Land.smooth(16.15f, 17.05f, (float) s); if (s > 16.1 && s < 17.1) { stroll[4] = .8f; stroll[5] = (float) (s * 9); } if (lift > 0) stroll[4] = 0; // il giro su sé stesso, con la coda tesa
    }
    /** Raccolta in due secondi: si tira un po' indietro, scende, afferra (a 1 s), rialza la testa di scatto e si avvia con la gemma in bocca. */
    private static float curve(double s, float[] k, float[] v) { if (s <= k[0] || s >= k[k.length - 1]) return 0; int i = 0; while (s >= k[i + 1]) i++; return v[i] + (v[i + 1] - v[i]) * Land.smooth(k[i], k[i + 1], (float) s); }
    private static final float[] DK = {0, .28f, .92f, 1.10f, 1.52f, 2.0f}, DV = {0, -.16f, 1, 1.02f, -.20f, 0}, NV = {0, -.10f, .95f, .85f, -.62f, 0};
    private static final float[] OK = {0, .55f, .80f, 1.15f, 1.6f}, OV = {0, .50f, .46f, -.06f, 0}, ON = {0, .62f, .66f, -.18f, 0}; // china la testa sullo scrigno e lascia cadere
    private static float dip(double s) { return curve(s, DK, DV); }
    private static float nose(double s) { return curve(s, DK, NV); }
    private void facet(Canvas c, int col, float al, float... q) { Path t = new Path(); t.moveTo(q[0], q[1]); for (int i = 2; i < q.length; i += 2) t.lineTo(q[i], q[i + 1]); t.close(); p.setColor(alpha(col, al)); c.drawPath(t, p); }
    /** Drago viola, disegnato da Drake: gira attorno al castello, passandoci anche dietro, e si vede di fianco, di fronte e di schiena. */
    private final Drake drake = new Drake(); boolean fast; private double drakeT = -1; // fast: 60 fotogrammi, drago un po' meno fitto per stare nei tempi
     private float drakeQ = 1; float dgX, dgY; private float dgS, dgC, dgN, rest; private final float[] pj = new float[3];
    private float[] at(float a, float u, float l) { float near = -a * dgN + l * dgC; pj[0] = dgX + (a * dgC + l * dgN) * dgS; pj[1] = dgY - (u - near * .17f) * dgS; pj[2] = near; return pj; } // avanti, su, di lato
    private float lastStep; /** Traiettoria morbida in JOIN secondi, che parte e arriva con la velocità data. */
    private static float arc(float s, float a, float va, float b, float vb) { float s2 = s * s, s3 = s2 * s, k = (float) JOIN; return (2 * s3 - 3 * s2 + 1) * a + (s3 - 2 * s2 + s) * va * k + (3 * s2 - 2 * s3) * b + (s3 - s2) * vb * k; }
    /** La libellula che accompagna il drago: gli sta sempre al fianco, vicino alla spalla, e lascia una scia di luce. Disegno originale. */
    private static final int TAIL = 46; private final float[] tx = new float[TAIL], ty = new float[TAIL]; private final double[] tt = new double[TAIL]; private int tn; private double buzzT = -1; float bugX, bugY; private float bugV, bugW;
    private void bugStep(float cx, float cy, float s) {
        float side = Math.abs(dgN), gx = cx + s * (dgC * (-.20f + .07f * (float) Math.sin(t * 1.3)) + .62f * side * Math.signum(dgN) + .03f * (float) Math.sin(t * 3.7)), gy = cy - s * (.74f - .22f * side + .05f * (float) Math.sin(t * 2.1) + .025f * (float) Math.sin(t * 5.3)); double dt = t - buzzT; if (dt == 0) return; if (dt < 0 || dt > .5 || buzzT < 0) { bugX = gx; bugY = gy; bugV = bugW = 0; tn = 0; } else { float k = 1 - (float) Math.exp(-dt * 11), ox = bugX, oy = bugY; bugX += (gx - bugX) * k; bugY += (gy - bugY) * k; float m = (float) Math.min(1, dt * 8); bugV += ((bugX - ox) / (float) dt - bugV) * m; bugW += ((bugY - oy) / (float) dt - bugW) * m; } buzzT = t;
        if (tn == 0 || t - tt[0] >= .032) { System.arraycopy(tx, 0, tx, 1, TAIL - 1); System.arraycopy(ty, 0, ty, 1, TAIL - 1); System.arraycopy(tt, 0, tt, 1, TAIL - 1); tx[0] = bugX; ty[0] = bugY; tt[0] = t; tn = Math.min(TAIL, tn + 1); }
    }
    private void bug(Canvas c, float dx, float s, float al, int li) {
        float X = bugX + dx, Y = bugY, px = X, py = Y; p.setShader(null); p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < tn; i++) { float f = (float) ((t - tt[i]) / 1.45); if (f >= 1) break; float x = tx[i] + dx, y = ty[i], k = (1 - f) * (1 - f); p.setColor(alpha(Land.lerpColor(0xff5fa8, 0xffb347, f), .42f * k * al)); p.setStrokeWidth(s * (.030f + .105f * (1 - f))); c.drawLine(px, py, x, y, p); p.setColor(alpha(0xfff6d8, .85f * k * al)); p.setStrokeWidth(s * (.008f + .036f * (1 - f))); c.drawLine(px, py, x, y, p); px = x; py = y; }
        p.setStyle(Paint.Style.FILL); for (int i = 2; i < tn; i += 3) { float f = (float) ((t - tt[i]) / 1.45); if (f >= 1) break; int id = (int) Math.round(tt[i] / .032); float r = rnd[Math.floorMod(id, 20)][0], q = rnd[Math.floorMod(id, 20)][1]; glow(c, tx[i] + dx + (r - .5f) * s * .32f * f, ty[i] + s * (.30f * f * f + (q - .5f) * .2f * f), s * (.05f + .05f * r) * (1.2f - f), i % 2 == 0 ? 0xffe28a : 0xff8cc4, .95f * (1 - f) * al); } // scintille che cadono piano
        glow(c, X, Y, s * (.40f + .03f * (float) Math.sin(t * 7)), 0xff7ab8, .50f * al); float z = s * .36f, dir = bugV + dgC * s * .15f >= 0 ? 1 : -1, lean = Math.max(-28, Math.min(28, bugW / s * 14 * dir)) - 10; int day = Land.lerpColor(li, 0xffffff, .55f);
        c.save(); c.translate(X, Y); c.scale(dir, 1); c.rotate(lean);
        for (int k = 0; k < 4; k++) { float beat = (float) Math.sin(t * 47 + (k & 1) * 1.6), an = (k < 2 ? -62 : -112) + 26 * beat * (k % 2 == 0 ? 1 : -1); c.save(); c.translate(z * (k < 2 ? .10f : .0f), -z * .07f); c.rotate(an); p.setColor(alpha(tint(0xffe6fbff, day), (k % 2 == 0 ? .78f : .50f) * al)); rf.set(0, -z * .085f, z * (k < 2 ? .66f : .56f), z * .085f); c.drawOval(rf, p); c.restore(); } // quattro ali velate
        int body = tint(0xffe0457f, day), pale = tint(0xffffc36b, day); for (int k = 6; k >= 0; k--) { p.setColor(alpha(k % 2 == 0 ? body : pale, al)); float u = k / 6f; c.drawCircle(-z * (.10f + .62f * u), z * (.02f + .10f * u * u), z * (.085f - .040f * u), p); } // coda ad anelli
        p.setColor(alpha(body, al)); rf.set(-z * .12f, -z * .11f, z * .17f, z * .11f); c.drawOval(rf, p); c.drawCircle(z * .24f, -z * .02f, z * .105f, p); p.setColor(alpha(tint(0xfffdfdf4, day), al)); c.drawCircle(z * .285f, -z * .06f, z * .068f, p); p.setColor(alpha(0x2a1030, al)); c.drawCircle(z * .305f, -z * .06f, z * .036f, p); c.restore();
    }
    private static final double BOUT = 7.4; // un gruppo di battiti e la planata che segue
    /** 1 nel mezzo del volo, 0 vicino a decollo e atterraggio: lì la rotta è quella prevista. */
    private static float roam(double fl, double left) { return Land.smooth((float) JOIN, (float) JOIN + 6, (float) fl) * Land.smooth((float) JOIN, (float) JOIN + 6, (float) left); }
    private void dragon(Canvas c, float al, int li, int hor, float dx, boolean front) {
        // piccolo rispetto al castello, un po' più grande quando scende vicino; due giri in volo, poi scende davanti al castello, raccoglie due gemme e riparte
        double fly = FLY, cy = cyc(), fl = Math.min(cy, fly), left = fly - fl; float up = Land.smooth(0, (float) JOIN, (float) fl), down = 1 - Land.smooth(0, (float) JOIN, (float) left);
        double th = fl < JOIN ? -.22 + 1.17 * up : left < JOIN ? 4 * Math.PI - .95 + .73 * down : .95 + .2 * (fl - JOIN) + roam(fl, left) * (.20 * Math.sin((fl - JOIN) * .47) + .05 * Math.sin((fl - JOIN) * 1.13)); float land = Math.max(1 - Land.smooth(0, 5.4f, (float) fl), 1 - Land.smooth(0, 5.4f, (float) left)); rest = Math.max(1 - Land.smooth(.05f, .8f, (float) fl), 1 - Land.smooth(0, 1.1f, (float) left)); if (cy >= fly) { land = 1; rest = 1; }
        float g0 = (float) (cy - fly), wide = cy < fly ? 1 : Math.max(1 - Land.smooth(.1f, 1, g0), Land.smooth((float) STAY - 1, (float) STAY - .2f, g0)), climb = cy < fly ? Land.smooth(0, .5f, (float) fl) * (1 - Land.smooth(3.4f, 5.4f, (float) fl)) : 0, glide = cy < fly ? Land.smooth(6, 4.6f, (float) left) : 1; // salita e planata
        float pc = (float) Math.cos(th), ps = (float) Math.sin(th); if (pc > 0 != front) return; float idle = -(float) (.62 + .38 * Math.sin(t * .45)); double yaw = th; dgC = (float) Math.cos(yaw); dgN = (float) Math.sin(yaw);
        // battiti a gruppi: qualche colpo d'ala per salire, poi plana ad ali tese e scende un po'
        double beat = t * 6.2 + 4 * Math.PI * Land.smooth(0, 5, (float) cy), ph = beat + .38 * Math.sin(beat); int bout = (int) Math.max(0, (fl - 4) / BOUT); float bp = (float) (fl - 4 - bout * BOUT), flapFor = 3.2f + 1.5f * (float) Math.abs(Math.sin(bout * 2.4 + 1)), work = fl < 5.4 ? 1 : Land.smooth(0, .8f, bp) * (1 - Land.smooth(flapFor, flapFor + .9f, bp)), rise = bp < flapFor ? bp / flapFor : 1 - (bp - flapFor) / (float) (BOUT - flapFor), slope = (bp < flapFor ? .17f : -.13f) * 4 * rise * (1 - rise) * (1 - land); if (cy >= fly) work = 1;
        float coast = cy < fly ? glide : g0 < 2 ? 1 : 0, amp = (work * (1 + .15f * climb) * (1 - coast) + .22f * coast) * wide, hold = ((1 - work) * (.26f + .05f * (float) Math.sin(t * 1.9)) * (1 - coast) + .30f * coast) * wide, flap = amp * (float) Math.sin(ph) + hold, tipFlap = amp * (float) Math.sin(ph - .75) + hold, upstroke = cy < fly ? .24f * amp * (float) Math.max(0, Math.cos(ph)) : 0, lean = (1 - land) * (.27f + .10f * (float) Math.sin(fl * .47)), far = (1 - pc) / 2, gy = h * .808f; dgS = U * .076f * (1.10f - .40f * far) * (1 + .22f * land); dgBase = w * .5f + dx; dgX = dgBase + w * .38f * ps * (1 + .09f * roam(fl, left) * (float) Math.sin(fl * .31)); if (fl < JOIN) dgX = dgBase + arc((float) (fl / JOIN), launch, launchV, w * .38f * .8134f, w * .0442f); else if (left < JOIN && cy < fly) dgX = dgBase + arc((float) (1 - left / JOIN), -w * .38f * .8134f, w * .0442f, -U * .07f, U * .14f); if (chestX == 0) chestX = dgBase; lift = spread = rear = jawD = 0; stroll(duel ? bout() : cy - fly, idle, (int) (clock() / (fly + STAY))); if (cy >= fly) { dgX = w * .5f + dx + stroll[0]; gy = stroll[1]; dgC = (float) Math.cos(stroll[2]); dgN = (float) Math.sin(stroll[2]); } if (spread > 0) { wide = Math.max(wide, spread); float up9 = lift > 0 ? 1.15f : .35f; flap = spread * (up9 * (float) Math.sin(t * 9) + .25f); tipFlap = spread * (up9 * (float) Math.sin(t * 9 - .75) + .25f); } float soar = Land.smooth(U * .02f, U * .08f, lift); rest = Math.min(rest, 1 - .8f * soar); float air = h * (.560f - .050f * far + .022f * (float) Math.sin(th * 2.3 + 1)) - h * .020f * (rise * rise * (3 - 2 * rise) - .5f) - (float) Math.cos(ph) * amp * dgS * (.05f + .07f * climb); dgY = air + (gy - dgS * .47f - air) * land + rest * (float) Math.sin(t * 1.7) * dgS * .008f - lift - soar * dgS * .03f * (float) Math.sin(t * 9 + 2); int lt = Land.lerpColor(li, 0xffffff, .10f); float keep = fog;
        if (t - hopT < 3.2) { float a = (float) (t - hopT), m = Land.smooth(0, 3.2f, a), ease = a - a * a / 6.4f; dgX = (hop[0] + hop[5] * ease + dx) * (1 - m) + dgX * m; dgY = (hop[1] + hop[6] * ease) * (1 - m) + dgY * m; dgS = hop[2] * (1 - m) + dgS * m; double y0 = Math.atan2(hop[4], hop[3]), y1 = Math.atan2(dgN, dgC), dy = Math.IEEEremainder(y1 - y0, 2 * Math.PI); yaw = y0 + dy * m; dgC = (float) Math.cos(yaw); dgN = (float) Math.sin(yaw); }
        else { float[] o = hop; float q9 = (float) (t - seenT); if (q9 > .001f) { if (q9 < .3f) { o[5] = (dgX - dx - o[0]) / q9; o[6] = (dgY - o[1]) / q9; } else o[5] = o[6] = 0; seenT = t; o[0] = dgX - dx; o[1] = dgY; o[2] = dgS; o[3] = dgC; o[4] = dgN; } } // dove si trova adesso, per quando dovrà cambiare rotta
        bugStep(dgX - dx, dgY, dgS);
        if (land > .3f) { float a = (land - .3f) / .7f, z = dgS * (.35f + .25f * a) * (1 - .35f * soar); p.setStyle(Paint.Style.FILL); p.setColor(alpha(0x101808, .30f * a * al)); rf.set(dgX - z, gy - z * .16f, dgX + z, gy + z * .20f); c.drawOval(rf, p); }
        if (cy >= fly && stroll[7] > .05f) { float dir = Math.signum(dgC); for (int k = 0; k < 9; k++) { float f = (float) ((t * 2.1 + k / 9.0) % 1), r = dgS * (.05f + .13f * f); p.setStyle(Paint.Style.FILL); p.setColor(alpha(tint(0xfff0e6cc, lt), .42f * (1 - f) * stroll[7] * al)); c.drawCircle(dgX - dir * dgS * (.15f + 1.15f * f + .25f * (float) Math.sin(k * 2.3)), gy - r * .6f - dgS * .10f * f, r, p); } } // polvere
        float q = Math.min(fast ? 100 : 180, dgS), zq = dgS / q; if (Math.abs(t - drakeT) > (fast ? .012 : .027) || drake.bmp == null) { drakeT = t; drake.pose(stroll[3], stroll[6], stroll[4], stroll[5], cy >= fly ? stroll[7] : 0); if (cy < .45) drake.pose(0, 0, 1 - (float) cy / .45f, lastStep, 1 - (float) cy / .45f); else lastStep = stroll[5]; drake.wings(.46f * climb + (cy < fly ? .05f + slope - .16f * Land.smooth(5.6f, 4, (float) left) + .42f * Land.smooth(1.5f, .4f, (float) left) : .36f * (1 - Land.smooth(0, .5f, g0)) + .10f * Land.smooth((float) STAY - .5f, (float) STAY, g0) + rear), wide); double j9 = cy - fly - 18.4; drake.jaw = Math.max(jawD, orb && j9 > 0 && j9 < 2.2 ? (float) Math.sin(j9 / 2.2 * Math.PI) : 0); drake.flight(tipFlap, upstroke, lean); drake.draw(q, dgC, dgN, flap, rest, t, tint(0xffffffff, lt), hor, .04f + .16f * far + keep * .35f, al); drakeQ = q; } zq = dgS / drakeQ; p.setAlpha(255); p.setShader(null); p.setFilterBitmap(true); rf.set(dgX - Drake.L * dgS, dgY - Drake.UP * dgS, dgX - Drake.L * dgS + drake.bmp.getWidth() * zq, dgY - Drake.UP * dgS + drake.bmp.getHeight() * zq); p.setColor(0xffffffff); c.drawBitmap(drake.bmp, null, rf, p);
        for (int k = 0; k < 2 && cy >= fly && !duel; k++) { double g = cy - fly; if (g < (k == 0 ? GRAB1 : grab2()) || g >= (k == 0 ? DROP1 : drop2())) continue; boolean magic = orb && k == 1; float x = dgX + drake.mouth[0] * dgS, y = dgY + drake.mouth[1] * dgS, r = U * (magic ? .019f : .0165f), dim = Math.max(0, 1 - Color.green(li) / 255f); // in bocca fino allo scrigno
            dropX = x; dropY = y; if (magic) orb(c, x, y, r, al, dim); else gem(c, new float[]{x, y + r * 1.25f, r}, drawn % 2 * 2 + k + 1, al, lt, 0, dim); }
        double b = cy - fly - 18.4 + 9; if (orb && b > 9 && b < 11.2) /* fuoco solo contro il ladro */ { float f = (float) Math.sin((b - 9) / 2.2 * Math.PI); for (int k = 0; k < 12; k++) { float d = (float) ((t * 1.9 + k / 12.0) % 1); at(.76f + .95f * d * f, .43f + .05f * (float) Math.sin(t * 9 + k * 2) * d, .05f * (float) Math.sin(k * 2.4) * d); glow(c, pj[0], pj[1], dgS * (.05f + .19f * d) * (1 + pj[2] * .2f), k % 3 == 0 ? 0xfff0a0 : k % 3 == 1 ? 0xffb040 : 0xff6a28, .95f * f * (1 - d) * al); } }
        bug(c, dx, dgS, al, li);
        p.setStyle(Paint.Style.FILL);
    }
    private void campfire(Canvas c, float x, float y, float a) {
        float fl = .86f + .09f * (float) Math.sin(t * 9.1) + .07f * (float) Math.sin(t * 14.7 + 1); glow(c, x, y - U * .012f, U * .34f * fl, 0xff8a30, .42f * a); glow(c, x, y - U * .014f, U * .085f * fl, 0xffc060, .75f * a);
        for (int k = 0; k < 5; k++) { float s = U * (.017f + .007f * (float) Math.sin(t * (7 + k) + k * 2)) * (k < 2 ? 1.25f : .8f), dx = (k - 2) * U * .0062f, sw = (float) Math.sin(t * (4 + k) + k) * U * .004f + wind * U * .006f; Path q = new Path(); q.moveTo(x + dx - s * .30f, y); q.quadTo(x + dx - s * .30f, y - s * .7f, x + dx + sw, y - s * 1.7f); q.quadTo(x + dx + s * .32f, y - s * .7f, x + dx + s * .30f, y); q.close(); p.setColor(alpha(k % 2 == 0 ? 0xffb03a : 0xffe79a, .9f * a)); c.drawPath(q, p); }
        for (int i = 0; i < 8; i++) { float[] r = rnd[i + 40]; float f = (float) ((t * (.35 + .3 * r[0]) + r[1]) % 1); p.setColor(alpha(0xffb050, a * (1 - f) * .9f)); c.drawCircle(x + (float) Math.sin(t * 2 + r[2] * 6) * U * .012f + (r[3] - .5f) * U * .02f + wind * U * .05f * f, y - U * (.03f + .10f * f), U * .0016f, p); }
    }
    /** Carovana di cammelli che passa piano davanti all'oasi. */
    private void caravan(Canvas c, Land l, float al, int li, int hor, float x0) {
        float s = U * .105f, a = al * Land.smooth(-7, -3, elev); double f = (t / 260 + .46) % 1; float lead = (float) (-.12 + 1.5 * f) * l.lw; p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
        for (int i = 0; i < 4; i++) { float fx = lead - i * s * 1.75f; if (fx < -s * 2 || fx > l.lw + s * 2) continue; float y = trail(fx / l.lw), x = fx + x0; camel(c, a, li, hor, x, y, s * (i == 3 ? .78f : 1), i); if (i < 3) { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(s * .018f); p.setColor(fc(0xff5a4634, li, hor, a * .8f)); Path q = new Path(); q.moveTo(x - s * .42f, y - s * .72f); q.quadTo(x - s * .72f, y - s * .55f, x - s * 1.02f, y - s * .88f); c.drawPath(q, p); p.setStyle(Paint.Style.FILL); } }
        float mx = lead + s * 1.35f, my = trail(mx / l.lw), st = (float) Math.sin(t * 2.6) * s * .10f; mx += x0; p.setStyle(Paint.Style.STROKE); p.setColor(fc(0xff4a3a34, li, hor, a)); p.setStrokeWidth(s * .05f); c.drawLine(mx, my - s * .3f, mx + st, my, p); c.drawLine(mx, my - s * .3f, mx - st, my, p); p.setStyle(Paint.Style.FILL); // guida a piedi
        Path q = new Path(); q.moveTo(mx - s * .05f, my - s * .66f); q.lineTo(mx + s * .05f, my - s * .66f); q.lineTo(mx + s * .12f, my - s * .16f); q.lineTo(mx - s * .12f, my - s * .16f); q.close(); p.setColor(fc(0xff3f6590, li, hor, a)); c.drawPath(q, p); p.setColor(fc(0xffa8714e, li, hor, a)); c.drawCircle(mx + s * .015f, my - s * .73f, s * .062f, p); p.setColor(fc(0xfff2ead8, li, hor, a)); rf.set(mx - s * .080f, my - s * .84f, mx + s * .075f, my - s * .72f); c.drawOval(rf, p);
    }
    private float trail(float x) { return h * (.826f + .005f * (float) Math.sin(x * 7 + 1)); }
    private void camel(Canvas c, float a, int li, int hor, float x, float y, float s, int i) {
        int col = i % 2 == 0 ? 0xffa8744a : 0xff946240; double ph = t * 2.1 + i * 1.3; float bob = (float) Math.sin(ph * 2) * s * .010f; p.setStyle(Paint.Style.STROKE);
        for (int k = 0; k < 4; k++) { float hx = x + s * (k < 2 ? -.27f : .24f) + (k % 2) * s * .05f, sw = (float) Math.sin(ph + (k % 2) * Math.PI + (k < 2 ? .5 : 0)) * s * .11f; p.setColor(fc(Land.mul(col, k % 2 == 0 ? .70f : .92f), li, hor, a)); p.setStrokeWidth(s * .065f); Path q = new Path(); q.moveTo(hx, y - s * .52f); q.lineTo(hx + sw * .5f + s * .01f, y - s * .27f); q.lineTo(hx + sw, y - Math.max(0, (float) Math.cos(ph + (k % 2) * Math.PI)) * s * .03f); c.drawPath(q, p); }
        p.setColor(fc(col, li, hor, a)); p.setStrokeWidth(s * .10f); Path n = new Path(); n.moveTo(x + s * .32f, y - s * .60f + bob); n.cubicTo(x + s * .52f, y - s * .48f + bob, x + s * .56f, y - s * .70f + bob, x + s * .60f, y - s * .96f + bob); c.drawPath(n, p); p.setStrokeWidth(s * .025f); c.drawLine(x - s * .40f, y - s * .62f, x - s * .45f, y - s * .36f, p); p.setStyle(Paint.Style.FILL);
        Path b = new Path(); b.moveTo(x - s * .42f, y - s * .58f + bob); b.quadTo(x - s * .36f, y - s * .74f + bob, x - s * .16f, y - s * .76f + bob); b.quadTo(x - s * .02f, y - s * 1.02f + bob, x + s * .10f, y - s * .76f + bob); b.quadTo(x + s * .32f, y - s * .76f + bob, x + s * .38f, y - s * .56f + bob); b.quadTo(x + s * .24f, y - s * .42f + bob, x, y - s * .43f + bob); b.quadTo(x - s * .34f, y - s * .42f + bob, x - s * .42f, y - s * .58f + bob); b.close(); c.drawPath(b, p);
        rf.set(x + s * .54f, y - s * 1.06f + bob, x + s * .80f, y - s * .93f + bob); c.drawOval(rf, p); p.setColor(fc(i % 2 == 0 ? 0xffb3342e : 0xff2f6f86, li, hor, a)); rf.set(x - s * .20f, y - s * .86f + bob, x + s * .14f, y - s * .50f + bob); c.drawRoundRect(rf, s * .07f, s * .07f, p); p.setColor(fc(0xffe2b64a, li, hor, a)); c.drawRect(x - s * .20f, y - s * .60f + bob, x + s * .14f, y - s * .565f + bob, p);
    }
    private void beacon(Canvas c, float x, float y, float a) { // fascio del faro che gira lento
        glow(c, x, y, U * .10f, 0xfff0b8, .8f * a); p.setColor(alpha(0xfffbe0, a)); c.drawCircle(x, y, U * .007f, p);
        double an = t * .55; for (int k = 0; k < 2; k++) { float e = (float) Math.cos(an + k * Math.PI), len = U * 1.3f * e, sp = U * (.02f + .10f * Math.abs(e)); if (Math.abs(e) < .06f) continue;
            p.setAlpha(255); p.setShader(new LinearGradient(x, y, x + len, y, alpha(0xfff0c0, .30f * a), 0x00fff0c0, Shader.TileMode.CLAMP)); Path q = new Path(); q.moveTo(x, y); q.lineTo(x + len, y - sp); q.lineTo(x + len, y + sp * .7f); q.close(); c.drawPath(q, p); p.setShader(null); }
    }

    private void water(Canvas c, Land l, float al, int li, int hor, int mid, float x0, float px, float[] par, float[] hz, float wet, Astro a, float clear, float dayl) {
        boolean lake = l.kind == Land.LAGO || l.kind == Land.GIAPPONE || l.kind == Land.CASCATA; float y0 = l.waterY, y1 = h * .93f, hh = y1 - y0;
        int far = Land.lerpColor(hor, tint(0xff4f8fae, li), lake ? .30f : .42f), near = Land.lerpColor(mid, tint(lake ? 0xff1f5a66 : 0xff1c6f8c, li), .62f);
        p.setAlpha(255); p.setShader(new LinearGradient(0, y0, 0, y1, alpha(far, al), alpha(near, al), Shader.TileMode.CLAMP)); c.drawRect(0, y0, w, y1, p); p.setShader(null);
        if (lake) { // riflesso dei piani, a strisce che ondeggiano
            int n = 16; float amp = U * (.002f + .010f * wind + .006f * rain), vis = .62f * (1 - .45f * Math.min(1, wind)) * (1 - .4f * rain);
            for (int i = 0; i < 3; i++) {
                p.setColorFilter(light(Land.mul(li, .86f), hor, Math.min(.97f, hz[i] + wet + fog * .4f))); Bitmap b = l.layer[i]; float k = l.lw / (float) b.getWidth(), bot = l.top[i] + b.getHeight() * k, x = x0 + px * par[i];
                for (int j = 0; j < n; j++) { float s0 = y0 + hh * j / n, s1 = y0 + hh * (j + 1) / n, dx = (float) Math.sin(t * 1.1 + j * 1.9) * amp * (.4f + 1.6f * j / n);
                    p.setAlpha(Land.clamp((int) (255 * vis * al * (1 - .93f * j / n)))); c.save(); c.clipRect(0, s0, w, s1); c.scale(1, -.86f, 0, y0); rf.set(x + dx, l.top[i], x + dx + l.lw, bot); c.drawBitmap(b, null, rf, p); c.restore(); }
            }
            p.setColorFilter(null); p.setAlpha(255);
        }
        // scia di luce sotto il sole o la luna
        boolean day = elev > -4; float src = (float) (day ? a.sunX : a.moonX) * w, e = day ? elev : moonEl, ill = day ? 1 : (float) (1 - Math.cos(a.moonPhase * 2 * Math.PI)) / 2;
        float g = clear * ill * Land.smooth(day ? -4 : 0, 4, e) * (1 - .55f * Land.smooth(15, 50, e)); int gc = day ? Land.lerpColor(0xffb066, 0xfffbe6, Land.smooth(0, 18, elev)) : 0xcdd9f5;
        if (g > .02f) for (int i = 0; i < 70; i++) { float[] r = rnd[i + 90]; float d = (i + .5f) / 70, y = y0 + hh * d * d, sp = U * (.03f + .22f * d), x = src + (r[0] - .5f) * 2 * sp, ln = U * (.010f + .045f * d) * (.5f + r[1]);
            p.setColor(alpha(gc, g * al * .75f * (1 - .5f * d) * (float) Math.pow(.5 + .5 * Math.sin(t * (1.2 + r[2] * 1.8) + r[3] * 6.28), 2))); rf.set(x - ln, y, x + ln, y + U * (.0016f + .005f * d)); c.drawOval(rf, p); }
        // increspature
        float rough = .35f + wind; int hi = Land.lerpColor(hor, 0xffffff, .35f * dayl + .08f), n = lake ? 34 : 64;
        for (int i = 0; i < n; i++) { float[] r = rnd[i]; float d = (i + .5f) / n, y = y0 + hh * d * d + (float) Math.sin(t * .9 + r[3] * 6) * U * .004f * d, ln = U * (.02f + .12f * d) * (.5f + r[1]), sp = w + ln * 2, x = (float) ((r[0] + (lake ? .15 : 1) * windRun * (.006 + .02 * d)) % 1) * sp - ln;
            p.setColor(alpha(i % 3 == 0 ? Land.mul(near, .8f) : hi, al * Math.min(.5f, rough * (lake ? .22f : .34f)) * (.55f + .45f * (float) Math.sin(t * (.7 + r[2]) + i)))); rf.set(x - ln, y, x + ln, y + U * (.0014f + .0052f * d) * (lake ? .7f : 1.1f)); c.drawOval(rf, p); }
        if (lake) { if (l.kind == Land.LAGO && guest > .01f && l == land) fisherman(c, al * guest, li, hor, x0 + px * par[2] + l.lw * .735f + (float) Math.sin(t * .05) * U * .03f, h * .797f, dayl); if (l.falls != null) foam(c, l, al, li, hor, x0 + px * par[2], clear); return; }
        // schiuma sul bagnasciuga: segue la spiaggia, che copre la parte bassa
        p.setStyle(Paint.Style.STROKE); p.setStrokeJoin(Paint.Join.ROUND);
        for (int k = 0; k < 3; k++) { double ph = (t * .11 + k / 3.0) % 1; float off = (float) (Math.pow(1 - ph, 1.3) * .040 - .004), a2 = (float) (Math.sin(ph * Math.PI)) * al * (.75f - .15f * Math.max(0, 1 - dayl)); Path q = new Path();
            for (float x = -10; x <= w + 12; x += U * .02f) { float fx = (x - x0 - px * par[3]) / l.lw, y = (l.shore(fx) - off * (1 + .5f * wind)) * h + (float) (Math.sin(x / U * 9 + k * 2 + t * .3) + .5 * Math.sin(x / U * 21 + k)) * U * .006f; if (x < 0) q.moveTo(x, y); else q.lineTo(x, y); }
            p.setColor(alpha(tint(0xffffffff, Land.lerpColor(li, 0xffffff, .25f)), a2)); p.setStrokeWidth(U * (.005f + .008f * (float) ph)); c.drawPath(q, p); }
        p.setStyle(Paint.Style.FILL);
    }
    /** Pescatore: barca a remi, canna che si piega appena, galleggiante; di notte una piccola lanterna a prua. */
    private void fisherman(Canvas c, float al, int li, int hor, float x, float y, float dayl) {
        float s = U * .105f, dark = 1 - Land.smooth(-7, 1, elev), lamp = Math.max(dark, Land.smooth(.6f, 1, fog) * .7f) * al, bob = (float) Math.sin(t * .9) * s * .012f;
        // riflesso: stessa figura capovolta, schiacciata e mossa dall'acqua
        c.save(); c.translate((float) Math.sin(t * 1.3) * s * .02f, 0); c.scale(1, -.62f, 0, y + s * .10f); fishermanBody(c, al * .30f, Land.mul(li, .75f), hor, x, y, s, bob, false); c.restore();
        // luce della lanterna sull'acqua
        if (lamp > .03f) for (int i = 0; i < 9; i++) { float d = i / 8f, wv = (float) Math.sin(t * 1.7 + i * 1.3), ln = s * (.05f + .07f * d) * (1 + .3f * wv), lx = x - s * .80f + wv * s * .03f * d, ly = y + s * (.17f + .62f * d); p.setColor(alpha(0xffc060, lamp * .62f * (1 - d) * (.75f + .25f * wv))); rf.set(lx - ln, ly, lx + ln, ly + s * .028f); c.drawOval(rf, p); }
        fishermanBody(c, al, li, hor, x, y, s, bob, true);
        // galleggiante e cerchi nell'acqua
        float fx = x + s * 1.52f, fy = y + s * .16f; double ph = (t * .28) % 1; p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(s * .014f);
        for (int i = 0; i < 2; i++) { float q = (float) ((ph + i * .5) % 1), r = s * (.03f + .20f * q); p.setColor(alpha(Land.lerpColor(hor, 0xffffff, .3f * dayl), al * .55f * (1 - q))); rf.set(fx - r, fy - r * .28f, fx + r, fy + r * .28f); c.drawOval(rf, p); }
        p.setStyle(Paint.Style.FILL); p.setColor(alpha(tint(0xffe2503c, li), al)); c.drawCircle(fx, fy - s * .012f + (float) Math.sin(t * 1.9) * s * .008f, s * .026f, p);
        if (lamp > .03f) { float lx = x - s * .80f, ly = y - s * .36f + bob, fl = .93f + .07f * (float) Math.sin(t * 5.3) * (float) Math.sin(t * 3.1); glow(c, lx, ly, s * 1.05f, 0xffb050, .50f * lamp * fl); glow(c, lx, ly, s * .22f, 0xffe0a0, .85f * lamp * fl); p.setColor(alpha(0xfff0c0, lamp)); c.drawCircle(lx, ly, s * .038f, p); }
    }
    private int fc(int col, int li, int hor, float a) { return alpha(Land.lerpColor(tint(col, li), hor, .06f + fog * .30f), a); }
    private void fishermanBody(Canvas c, float a, int li, int hor, float x, float y, float s, float bob, boolean line) {
        y += bob; boolean cold = sky.temp < 12; c.save(); c.rotate((float) Math.sin(t * .7) * 1.1f, x, y); p.setStyle(Paint.Style.FILL); p.setStrokeCap(Paint.Cap.ROUND);
        // interno della barca, dietro l'uomo
        p.setColor(fc(0xff4a3324, li, hor, a)); rf.set(x - s * .84f, y - s * .15f, x + s * .84f, y + s * .02f); c.drawOval(rf, p);
        // gambe, busto, braccia, testa
        p.setStyle(Paint.Style.STROKE); p.setColor(fc(0xff37465c, li, hor, a)); p.setStrokeWidth(s * .11f); Path q = new Path(); q.moveTo(x - s * .12f, y - s * .13f); q.lineTo(x + s * .12f, y - s * .20f); q.lineTo(x + s * .20f, y - s * .02f); c.drawPath(q, p); p.setStyle(Paint.Style.FILL);
        q = new Path(); q.moveTo(x - s * .24f, y - s * .06f); q.quadTo(x - s * .27f, y - s * .42f, x - s * .08f, y - s * .50f); q.quadTo(x + s * .05f, y - s * .47f, x + s * .04f, y - s * .06f); q.close(); p.setColor(fc(cold ? 0xff3f6b52 : 0xffc9574a, li, hor, a)); c.drawPath(q, p);
        p.setColor(fc(0xffe6b48f, li, hor, a)); c.drawCircle(x - s * .035f, y - s * .60f, s * .088f, p);
        if (cold) { p.setColor(fc(0xffc4423a, li, hor, a)); rf.set(x - s * .135f, y - s * .725f, x + s * .060f, y - s * .54f); c.drawArc(rf, 180, 180, true, p); c.drawCircle(x - s * .04f, y - s * .735f, s * .028f, p); }
        else { p.setColor(fc(0xffe3c77e, li, hor, a)); rf.set(x - s * .20f, y - s * .675f, x + s * .15f, y - s * .625f); c.drawOval(rf, p); rf.set(x - s * .115f, y - s * .765f, x + s * .055f, y - s * .60f); c.drawArc(rf, 180, 180, true, p); }
        // canna
        float dip = (float) Math.sin(t * .8) * s * .012f, hx = x + s * .24f, hy = y - s * .32f, tx = x + s * 1.40f, ty = y - s * .80f + dip;
        p.setStyle(Paint.Style.STROKE); p.setColor(fc(cold ? 0xff355a46 : 0xffb04a3f, li, hor, a)); p.setStrokeWidth(s * .085f); q = new Path(); q.moveTo(x - s * .07f, y - s * .42f); q.lineTo(x + s * .06f, y - s * .28f); q.lineTo(hx - s * .02f, hy); c.drawPath(q, p);
        p.setColor(fc(0xff6b4a2c, li, hor, a)); p.setStrokeWidth(s * .026f); q = new Path(); q.moveTo(x + s * .10f, y - s * .25f); q.quadTo(x + s * .85f, y - s * .72f, tx, ty); c.drawPath(q, p);
        p.setStyle(Paint.Style.FILL); p.setColor(fc(0xffe6b48f, li, hor, a)); c.drawCircle(hx, hy, s * .042f, p);
        // scafo con bordo chiaro
        q = new Path(); q.moveTo(x - s * .98f, y - s * .17f); q.quadTo(x - s * .5f, y - s * .035f, x, y - s * .03f); q.quadTo(x + s * .5f, y - s * .035f, x + s * .92f, y - s * .13f); q.quadTo(x + s * .84f, y + s * .10f, x + s * .62f, y + s * .15f); q.lineTo(x - s * .62f, y + s * .15f); q.quadTo(x - s * .88f, y + s * .08f, x - s * .98f, y - s * .17f); q.close(); p.setColor(fc(0xff8a4f33, li, hor, a)); c.drawPath(q, p);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(s * .036f); p.setColor(fc(0xffe8d6b4, li, hor, a)); q = new Path(); q.moveTo(x - s * .98f, y - s * .17f); q.quadTo(x - s * .5f, y - s * .035f, x, y - s * .03f); q.quadTo(x + s * .5f, y - s * .035f, x + s * .92f, y - s * .13f); c.drawPath(q, p);
        p.setStrokeWidth(s * .014f); p.setColor(fc(0xff64351f, li, hor, a)); c.drawLine(x - s * .74f, y + s * .055f, x + s * .74f, y + s * .055f, p);
        // asta e lanterna a prua
        p.setStrokeWidth(s * .022f); p.setColor(fc(0xff33302c, li, hor, a)); q = new Path(); q.moveTo(x - s * .88f, y - s * .14f); q.lineTo(x - s * .88f, y - s * .47f); q.lineTo(x - s * .80f, y - s * .47f); q.lineTo(x - s * .80f, y - s * .42f); c.drawPath(q, p); p.setStyle(Paint.Style.FILL); c.drawRect(x - s * .845f, y - s * .425f, x - s * .755f, y - s * .405f, p); c.drawRect(x - s * .845f, y - s * .315f, x - s * .755f, y - s * .295f, p); p.setColor(fc(0xffd8d2b8, li, hor, a)); c.drawRect(x - s * .83f, y - s * .405f, x - s * .77f, y - s * .315f, p);
        c.restore();
        if (line) { p.setStrokeWidth(Math.max(1, s * .008f)); p.setColor(alpha(Land.lerpColor(tint(0xffeef2f4, li), hor, .2f), a * .75f)); c.drawLine(tx, ty, x + s * 1.52f, y - bob + s * .15f, p); }
    }
    private void boat(Canvas c, float al, int li, float y, float dayl) {
        float x = (float) ((t / 170 + .56) % 1) * (w + U * .4f) - U * .2f, s = U * .072f; y += (float) Math.sin(t * .8) * U * .002f; c.save(); c.rotate((float) Math.sin(t * .6) * 2.2f, x, y);
        p.setColor(alpha(tint(0xfffdf8ec, li), al)); Path q = new Path(); q.moveTo(x, y - s * 1.35f); q.quadTo(x + s * .55f, y - s * .6f, x + s * .52f, y - s * .16f); q.lineTo(x, y - s * .16f); q.close(); c.drawPath(q, p);
        p.setColor(alpha(tint(0xffe2705a, li), al)); q = new Path(); q.moveTo(x - s * .05f, y - s * 1.2f); q.quadTo(x - s * .4f, y - s * .5f, x - s * .48f, y - s * .16f); q.lineTo(x - s * .05f, y - s * .16f); q.close(); c.drawPath(q, p);
        p.setColor(alpha(tint(0xff6b4630, li), al)); q = new Path(); q.moveTo(x - s * .6f, y - s * .11f); q.lineTo(x + s * .66f, y - s * .11f); q.lineTo(x + s * .42f, y + s * .10f); q.lineTo(x - s * .42f, y + s * .10f); q.close(); c.drawPath(q, p); c.restore();
        if (dayl < .5f) glow(c, x, y - s * 1.35f, U * .03f, 0xffd890, .8f * al * (1 - dayl * 2));
    }
    private void sway(Canvas c, Bitmap b, float x, float base, float bw, float bh, float k) {
        mx.setTranslate(x - bw / 2, base - bh); mx.postSkew(-k, 0, x, base); c.drawBitmap(b, mx, p);
    }
    private void mist(Canvas c, int i, int hor, float a) {
        p.setColorFilter(ramp(Land.mul(hor, .94f), Land.lerpColor(hor, 0xffffff, .10f)));
        for (int k = 0; k < 3; k++) { float[] r = rnd[60 + i * 3 + k]; float sz = w * (1.3f + r[0] * .6f) + U * .4f, x = (float) ((r[1] + k * .4 + windRun * .008 * (1 + i * .5)) % 1) * (w + sz) - sz, y = h * (.50f + i * .085f + r[2] * .03f);
            p.setAlpha(Land.clamp((int) (155 * fog * a))); rf.set(x, y, x + sz, y + h * .19f); c.drawBitmap(puffs[k], null, rf, p); }
        p.setColorFilter(null); p.setAlpha(255);
    }

    private void falling(Canvas c, int li) { // petali, foglie, lucciole, pulviscolo
        int d = land.day; float petals = Land.smooth(88, 104, d) * (1 - Land.smooth(118, 132, d)), leaves = Land.smooth(272, 292, d) * (1 - Land.smooth(330, 345, d));
        float amt = Math.max(petals, leaves); int col = land.leafColor;
        if (amt > .03f && land.leafDensity > .02f) {
            int n = (int) (amt * (13 + 26 * Math.min(1, wind))); float tx = land.treeX - (land.lw - w) / 2f - (offset - .5f) * w * .17f;
            for (int i = 0; i < n; i++) {
                float[] r = rnd[100 + i]; double pr = t * (.045 + .05 * r[2]) + r[0]; float f = (float) (pr % 1); int gen = (int) pr; float r2 = rnd[(100 + i * 7 + gen * 31) % 260][1];
                float x0 = tx + (r2 - .5f) * land.treeS * 1.0f, y0 = land.treeY - land.treeS * (.45f + .45f * r[3]), y = y0 + f * (h * 1.0f - y0);
                float x = x0 - f * U * (.10f + wind * 1.1f) * (.5f + r[4]) + (float) Math.sin(t * (1 + r[5]) + i) * U * .035f;
                float s = U * (petals > leaves ? .0075f : .0125f) * (.7f + .6f * r[1]), flip = (float) Math.cos(t * (1.5 + r[2] * 2) + i);
                int k = petals > leaves ? 0xffffd9e4 : Land.lerpColor(col, i % 3 == 0 ? 0xffe0b040 : 0xffb84a2a, .5f * r[5]);
                p.setColor(alpha(tint(k, li), Math.min(1, f * 8) * Math.min(1, (1 - f) * 6)));
                c.save(); c.translate(x, y); c.rotate((float) (t * 50 * (r[3] - .5)) + i * 40); c.scale(1, .25f + .75f * Math.abs(flip)); Path q = new Path(); q.moveTo(-s, 0); q.quadTo(0, -s * .85f, s, 0); q.quadTo(0, s * .85f, -s, 0); c.drawPath(q, p); c.restore();
            }
        }
        if (land.kind == Land.MARE || land.kind == Land.CITTA || land.kind == Land.DESERTO) return;
        float summer = Land.smooth(140, 160, d) * (1 - Land.smooth(215, 240, d)) * (1 - Math.min(1, (rain + snow + fog) * 3));
        if (summer <= .02f) return;
        float nt = 1 - Land.smooth(-9, -3, elev);
        for (int i = 0; i < 26; i++) {
            float[] r = rnd[170 + i]; float x = (float) (r[0] * w + Math.sin(t * .23 * (1 + r[1]) + i) * U * .12), y = (float) (h * (.70f + .25f * r[2]) + Math.sin(t * .31 * (1 + r[3]) + i * 2) * U * .06);
            if (nt > .02f) { float bl = (float) Math.pow(Math.max(0, Math.sin(t * (.7 + r[4] * .6) + r[5] * 6.28)), 3) * nt * summer; glow(c, x, y, U * .030f, 0xd8f060, bl * .7f); p.setColor(alpha(0xf8ffc0, bl)); c.drawCircle(x, y, U * .0032f, p); }
            else if (elev > 3 && i < 16) { p.setColor(alpha(0xfff4c8, .35f * summer * (1 - .7f * cloud) * (.6f + .4f * (float) Math.sin(t + i)))); c.drawCircle(x, y - h * .06f, U * .0026f, p); }
        }
    }
    private static int tint(int c, int l) { return Color.rgb(Color.red(c) * Color.red(l) / 255, Color.green(c) * Color.green(l) / 255, Color.blue(c) * Color.blue(l) / 255); }

    private void rain(Canvas c, float dayl) {
        int col = Land.lerpColor(0x8fa3c8, 0xe8f0f8, dayl); float sl = wind * .42f; c.save(); c.skew(-sl, 0); // inclinate dal vento tutte insieme
        for (int z = 0; z < 3; z++) {
            int n = (int) (90 * rain * (z == 2 ? .45f : 1)); float len = U * (.030f + .032f * z) * (.7f + .5f * rain), sp = h * (.85f + .38f * z), wd = U * (.0015f + .0010f * z); len = Math.max(len, sp * step * .6f); // la scia copre lo spazio tra un fotogramma e l'altro
            p.setColor(alpha(col, .42f + .14f * z));
            for (int i = 0; i < n; i++) { float[] r = rnd[(i + z * 83) % 260]; float y = (float) ((r[1] + t * sp / (h * 1.1) * (.9 + .2 * r[2])) % 1) * h * 1.1f - h * .05f; float x = r[0] * (w + h * sl); rf.set(x - wd, y - len, x + wd, y); c.drawBitmap(DROP, null, rf, p); }
        }
        c.restore();
        for (int i = 0; i < 26 * rain; i++) { float[] r = rnd[200 + i]; double pr = t * (1.6 + r[2]) + r[0]; float f = (float) (pr % 1); int g = (int) (pr % 200); float x = rnd[(i * 13 + g * 17) % 260][3] * w, yr = rnd[(i * 7 + g * 29) % 260][4], y = h * (.815f + .175f * yr), s = U * (.004f + .012f * f) * (.6f + yr);
            p.setColor(alpha(col, .55f * (1 - f))); rf.set(x - s, y - s * .35f, x + s, y + s * .35f); c.drawBitmap(RING, null, rf, p); }
        p.setAlpha(255);
    }
    private void snow(Canvas c, float dayl) {
        p.setColorFilter(null); int n = (int) (235 * snow);
        for (int i = 0; i < n; i++) {
            float[] r = rnd[i]; float z = r[2] * r[2], y = (float) ((r[1] + t * (.045 + .075 * z + .02 * r[5])) % 1) * h * 1.08f - h * .04f;
            double run = windRun * (.05 + .13 * z); float x = (float) ((((r[0] - run) % 1) + 1) % 1) * w * 1.16f - w * .08f + (float) Math.sin(t * (.5 + r[3]) + r[4] * 6.28) * U * .022f;
            float s = U * (.0038f + .0125f * z); p.setAlpha((int) ((.60f + .38f * dayl) * 255 * (z > .8f ? .72f : .95f))); rf.set(x - s, y - s, x + s, y + s); c.drawBitmap(flake, null, rf, p);
        }
        p.setAlpha(255);
    }
}
