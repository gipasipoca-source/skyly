package it.stagioni.wallpaper;

import android.content.res.Resources;
import android.graphics.*;

/** La Terra vista dall'orbita, centrata poco sotto il luogo scelto. Terre e città vere, notte vera, nuvole che seguono il meteo del luogo. */
final class Space {
    static volatile Resources res; // per leggere la mappa la prima volta
    private static int[] map; private static final int MW = 2048, MH = 1024;

    /** Tutto ciò che decide l'aspetto del globo. */
    static final class View {
        double lat = 42, lon = 12.5, subLat, subLon; int day; Sky sky = new Sky();
        String key() { return String.format(java.util.Locale.ROOT, "%.1f|%.1f|%d|%d|%d|%d|%d|%d|%b|%b", lat, lon, day, Math.round(subLon / 2), Math.round(sky.cloud * 5), Math.round(sky.ground * 4), Math.round(sky.rain * 3), Math.round(sky.snow * 3), sky.storm, sky.fog > 0); }
        double centerLat() { return Math.max(-58, Math.min(58, lat - 24)); }
        /** Direzione del sole nello spazio della vista: x a destra, y in alto, z verso chi guarda. */
        double[] sun() { double p = Math.toRadians(centerLat()), s = Math.toRadians(subLat), d = Math.toRadians(subLon - lon); return new double[]{Math.cos(s) * Math.sin(d), Math.sin(s) * Math.cos(p) - Math.cos(s) * Math.cos(d) * Math.sin(p), Math.sin(s) * Math.sin(p) + Math.cos(s) * Math.cos(d) * Math.cos(p)}; }
    }

    final Bitmap earth, clouds, lights; final BitmapShader veil; final float cx, cy, R, top, locX, locY; final int q; final double[] sun;
    // Parti già calcolate, che cambiano solo con giorno e luogo. Sfondo e anteprima hanno misure diverse e lavorano insieme:
    // ognuno tiene i propri riferimenti, e la memoria comune conserva le ultime due misure.
    private int[] ground; private byte[] city; private float[] haze;
    private static final java.util.Map<String, Object[]> GROUND = last2(), CITY = last2();
    private static java.util.Map<String, Object[]> last2() { return new java.util.LinkedHashMap<String, Object[]>(4, .75f, true) { @Override protected boolean removeEldestEntry(java.util.Map.Entry<String, Object[]> e) { return size() > 2; } }; }

    private static synchronized boolean loadMap() {
        if (map != null) return true; Resources r = res; if (r == null) return false;
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inScaled = false; o.inPremultiplied = false; Bitmap b = BitmapFactory.decodeResource(r, R_EARTH, o); if (b == null) return false;
        int[] m = new int[MW * MH]; b.getPixels(m, 0, MW, 0, 0, MW, MH); b.recycle(); map = m; return true;
    }
    private static final int R_EARTH = it.stagioni.wallpaper.R.drawable.earth;

    private static final int[] NIGHT = {it.stagioni.wallpaper.R.drawable.n1, it.stagioni.wallpaper.R.drawable.n2, it.stagioni.wallpaper.R.drawable.n3, it.stagioni.wallpaper.R.drawable.n4, it.stagioni.wallpaper.R.drawable.n5, it.stagioni.wallpaper.R.drawable.n6, it.stagioni.wallpaper.R.drawable.n7, it.stagioni.wallpaper.R.drawable.n8, it.stagioni.wallpaper.R.drawable.n9, it.stagioni.wallpaper.R.drawable.n10, it.stagioni.wallpaper.R.drawable.n11, it.stagioni.wallpaper.R.drawable.n12};
    /** Luci notturne viste dal satellite, proiettate una volta sola per ogni luogo: la mappa è a strisce per non occupare memoria. */
    private void cities(View v, int w, int fh, double p0, int bw, int bh) {
        synchronized (Space.class) {
            String key = v.lat + "|" + v.lon + "|" + w + "x" + fh; Object[] had = CITY.get(key); if (had != null) { city = (byte[]) had[0]; haze = (float[]) had[1]; return; } if (res == null) return;
            final int NW = 8192, NH = 4096, S = 256; byte[] out = new byte[w * fh]; float[] uu = new float[w * fh], vv = new float[w * fh]; double cp = Math.cos(p0), sp = Math.sin(p0);
            for (int j = 0; j < fh; j++) for (int i = 0; i < w; i++) { int at = j * w + i; float x = (i - cx) / R, y = (cy - (top + j)) / R, d2 = x * x + y * y; if (d2 >= .998f) { vv[at] = -1; continue; } double z = Math.sqrt(1 - d2), lo = v.lon + Math.toDegrees(Math.atan2(x, z * cp - y * sp)); uu[at] = (float) (((lo + 180) / 360 % 1 + 1) % 1 * NW); vv[at] = (float) ((90 - Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, y * cp + z * sp))))) / 180 * NH); }
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inScaled = false; int[] px = new int[NW * (S + 1)];
            for (int k = 0; k < NIGHT.length; k++) { Bitmap b = BitmapFactory.decodeResource(res, NIGHT[k], o); if (b == null) continue; int hh = Math.min(S + 1, b.getHeight()); b.getPixels(px, 0, NW, 0, 0, NW, hh); b.recycle(); float t0 = (k + 1) * S;
                for (int at = 0; at < out.length; at++) { float t = vv[at] - t0; if (t < 0 || t >= S) continue; int x = (int) uu[at], y = (int) t, x1 = (x + 1) & (NW - 1), y1 = Math.min(hh - 1, y + 1); float a = uu[at] - x, c = t - y; x &= NW - 1; out[at] = (byte) (int) (((px[y * NW + x] & 255) * (1 - a) + (px[y * NW + x1] & 255) * a) * (1 - c) + ((px[y1 * NW + x] & 255) * (1 - a) + (px[y1 * NW + x1] & 255) * a) * c); } }
            float[] hz = new float[bw * bh]; for (int j = 0; j < bh; j++) for (int i = 0; i < bw; i++) { int a = Math.min(fh - 1, j * q) * w + Math.min(w - 1, i * q), b = Math.min(fh - 1, j * q + 1) * w + Math.min(w - 1, i * q + 1); hz[j * bw + i] = ((out[a] & 255) + (out[b] & 255)) / 510f; }
            int rad = Math.max(1, Math.round(R * .0042f / q)); for (int n = 0; n < 2; n++) { hz = blur(hz, bw, bh, rad, 1, bw); hz = blur(hz, bh, bw, rad, bw, 1); }
            haze = hz; city = out; CITY.put(key, new Object[]{out, hz});
        }
    }
    private static float[] blur(float[] in, int n, int m, int r, int step, int line) { float[] o = new float[in.length]; for (int l = 0; l < m; l++) { float s = 0; for (int i = -r; i < n; i++) { if (i + r < n) s += in[l * line + (i + r) * step]; if (i - r - 1 >= 0) s -= in[l * line + (i - r - 1) * step]; if (i >= 0) o[l * line + i * step] = Math.max(0, s) / (2 * r + 1); } } return o; }

    private static float ch(double u, double v, int shift) { // lettura bilineare
        u -= .5; v -= .5; int x = (int) Math.floor(u), y = (int) Math.floor(v); float a = (float) (u - x), b = (float) (v - y); int y0 = Math.max(0, Math.min(MH - 1, y)) * MW, y1 = Math.max(0, Math.min(MH - 1, y + 1)) * MW, x0 = x & (MW - 1), x1 = (x + 1) & (MW - 1);
        return (((map[y0 + x0] >> shift) & 255) * (1 - a) + ((map[y0 + x1] >> shift) & 255) * a) * (1 - b) + (((map[y1 + x0] >> shift) & 255) * (1 - a) + ((map[y1 + x1] >> shift) & 255) * a) * b;
    }
    // rumore su una sfera, senza cuciture
    private static float hash3(int x, int y, int z) { int n = x * 374761393 + y * 668265263 + z * 1440662683; n = (n ^ (n >>> 13)) * 1274126177; return ((n ^ (n >>> 16)) & 0xffff) / 65535f; }
    private static float noise3(float x, float y, float z) {
        int a = (int) Math.floor(x), b = (int) Math.floor(y), c = (int) Math.floor(z); float u = x - a, v = y - b, w = z - c; u = u * u * (3 - 2 * u); v = v * v * (3 - 2 * v); w = w * w * (3 - 2 * w); float r = 0;
        for (int k = 0; k < 2; k++) { float e = (hash3(a, b, c + k) * (1 - u) + hash3(a + 1, b, c + k) * u) * (1 - v) + (hash3(a, b + 1, c + k) * (1 - u) + hash3(a + 1, b + 1, c + k) * u) * v; r += e * (k == 0 ? 1 - w : w); }
        return r;
    }
    private static float fbm3(float x, float y, float z, int oct) { float s = 0, a = .5f; for (int i = 0; i < oct; i++) { s += a * noise3(x, y, z); x = x * 2.03f + 7.1f; y = y * 2.03f + 3.7f; z = z * 2.03f + 5.3f; a *= .5f; } return s; }
    private static float blob(double lat, double lon, double la, double lo, double sa, double so) { double d = Math.IEEEremainder(lon - lo, 360) / so, e = (lat - la) / sa; return (float) Math.exp(-(d * d + e * e)); }

    // zone aride e catene montuose: lat, lon, semiassi in gradi
    private static final double[][] DRY = {{23, 5, 9, 24}, {23, 28, 9, 12}, {24, 46, 9, 12}, {31, 58, 7, 10}, {27, 71, 4, 5}, {42, 103, 6, 16}, {39, 82, 4, 9}, {44, 62, 6, 9}, {-25, 134, 8, 15}, {-23, 19, 6, 6}, {34, -112, 7, 8}, {-23, -69, 7, 2.5}, {-45, -69, 7, 4}, {9, 46, 5, 5}},
        HIGH = {{46.3, 9.8, 1.1, 4}, {42.7, .5, .6, 2.2}, {43, 43.5, 1.2, 4}, {31, 86, 4.5, 11}, {36.5, 74, 3, 4.5}, {43, 78, 1.8, 6}, {44, -110, 7, 4}, {53, -121, 7, 4}, {-20, -67.5, 10, 1.8}, {-40, -71.5, 9, 1}, {62, 9, 3.5, 3}, {65, 14, 3.5, 3}, {31.8, -6, 1.2, 3.5}, {39, 40.5, 1.5, 4}, {42.3, 13.6, 1.1, .8}, {47, 25, 1.6, 2}, {63, -148, 2.5, 7}};

    Space(View v, int w, int h) {
        R = Math.min(w * .82f, h * .52f); cx = w * .5f; cy = h * .80f; q = 2; top = (int) (cy - R * 1.09f); sun = v.sun();
        double p0 = Math.toRadians(v.centerLat()), cp = Math.cos(p0), sp = Math.sin(p0); double dl = Math.toRadians(v.lat) - p0; locX = cx; locY = cy - R * (float) Math.sin(dl);
        int bw = w / q + 1, bh = (int) ((h - top) / q) + 1; int[] px = new int[bw * bh], cl = new int[bw * bh];
        boolean ok = loadMap(); surface(v, bw, bh, w, h, p0, ok); int fh = h - (int) top; cities(v, w, fh, p0, bw, bh);
        boolean storming = v.sky.storm || v.sky.rain > 0 || v.sky.snow > 0; float size = storming ? .085f : .060f;
        float near = v.sky.cloud, wet = v.sky.storm ? 1 : v.sky.rain > 0 ? .75f : v.sky.snow > 0 ? .2f : 0, sx = (float) sun[0], sy = (float) sun[1], sz = (float) sun[2]; float seed = (v.day % 9) * 3.7f; double rl = Math.toRadians(v.lat);
        for (int j = 0; j < bh; j++) for (int i = 0; i < bw; i++) {
            float x = (i * q - cx) / R, y = (cy - (top + j * q)) / R, d2 = x * x + y * y, d = (float) Math.sqrt(d2); int at = j * bw + i;
            if (d > 1.09f) continue;
            float edge = Math.max(0, Math.min(1, (1 - d) * R / q + .5f));
            // atmosfera: anello azzurro, vivo solo dove arriva il sole
            float nx = x / Math.max(d, .001f), ny = y / Math.max(d, .001f), rimSun = Land.smooth(-.38f, .45f, d >= 1 ? nx * sx + ny * sy + sz * .10f : x * sx + y * sy + (float) Math.sqrt(1 - d2) * sz);
            if (edge < 1) { float g = (float) Math.exp(-Math.max(0, d - 1) * 42) * Land.smooth(1.09f, 1.05f, d); int c = Land.lerpColor(0x2c4f9a, 0x7fc0ff, rimSun); px[at] = (c & 0xffffff) | (int) (255 * Math.min(1, g * (.20f + .85f * rimSun))) << 24; if (edge <= 0) continue; }
            float z = (float) Math.sqrt(Math.max(0, 1 - d2)); float sl = (float) (y * cp + z * sp), cyy = (float) (z * cp - y * sp); // latitudine e longitudine
            float mu = x * sx + y * sy + z * sz, day = Land.smooth(-.10f, .22f, mu), dusk = Land.smooth(-.09f, .03f, mu) * (1 - Land.smooth(.04f, .15f, mu));
            // nuvole
            float wx = fbm3(x * 2.2f + 9 + seed, sl * 2.8f + 4, cyy * 2.2f + 7, 3) * 1.5f, n = fbm3(x * 3.1f + wx + seed, sl * 5.2f + wx * .7f, cyy * 3.1f + 20, 6), band = .06f * (float) Math.cos(Math.asin(Math.max(-1, Math.min(1, sl))) * 6);
            double dy = y - Math.sin(dl), dist = Math.sqrt(x * x + dy * dy) * (.55f + .95f * fbm3(x * 5 + 40, y * 5, 6, 3)); float here = (float) Math.exp(-dist * dist / size); // qui vale il cielo vero
            float cover = (.40f + band) * (1 - here) + here * (near < .08f ? .05f : .26f + near * .58f), dens = Land.smooth(.76f - cover * .62f, 1.02f - cover * .62f, n + .10f * here * near + .03f);
            if (here > .4f && near < .08f) dens *= 1 - Land.smooth(.4f, .8f, here);
            float body = 0, tex = 0;
            if (storming) { // la perturbazione gira a spirale attorno al luogo
                double rr = Math.sqrt(x * x + dy * dy), an = Math.atan2(dy, x) * (v.lat < 0 ? -1 : 1); float arm = (float) (.5 + .5 * Math.cos(2 * an - 5.2 * Math.log(rr + .035) + 1.2 * n)), reach = (float) Math.exp(-rr * rr / .10); float n2 = fbm3(x * 9 + wx * 2 + 3, y * 9 + wx * 2, seed + 11, 4), mix = arm * .42f + n * .55f + n2 * .45f; reach = Land.smooth(.10f, .55f, reach);
                dens = Math.max(dens * (1 - .85f * reach), reach * Land.smooth(.60f, .76f, mix)); dens = Math.max(dens, Land.smooth(.50f, .85f, here) * Land.smooth(.30f, .44f, n2)); body = reach; tex = Math.max(-.42f, Math.min(.36f, (n2 - .47f) * 2.1f + (arm - .5f) * .34f)); }
            float ca = dens * (.94f + .05f * body); float relief = (n - fbm3(x * 3.1f + wx + seed - sx * .03f, sl * 5.2f + wx * .7f - sy * .05f, cyy * 3.1f + 20, 4)) * 1.6f;
            // superficie illuminata
            int c = ground[at]; float lit = .035f + 1.02f * day * (.35f + .65f * Math.max(0, Math.min(1, mu * 1.5f)));
            float r = ((c >> 16) & 255) * lit, g = ((c >> 8) & 255) * lit, b = (c & 255) * (lit + .025f);
            r += 30 * dusk * (1 - ca); g += 10 * dusk * (1 - ca);
            boolean sea = (c >>> 24) == 1; if (sea && sz > 0) { float hz = z + sz, hx = x + sx, hy = y + sy, hl = (float) Math.sqrt(hx * hx + hy * hy + hz * hz), spc = (float) Math.pow(Math.max(0, (hx * x + hy * y + hz * z) / hl), 60) * day; r += 120 * spc; g += 125 * spc; b += 115 * spc; } // riflesso del sole sul mare
            float night = 1 - Land.smooth(-.13f, .04f, mu), nl = haze == null ? 0 : (float) Math.pow(haze[at], .85) * night; r += night * (4 + ((c >> 16) & 255) * .075f) + 175 * nl; g += night * (7 + ((c >> 8) & 255) * .095f) + 98 * nl; b += night * (16 + (c & 255) * .15f) + 34 * nl; // chiaro di luna e alone delle città
            float lat = (float) Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, sl)))); if (Math.abs(lat) > 58 && mu < 0) { float au = Land.smooth(4.2f, 0, Math.abs(Math.abs(lat) - 66 - 6 * noise3(x * 7, y * 7, 3))) * (.05f + .95f * Land.smooth(.35f, .75f, noise3(x * 9, y * 4, 9))) * (.5f + .5f * noise3(x * 60, y * 8, 2)) * Land.smooth(0, -.2f, mu); r += 22 * au; g += 120 * au; b += 78 * au; }
            float air = (float) Math.pow(1 - z, 2.6) * (.12f + .88f * rimSun); r = r * (1 - air * .75f) + 110 * air; g = g * (1 - air * .75f) + 175 * air; b = b * (1 - air * .7f) + 250 * air;
            int e = 0xff000000 | Land.clamp((int) r) << 16 | Land.clamp((int) g) << 8 | Land.clamp((int) b); if (edge >= 1) px[at] = e; else px[at] = (Land.lerpColor(px[at] | 0xff000000, e, edge) & 0xffffff) | (int) (255 * Math.max(edge, (px[at] >>> 24) / 255f)) << 24;
            float k = Math.max(.05f, day * (.42f + .58f * Math.max(0, Math.min(1, mu * 1.7f)))) * Math.max(.50f, Math.min(1.12f, .93f + relief * (1 - body) + tex * body)) * (1 - .24f * here * wet); float w2 = dusk * .55f, mo = (1 - day) * Math.max(.45f, Math.min(1.45f, 1 + relief * 2.6f * (1 - body) + tex * 1.5f * body + .10f * body)) * (1 - .18f * here * wet), up = nl * .55f * (1 - day); // di notte: luna sopra, città sotto
            int cc = 0xff000000 | Land.clamp((int) (255 * k + 70 * w2 + 84 * mo + 150 * up)) << 16 | Land.clamp((int) (252 * k + 18 * w2 + 98 * mo + 95 * up)) << 8 | Land.clamp((int) (252 * k + 132 * mo + 40 * up));
            cl[at] = (Land.lerpColor(cc, 0xff9fc6f5, air * .55f * rimSun) & 0xffffff) | (int) (255 * ca * edge * Math.min(1, (.40f + .50f * Math.max(body, Math.min(1, here * 1.5f))) * (1 - day) + day + .12f * dusk) * (1 - air * .5f)) << 24;
        }
        if (city == null) lights = null; else { int[] li = new int[w * fh];
            for (int j = 0; j < fh; j++) for (int i = 0; i < w; i++) { int L = city[j * w + i] & 255; if (L < 4) continue; float x = (i - cx) / R, y = (cy - (top + j)) / R, z = (float) Math.sqrt(Math.max(0, 1 - x * x - y * y)), a = (1 - Land.smooth(-.13f, .02f, x * sx + y * sy + z * sz)) * (.45f + .55f * Land.smooth(0, .35f, z)); if (a <= 0) continue; float f = L / 255f; // nuclei quasi bianchi, periferie ambrate
                int c = f < .5f ? Land.lerpColor(0xffff9a3c, 0xffffc471, f * 2) : Land.lerpColor(0xffffc471, 0xfffff4da, f * 2 - 1); li[j * w + i] = (c & 0xffffff) | (int) (255 * a * Math.min(1, f * 1.45f)) << 24; }
            lights = Bitmap.createBitmap(li, w, fh, Bitmap.Config.ARGB_8888); }
        earth = Bitmap.createBitmap(px, bw, bh, Bitmap.Config.ARGB_8888); clouds = Bitmap.createBitmap(cl, bw, bh, Bitmap.Config.ARGB_8888); veil = new BitmapShader(clouds, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP); ground = null; city = null; haze = null;
    }

    /** Colori del suolo: foreste, praterie, deserti, ghiacci; il verde e la neve seguono la stagione dei due emisferi. */
    private void surface(View v, int bw, int bh, int w, int h, double p0, boolean ok) {
        synchronized (Space.class) {
            String key = v.lat + "|" + v.lon + "|" + v.day + "|" + Math.round(v.sky.ground * 4) + "|" + (v.subLat < 0) + "|" + w + "x" + h + ok; Object[] had = GROUND.get(key); if (had != null) { ground = (int[]) had[0]; return; }
            int[] out = new int[bw * bh]; double cp = Math.cos(p0), sp = Math.sin(p0); double year = v.lat >= 0 ? v.day : (v.day + 182) % 365; // giorno dell'emisfero nord
            float warmN = .5f - .5f * (float) Math.cos((year - 25) / 365 * 2 * Math.PI);
            for (int j = 0; j < bh; j++) for (int i = 0; i < bw; i++) {
                float x = (i * q - cx) / R, y = (cy - (top + j * q)) / R, d2 = x * x + y * y; if (d2 > 1.02f) continue; float z = (float) Math.sqrt(Math.max(0, 1 - d2));
                double sl = Math.max(-1, Math.min(1, y * cp + z * sp)), la = Math.toDegrees(Math.asin(sl)), lo = v.lon + Math.toDegrees(Math.atan2(x, z * cp - y * sp));
                float X = (float) (Math.cos(Math.toRadians(la)) * Math.cos(Math.toRadians(lo))), Y = (float) sl, Z = (float) (Math.cos(Math.toRadians(la)) * Math.sin(Math.toRadians(lo)));
                float n = fbm3(X * 9 + 30, Y * 9 + 30, Z * 9 + 30, 5), f = fbm3(X * 42 + 60, Y * 42 + 60, Z * 42 + 60, 4);
                double u = ((lo + 180) / 360 % 1 + 1) % 1 * MW, t = (90 - la) / 180 * MH; float m = ok ? ch(u, t, 16) / 255f : 0; m = Land.smooth(.36f, .64f, m + (f - .47f) * .22f);
                int at = j * bw + i; 
                float shelf = ok ? (ch(u - 6, t, 16) + ch(u + 6, t, 16) + ch(u, t - 6, 16) + ch(u, t + 6, 16)) / 1020f : 0;
                int sea = Land.lerpColor(Land.lerpColor(0x0a2a5c, 0x0f3f78, n), 0x2a7fa0, shelf * .55f);
                float dry = 0; for (double[] e : DRY) dry = Math.max(dry, blob(la, lo, e[0], e[1], e[2], e[3])); dry = Land.smooth(.28f, .62f, dry + (n - .47f) * .5f);
                float hi = 0; for (double[] e : HIGH) hi = Math.max(hi, blob(la, lo, e[0], e[1], e[2], e[3])); hi *= .55f + f * .9f;
                double al = Math.abs(la); float warm = la >= 0 ? warmN : 1 - warmN; float tem = Land.smooth(24, 40, (float) al), trop = 1 - Land.smooth(8, 22, (float) al);
                int veg = Land.lerpColor(0xff66703c, 0xff2c5a2a, trop); veg = Land.lerpColor(veg, Land.lerpColor(0xff7b7048, 0xff4c7538, warm), tem); veg = Land.lerpColor(veg, 0xff49603f, Land.smooth(52, 64, (float) al)); veg = Land.mul(veg, .80f + n * .48f);
                int c = Land.lerpColor(veg, Land.lerpColor(0xffd6b98a, 0xffb8925f, f), dry); c = Land.lerpColor(c, 0xff8a7a66, Math.min(1, hi * .7f)); c = Land.mul(c, .86f + f * .32f);
                float line = 47 + 32 * warm, snow = Land.smooth(line - 3, line + 6, (float) al + (n - .47f) * 16) * (la < 0 && la > -58 ? 0 : 1); snow = Math.max(snow, Land.smooth(.40f + .25f * warm, .95f + .2f * warm, hi * (.45f + 1.15f * f)) * (.55f + .4f * f)); if (al > 60 && la < 0 || la > 60 && lo % 360 > -55 && lo % 360 < -22 && la > 61) snow = 1; // Antartide e Groenlandia
                double dy = y - Math.sin(Math.toRadians(v.lat) - p0); snow = Math.max(snow, v.sky.ground * (float) Math.exp(-(x * x + dy * dy) / .045) * 1.3f); c = Land.lerpColor(c, 0xfff2f6fb, Math.min(1, snow) * .95f);
                float ice = la > 0 ? Land.smooth(74 + 6 * warm, 80 + 5 * warm, (float) la + (n - .47f) * 14) : Land.smooth(64, 70, (float) al + (n - .47f) * 12); sea = Land.lerpColor(sea, 0xffe3edf5, ice * .92f);
                out[at] = (Land.lerpColor(sea, c, m) & 0xffffff) | (m < .3f && ice < .3f ? 1 : 2) << 24;
            }
            ground = out; GROUND.put(key, new Object[]{out});
        }
    }
}
