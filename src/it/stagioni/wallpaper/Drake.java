package it.stagioni.wallpaper;

import android.graphics.Bitmap;

/** Il drago: un modellino 3D disegnato punto per punto, con profondità, scaglie e luce del sole. Disegno originale. */
final class Drake {
    static final float L = 1.55f, UP = 1.25f, DOWN = .75f; // spazio attorno al corpo, in unità del drago
    private static final int SKIN = 0, BELLY = 1, HORN = 2, EYE = 3, WING = 4, SPINE = 5, RED = 6, CLOTH = 7, GOLD = 8, INK = 9;
    private static final float[][] COL = {{.400f, .205f, .660f}, {.930f, .860f, .830f}, {.800f, .740f, .620f}, {.95f, .95f, .92f}, {.110f, .540f, .560f}, {.100f, .480f, .520f}, {.80f, .22f, .17f}, {.17f, .20f, .44f}, {.90f, .68f, .22f}, {.12f, .05f, .10f}};
    Bitmap bmp; private Bitmap other; private int[] last = {0, 0, -1, -1}, lastOther = {0, 0, -1, -1}; float q; // due tele a turno: una si può ancora star mostrando
    int w, h; // punti per unità e misure
    private float[] z, nx, ny, nz, cr, cg, cb, sv, cov; private byte[] mat; private int[] out; private float C, N, ox, oy; private int x0, x1, y0, y1; private boolean blink;
    private final float[] P = new float[4];

    private void size(float s) {
        // con un po' di margine, perché la misura cambia durante il volo
        int nw = Math.round(2 * L * s), nh = Math.round((UP + DOWN) * s); q = s; ox = L * s; oy = UP * s; if (bmp != null && nw <= bmp.getWidth() && nh <= bmp.getHeight() && nw > w * .25f) { wipe(); return; }
        w = nw * 3 / 2; h = nh * 3 / 2; int n = w * h; z = new float[n]; nx = new float[n]; ny = new float[n]; nz = new float[n]; cr = new float[n]; cg = new float[n]; cb = new float[n]; sv = new float[n]; cov = new float[n]; mat = new byte[n]; out = new int[n]; bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); other = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); last = new int[]{0, 0, -1, -1}; lastOther = new int[]{0, 0, -1, -1}; x0 = w; y0 = h; x1 = -1; y1 = -1; wipe();
    }
    private void wipe() { for (int y = y0; y <= y1; y++) java.util.Arrays.fill(cov, y * w + x0, y * w + x1 + 1, 0); ax0 = x0; ay0 = y0; ax1 = x1; ay1 = y1; x0 = w; y0 = h; x1 = -1; y1 = -1; }
    private int ax0, ay0, ax1, ay1;

    /** Da modello (avanti, su, lato) a schermo: x, y, profondità, ingrandimento. */
    private float crouch, hc = 1, hs; private boolean inHead; // crouch: davanti si accuccia, coi piedi fermi; hc, hs: testa girata in giù
    private float sink(float a, float u) { return crouch * .10f * Math.max(0, Math.min(1, (a + .25f) / .42f)) * Math.max(0, Math.min(1, (u + .44f) / .38f)); }
    private void at(float a, float u, float l) { if (inHead) { float p = a - hx, g = u - hu; a = hx + p * hc + g * hs; u = hu + g * hc - p * hs; } else if (crouch > 0) u -= sink(a, u); u += run * rise + a * (run * rock + tilt); float n = -a * N + l * C, f = 1 + n * .13f; P[0] = ox + (a * C + l * N) * f * q; P[1] = oy - (u - n * .17f) * f * q; P[2] = n; P[3] = f; }

    private void ball(float a, float u, float l, float r, int m, float s, float k) {
        at(a, u, l); float X = P[0], Y = P[1], Z = P[2], R = r * P[3] * q, R2 = R * R; int xa = Math.max(0, (int) (X - R)), xb = Math.min(w - 1, (int) (X + R + 1)), ya = Math.max(0, (int) (Y - R)), yb = Math.min(h - 1, (int) (Y + R + 1)); if (xa > xb || ya > yb) return; x0 = Math.min(x0, xa); x1 = Math.max(x1, xb); y0 = Math.min(y0, ya); y1 = Math.max(y1, yb); float[] c = COL[m]; float iR = 1 / R;
        for (int y = ya; y <= yb; y++) { float dy = y - Y; int i = y * w + xa; for (int x = xa; x <= xb; x++, i++) { float dx = x - X, d = dx * dx + dy * dy; if (d >= R2) { float e = R + .5f - (float) Math.sqrt(d); if (e > 0 && cov[i] < e) { if (cov[i] == 0) put(i, Z, dx * iR, dy * iR, 0, c, m, s); cov[i] = e; } continue; }
            float b = (float) Math.sqrt(R2 - d), zz = Z + b * iR * r, e = Math.min(1, R + .5f - (float) Math.sqrt(d)); if (cov[i] < .999f) { if (cov[i] == 0 || zz > z[i]) put(i, zz, dx * iR, dy * iR, b * iR, c, m, s); if (e > cov[i]) cov[i] = e; continue; }
            float f = .5f + .5f * (zz - z[i]) / k; if (f <= 0) continue; if (f >= 1) { put(i, zz, dx * iR, dy * iR, b * iR, c, m, s); continue; }
            z[i] += (zz - z[i]) * f + k * f * (1 - f); nx[i] += (dx * iR - nx[i]) * f; ny[i] += (dy * iR - ny[i]) * f; nz[i] += (b * iR - nz[i]) * f; cr[i] += (c[0] - cr[i]) * f; cg[i] += (c[1] - cg[i]) * f; cb[i] += (c[2] - cb[i]) * f; if (f > .5f) { mat[i] = (byte) m; sv[i] = s; } } }
    }
    private void put(int i, float zz, float a, float b, float d, float[] c, int m, float s) { z[i] = zz; nx[i] = a; ny[i] = b; nz[i] = d; cr[i] = c[0]; cg[i] = c[1]; cb[i] = c[2]; mat[i] = (byte) m; sv[i] = s; }

    /** Tubo morbido lungo una curva che passa per i punti {avanti, su, lato, raggio}. */
    private void tube(int m, float k, float[]... v) {
        for (int i = 0; i < v.length - 1; i++) { float[] a = v[Math.max(0, i - 1)], b = v[i], c = v[i + 1], d = v[Math.min(v.length - 1, i + 2)]; float len = (float) Math.sqrt((c[0] - b[0]) * (c[0] - b[0]) + (c[1] - b[1]) * (c[1] - b[1]) + (c[2] - b[2]) * (c[2] - b[2])), step = Math.max(1.6f / q, .20f * Math.min(b[3], c[3])); int n = Math.max(1, Math.min(40, (int) Math.ceil(len / step)));
            for (int j = i == 0 ? 0 : 1; j <= n; j++) { float t = j / (float) n, t2 = t * t, t3 = t2 * t; float[] o = P2; for (int g = 0; g < 4; g++) o[g] = .5f * (2 * b[g] + (c[g] - a[g]) * t + (2 * a[g] - 5 * b[g] + 4 * c[g] - d[g]) * t2 + (3 * b[g] - a[g] - 3 * c[g] + d[g]) * t3); ball(o[0], o[1], o[2], Math.max(.002f, o[3]), m, i + t, k); } }
    }
    private final float[] P2 = new float[4];
    private static float[] v(float... a) { return a; }
    private static float[] mix(float[] a, float[] b, float t) { float[] o = new float[a.length]; for (int i = 0; i < o.length; i++) o[i] = a[i] + (b[i] - a[i]) * t; return o; }

    /** Triangolo di membrana: s0..s2 dicono quanto si è lontani dalle dita (0 sul dito, 1 a metà). */
    private void tri(float[] A, float[] B, float[] D, float sa, float sb, float sd) {
        at(A[0], A[1], A[2]); float ax = P[0], ay = P[1], az = P[2]; at(B[0], B[1], B[2]); float bx = P[0], by = P[1], bz = P[2]; at(D[0], D[1], D[2]); float dx = P[0], dy = P[1], dz = P[2]; float ar = (bx - ax) * (dy - ay) - (by - ay) * (dx - ax); if (Math.abs(ar) < .01f) return;
        float ux = (bx - ax) / q, uy = (by - ay) / q, uz = bz - az, vx = (dx - ax) / q, vy = (dy - ay) / q, vz = dz - az, gx = uy * vz - uz * vy, gy = uz * vx - ux * vz, gz = ux * vy - uy * vx, gl = (float) Math.sqrt(gx * gx + gy * gy + gz * gz) + 1e-9f; if (gz < 0) gl = -gl; gx /= gl; gy /= gl; gz /= gl; boolean under = (A[3] > 0) == (ar > 0);
        int xa = Math.max(0, (int) Math.floor(Math.min(ax, Math.min(bx, dx)))), xb = Math.min(w - 1, (int) Math.ceil(Math.max(ax, Math.max(bx, dx)))), ya = Math.max(0, (int) Math.floor(Math.min(ay, Math.min(by, dy)))), yb = Math.min(h - 1, (int) Math.ceil(Math.max(ay, Math.max(by, dy)))); if (xa > xb || ya > yb) return; x0 = Math.min(x0, xa); x1 = Math.max(x1, xb); y0 = Math.min(y0, ya); y1 = Math.max(y1, yb); float[] c = COL[WING];
        for (int y = ya; y <= yb; y++) for (int x = xa; x <= xb; x++) { float wb = ((x - ax) * (dy - ay) - (y - ay) * (dx - ax)) / ar, wd = ((bx - ax) * (y - ay) - (by - ay) * (x - ax)) / ar, wa = 1 - wb - wd; if (wa < -.002f || wb < -.002f || wd < -.002f) continue; int i = y * w + x; float zz = wa * az + wb * bz + wd * dz; if (cov[i] > 0 && zz < z[i]) continue; float s = wa * sa + wb * sb + wd * sd; put(i, zz, gx, gy, gz, c, WING, under ? -s - .001f : s); cov[i] = 1; }
    }
    private void wing(int sd, float flap, float rest) {
        double e = Math.toRadians(34 + 34 * flap), g = Math.toRadians(6 + 40 * flap - 12 * Math.abs(flap)), o = Math.toRadians(-8 + 34 * flap); float[] S = v(.10f, .11f, .085f);
        float[] E = mix(v(S[0] - .07f, S[1] + .27f * (float) Math.sin(e), S[2] + .27f * (float) Math.cos(e)), v(-.10f, .30f, .15f), rest), W = mix(v(E[0] + .17f, S[1] + .27f * (float) Math.sin(e) + .31f * (float) Math.sin(g), S[2] + .27f * (float) Math.cos(e) + .31f * (float) Math.cos(g)), v(.15f, .45f, .17f), rest);
        float[][] T = new float[5][]; float[] deg = {14, 46, 76, 104}, len = {.74f, .70f, .58f, .44f}, fa = {-.62f, -.64f, -.60f, -.46f}, fu = {.02f, -.12f, -.23f, -.29f}; for (int k = 0; k < 4; k++) { double r = Math.toRadians(deg[k]); float out = len[k] * (float) Math.cos(r), back = len[k] * (float) Math.sin(r); T[k] = mix(v(W[0] - back, W[1] + out * (float) Math.sin(o) - back * .10f, W[2] + out * (float) Math.cos(o)), v(W[0] + fa[k], W[1] + fu[k], W[2] + .05f + .012f * k), rest); } T[4] = mix(v(-.26f, .07f, .09f), v(-.20f, .10f, .11f), rest);
        float[][] all = {S, E, W, T[0], T[1], T[2], T[3], T[4]}; for (float[] b : all) b[2] *= sd;
        for (int k = 0; k < 4; k++) { float[] a = T[k], b = T[k + 1], root = k == 3 ? E : W; float pull = k == 3 ? .22f : .20f; float[] last = null; float ls = 0; int n = 8; for (int i = 0; i <= n; i++) { float t = i / (float) n, s = 4 * t * (1 - t); float[] m = mix(mix(a, b, t), root, pull * s); m = v(m[0], m[1] + .035f * s * (1 - rest * .6f), m[2], sd); if (i > 0) { float[] r = v(root[0], root[1], root[2], sd); tri(r, last, m, 0, ls, s); } last = m; ls = s; } if (k == 3) tri(v(E[0], E[1], E[2], sd), v(W[0], W[1], W[2], sd), v(a[0], a[1], a[2], sd), 0, 0, .3f); }
        tri(v(E[0], E[1], E[2], sd), v(T[4][0], T[4][1], T[4][2], sd), v(S[0], S[1], S[2], sd), 0, .3f, 0); tri(v(S[0], S[1], S[2], sd), mix(v(W[0], W[1], W[2], sd), v(S[0], S[1], S[2], sd), .05f), v(E[0], E[1], E[2], sd), 0, .2f, 0);
        tube(SKIN, .02f, v(S[0], S[1] - .03f, S[2] * .8f, .070f), v((S[0] + E[0]) / 2, (S[1] + E[1]) / 2, (S[2] + E[2]) / 2, .046f), v(E[0], E[1], E[2], .030f)); tube(SKIN, .015f, v(E[0], E[1], E[2], .032f), v((E[0] + W[0]) / 2, (E[1] + W[1]) / 2 + .012f, (E[2] + W[2]) / 2, .027f), v(W[0], W[1], W[2], .024f));
        for (int k = 0; k < 4; k++) { float[] m = mix(W, T[k], .5f); m[1] += .030f * (1 - rest * .5f); tube(SKIN, .006f, v(W[0], W[1], W[2], .019f), v(m[0], m[1], m[2], .012f), v(T[k][0], T[k][1], T[k][2], .005f)); } tube(HORN, .004f, v(W[0], W[1], W[2], .016f), v(W[0] + .05f, W[1] + .05f, W[2], .011f), v(W[0] + .07f, W[1] + .11f, W[2], .003f));
    }
    private void leg(int sd, float rest, float sw, boolean hind) {
        float[][] up = hind ? new float[][]{v(-.25f, -.02f, .085f, .125f), v(-.19f, -.16f, .125f, .078f), v(-.35f + sw, -.235f, .135f, .042f), v(-.45f + sw, -.30f, .135f, .034f)} : new float[][]{v(.17f, -.01f, .085f, .098f), v(.10f, -.15f, .130f, .056f), v(.20f - sw, -.235f, .135f, .040f), v(.25f - sw, -.315f, .135f, .034f)};
        float[][] dn = hind ? new float[][]{v(-.25f, -.04f, .090f, .125f), v(-.17f, -.19f, .135f, .082f), v(-.315f, -.325f, .145f, .043f), v(-.265f, -.440f, .150f, .038f)} : new float[][]{v(.17f, -.03f, .090f, .098f), v(.115f, -.19f, .135f, .058f), v(.185f, -.330f, .145f, .042f), v(.180f, -.440f, .150f, .038f)};
        float[][] g = new float[4][]; for (int i = 0; i < 4; i++) { g[i] = mix(up[i], dn[i], rest); g[i][2] *= sd; } if (walk > 0) { double ph = phase + (run > .05f ? (hind ? 0 : Math.PI * .95) + (sd > 0 ? .55 : 0) : hind == sd > 0 ? 0 : Math.PI); float go = (.11f + .13f * run) * walk * (float) Math.cos(ph), lift = (.055f + .075f * run) * walk * (float) Math.max(0, -Math.sin(ph)); for (int i = 1; i < 4; i++) { float k = i == 1 ? .25f : i == 2 ? .7f : 1; g[i][0] += go * k; g[i][1] += lift * k; } } tube(SKIN, .030f, g[0], g[1]); tube(SKIN, .016f, g[1], g[2], g[3]); float[] f = g[3]; float da = .030f + .055f * rest, du = -.050f * (1 - rest) - .010f * rest; if (hind) da = -.01f + .095f * rest;
        for (int k = -1; k <= 1; k++) { float l = f[2] + k * .030f, tl = k == 0 ? 1.15f : 1; float[] tip = v(f[0] + da * tl, f[1] + du * tl, l + k * .012f, .019f); tube(SKIN, .010f, v(f[0], f[1], f[2] + k * .016f, .026f), v(f[0] + da * .55f, f[1] + du * .4f + .010f, l, .023f), tip); tube(HORN, .003f, v(tip[0] + .010f, tip[1] + .002f, tip[2], .0125f), v(tip[0] + .032f, tip[1] - .004f - .010f * (1 - rest), tip[2], .008f), v(tip[0] + .050f, tip[1] - .016f - .010f * (1 - rest), tip[2], .002f)); }
    }
    private void spine(float a, float u, float s, float lean) { tube(SPINE, .006f, v(a + s * .15f, u - s * .25f, 0, s * .26f), v(a - s * lean * .4f, u + s * .40f, 0, s * .17f), v(a - s * lean, u + s, 0, s * .03f)); }

    /** yaw: direzione; flap: battito da -1 a 1; rest: 0 in volo, 1 a terra; t: secondi. Torna la bocca sullo schermo, rispetto al corpo. */
    void draw(float s, float yawC, float yawN, float flap, float rest, double t, int light, int haze, float mist, float alpha) {
        size(s); crouch = Math.max(0, dip); C = yawC; N = yawN; blink = t % 4.3 < .15; float br = (float) Math.sin(t * 1.7) * .005f, tl = rest * (1 - .75f * run), nod = rest * .02f * (float) Math.sin(t * .8) + (1 - rest) * flap * -.012f;
        float[][] tail = new float[8][]; float[] ta = {-.26f, -.40f, -.55f, -.71f, -.87f, -1.02f, -1.15f, -1.26f}, tr = {.135f, .098f, .073f, .055f, .041f, .030f, .021f, .012f}; for (int k = 0; k < 8; k++) { float f = k / 7f; tail[k] = v(ta[k] * (1 - .10f * rest * f), .02f - (.10f + .25f * tl) * (float) Math.sin(f * 2.5) + (.04f + .19f * tl) * f * f + .05f * f * (float) Math.sin(t * 2.2 - f * 3) + .14f * f * f * dip, (.06f + .16f * tl) * f * f + (.10f + .04f * tl) * f * (float) Math.sin(t * 1.3 - f * 2.8), tr[k]); } tube(SKIN, .03f, tail);
        float[] e = tail[7], d = tail[6]; float dx = e[0] - d[0], dy = e[1] - d[1]; for (int k = -1; k <= 1; k += 2) { float[] r = v(d[0], d[1], d[2], k), a = v(e[0] + dx * .2f, e[1] + .095f * k + dy, e[2], k), b = v(e[0] + dx * 1.3f, e[1] + dy * 1.3f, e[2], k); tri(r, a, b, 0, 1, .2f); tri(v(d[0], d[1], d[2] + .002f, -k), a, b, 0, 1, .2f); }
        float[] n1 = mix(v(.335f, .245f + nod, 0, .088f), v(.375f, .190f, 0, .086f), dip), n2 = mix(v(.375f, .360f + nod, 0, .075f), v(.475f, .185f, 0, .075f), dip), n3 = mix(v(.420f, .455f + nod, 0, .074f), v(.560f, .085f, 0, .074f), dip); // collo
        tube(SKIN, .04f, v(-.27f, .01f, 0, .145f), v(-.12f, .015f, 0, .150f + br), v(.04f, .020f, 0, .176f + br), v(.17f, .045f, 0, .165f), v(lerp(.27f, .275f, dip), lerp(.130f, .125f, dip), 0, .118f), n1, n2, n3);
        tube(BELLY, .035f, v(-.22f, -.050f, 0, .100f), v(-.10f, -.060f, 0, .108f), v(.04f, -.068f, 0, .124f), v(.17f, -.030f, 0, .122f), v(.285f, lerp(.070f, .060f, dip), 0, .084f), v(lerp(.360f, .378f, dip), lerp(.210f + nod, .150f, dip), 0, .061f), v(lerp(.405f, .450f, dip), lerp(.330f + nod, .140f, dip), 0, .050f), v(lerp(.440f, .525f, dip), lerp(.410f + nod, .060f, dip), 0, .044f));
        for (int k = -1; k <= 1; k += 2) { leg(k, rest, .018f * (float) Math.sin(t * 3.1 + k), true); leg(k, rest, .018f * (float) Math.sin(t * 2.7 + k), false); }
        float[] sa = {.335f, .300f, .255f, .195f, .115f, .030f, -.060f, -.150f, -.240f}, su = {.395f, .315f, .235f, .185f, .185f, .185f, .165f, .150f, .140f}, ss = {.075f, .085f, .092f, .095f, .095f, .092f, .086f, .078f, .070f}; float[] da = {.555f, .470f, .360f}, du = {.155f, .250f, .260f}; for (int k = 0; k < 9; k++) spine(k < 3 ? lerp(sa[k], da[k], dip) : sa[k], k < 3 ? lerp(su[k] + (k < 2 ? nod : 0), du[k], dip) : su[k], ss[k], k < 3 ? lerp(1.1f, .5f, dip) : .8f); for (int k = 1; k < 7; k++) { float[] m = tail[k]; at(m[0], m[1], m[2]); float z9 = .062f - .007f * k; tube(SPINE, .005f, v(m[0] + .01f, m[1] + m[3] * .85f, m[2], z9 * .26f), v(m[0] - z9 * .7f, m[1] + m[3] + z9 * .75f, m[2], .003f)); }
        hx = lerp(.455f, .600f, dip); hu = lerp(.505f + nod, .110f, dip); hu -= sink(hx, hu); hc = (float) Math.cos(pitch); hs = (float) Math.sin(pitch); inHead = true; head(hx, hu); at(hx + .285f, hu - .075f, 0); mouth[0] = (P[0] - ox) / q; mouth[1] = (P[1] - oy) / q; inHead = false; float fold = rest * (1 - open) * (1 - .16f * crouch - .10f * run); wing(-1, flap, fold); wing(1, flap, fold); shade(light, haze, mist, alpha);
    }
    /** Il folletto ladro, rosso come quello degli striscioni: cappuccio, orecchie lunghe e mani svelte. carry: da 0 a 1, braccia in alto con la sfera. */
    void imp(float s, float yawC, float yawN, float walk, float phase, float carry, double t, int light, int haze, float mist, float alpha) {
        size(s); C = yawC; N = yawN; blink = t % 3.1 < .12; hx = 99; crouch = 0; run = 0; tilt = 0; float bob = .018f * walk * (float) Math.abs(Math.sin(phase)), lean = .05f * walk * (1 - carry);
        for (int k = -1; k <= 1; k += 2) { double ph = phase + (k > 0 ? 0 : Math.PI); float go = .13f * walk * (float) Math.cos(ph), up = .08f * walk * (float) Math.max(0, -Math.sin(ph)); tube(CLOTH, .01f, v(0, -.25f + bob, k * .055f, .060f), v(.02f + go * .5f, -.35f + up * .6f, k * .065f, .046f), v(go, -.435f + up, k * .070f, .036f)); tube(INK, .008f, v(go - .01f, -.440f + up, k * .070f, .040f), v(go + .07f, -.446f + up, k * .075f, .034f), v(go + .125f, -.425f + up, k * .078f, .014f)); // scarpe a punta
            float hx1 = .17f + .02f * (float) Math.sin(t * 5 + k), hy1 = -.10f + .02f * (float) Math.sin(t * 6 + k * 2); float[] hand = mix(v(hx1, hy1 + bob, k * .085f), v(.02f, .345f + bob, k * .085f), carry), elbow = mix(v(.02f, -.19f + bob, k * .150f), v(.01f, .10f + bob, k * .215f), carry); tube(CLOTH, .01f, v(lean, -.085f + bob, k * .075f, .044f), v(elbow[0], elbow[1], elbow[2], .036f), v(hand[0], hand[1], hand[2], .030f)); ball(hand[0] + .012f, hand[1] + .01f, hand[2], .036f, RED, 0, .01f); }
        tube(CLOTH, .02f, v(-.01f, -.30f + bob, 0, .115f), v(lean * .4f, -.18f + bob, 0, .100f), v(lean, -.06f + bob, 0, .078f)); for (int i = 0; i < 14; i++) { double an = i * Math.PI / 7; ball(.100f * (float) Math.cos(an), -.215f + bob, .100f * (float) Math.sin(an), .020f, GOLD, 0, .008f); } // tunica e cintura
        float a = .03f + lean * 1.3f, u = .085f + bob; tube(RED, .012f, v(a, u, 0, .118f), v(a + .045f, u - .045f, 0, .088f), v(a + .070f, u - .085f, 0, .048f)); tube(RED, .010f, v(a + .100f, u - .005f, 0, .034f), v(a + .165f, u - .020f, 0, .026f), v(a + .215f, u - .045f, 0, .010f)); // viso, mento, naso
        tube(CLOTH, .015f, v(a - .045f, u + .045f, 0, .124f), v(a - .120f, u + .135f, 0, .072f), v(a - .215f, u + .155f, 0, .038f), v(a - .290f, u + .095f, 0, .014f)); // cappuccio
        for (int k = -1; k <= 1; k += 2) { ball(a + .088f, u + .030f, k * .050f, .033f, blink ? RED : EYE, k, .002f); tube(INK, .004f, v(a + .125f, u + .055f, k * .018f, .011f), v(a + .100f, u + .078f, k * .078f, .010f)); tube(RED, .010f, v(a - .01f, u + .005f, k * .100f, .034f), v(a - .04f, u + .050f, k * .190f, .026f), v(a - .09f, u + .105f, k * .290f, .006f)); tube(INK, .003f, v(a + .128f, u - .068f, k * .006f, .008f), v(a + .098f, u - .050f, k * .062f, .007f)); } // occhi, sopracciglia, orecchie, ghigno
        shade(light, haze, mist, alpha);
    }
    private float dip, pitch, walk, phase, run, rise, rock, tilt, open;
    /** up: muso in su (salita) o in giù (planata); wide: quanto le ali sono aperte mentre è ancora a terra. */
    void wings(float up, float wide) { tilt = up; open = wide; } final float[] mouth = new float[2];
    /** dip: collo giù (1) o tirato indietro (sotto 0); p: muso in giù, in radianti; w: quanto cammina; f: a che punto è il passo; g: quanto galoppa, a balzi. */
    void pose(float d, float p, float w, float f, float g) { run = g; dip = d + .30f * g; pitch = p + .10f * g; walk = w; phase = f; rise = .060f * (float) (1 + Math.sin(f + 2.2)); rock = .17f * (float) Math.sin(f + .6); }
    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }
    private float hx, hu;
    private void head(float a, float u) {
        tube(SKIN, .022f, v(a - .030f, u + .005f, 0, .088f), v(a + .050f, u + .005f, 0, .086f), v(a + .120f, u - .028f, 0, .062f), v(a + .200f, u - .050f, 0, .050f), v(a + .262f, u - .058f, 0, .043f)); // cranio e muso
        tube(BELLY, .012f, v(a + .010f, u - .070f, 0, .050f), v(a + .110f, u - .090f, 0, .042f), v(a + .190f, u - .100f, 0, .034f), v(a + .240f, u - .100f, 0, .026f)); // mandibola
        for (int k = -1; k <= 1; k += 2) { ball(a + .005f, u - .045f, k * .050f, .052f, SKIN, 0, .02f); ball(a + .255f, u - .036f, k * .022f, .024f, SKIN, 0, .012f);
            ball(a + .083f, u + .030f, k * .050f, .040f, blink ? SKIN : EYE, k, .002f); tube(SKIN, .006f, v(a + .020f, u + .066f, k * .068f, .020f), v(a + .075f, u + .070f, k * .068f, .021f), v(a + .135f, u + .042f, k * .046f, .015f)); tube(SKIN, .006f, v(a + .040f, u - .004f, k * .074f, .014f), v(a + .090f, u - .008f, k * .066f, .013f), v(a + .130f, u + .004f, k * .046f, .010f)); // arcata e palpebra
            tube(HORN, .008f, v(a - .030f, u + .060f, k * .050f, .036f), v(a - .100f, u + .125f, k * .075f, .030f), v(a - .195f, u + .165f, k * .105f, .020f), v(a - .290f, u + .225f, k * .120f, .005f));
            tube(SPINE, .006f, v(a - .045f, u - .015f, k * .075f, .024f), v(a - .110f, u - .005f, k * .125f, .014f), v(a - .170f, u + .015f, k * .160f, .003f)); tube(SPINE, .006f, v(a - .040f, u - .065f, k * .060f, .019f), v(a - .090f, u - .080f, k * .095f, .011f), v(a - .135f, u - .080f, k * .120f, .003f)); }
    }
    private static float near(float a, float b, float w) { float d = Math.abs(a - b) / w; return d >= 1 ? 0 : 1 - d * d; }

    private void shade(int light, int haze, float mist, float alpha) {
        x0 = Math.max(0, x0); y0 = Math.max(0, y0); float lr = (light >> 16 & 255) / 255f, lg = (light >> 8 & 255) / 255f, lb = (light & 255) / 255f, hr = (haze >> 16 & 255), hg = (haze >> 8 & 255), hb = (haze & 255); final float sx = -.48f, sy = -.68f, sz = .555f; // il sole sta in alto a sinistra, verso chi guarda
        for (int y = y0; y <= y1; y++) for (int i = y * w + x0, x = x0; x <= x1; x++, i++) {
            float cv = cov[i]; if (cv <= 0) { out[i] = 0; continue; }
            float a0 = nx[i], b0 = ny[i], c0 = nz[i], il = 1 / (float) Math.sqrt(a0 * a0 + b0 * b0 + c0 * c0 + 1e-6f); a0 *= il; b0 *= il; c0 *= il; int m = mat[i]; float r = cr[i], g = cg[i], b = cb[i], zz = z[i], f = 1 + zz * .13f, X = (x - ox) / q / f, U = (oy - y) / q / f + zz * .17f, A = X * C - zz * N, D = X * N + zz * C, spec = .10f, occ = 1, s = sv[i];
            if (m == SKIN || m == BELLY) {
                float ml = a0 * N + c0 * C, mu = -b0; // verso l'esterno: lato, su
                if (m == SKIN) { float cell = 21, p1 = Math.abs(ml) > .55f ? U : D, c1 = A * cell, r1 = p1 * cell * 1.15f; int row = (int) Math.floor(r1); float fr = r1 - row, fc = c1 + (row & 1) * .5f; fc -= Math.floor(fc); float ex = Math.abs(fc - .5f) * 2, edge = fr + ex * ex * .55f; float cut = Math.max(0, Math.min(1, (edge - .74f) / .22f)) * Math.max(0, Math.min(1, (1.40f - edge) / .2f)), k = 1.07f - .09f * edge - .15f * cut; int id = ((int) Math.floor(c1 + (row & 1) * .5f)) * 73 + row * 151; k *= .95f + .10f * ((id * id * 31 & 255) / 255f); r *= k; g *= k; b *= k; float top = .82f + .18f * (1 - Math.max(0, Math.min(1, mu))); r *= top; g *= top; b *= top; spec = .24f * (1 - .6f * cut); }
                else if (s > 0 && A < hx - .03f) { float q9 = s * 3.2f; q9 -= Math.floor(q9); float k = q9 > .86f ? .74f : .94f + .10f * q9; r *= k; g *= k; b *= k; spec = .08f; }
                if (A > hx - .05f && (A - hx) * hs + (U - hu) * hc > -.17f) { float p0 = A - hx, g0 = U - hu, a = p0 * hc - g0 * hs, u = g0 * hc + p0 * hs, mouth = -.066f - .012f * (float) Math.sin(a * 16) + (a < .07f ? (.07f - a) * .45f : 0); float k = near(u, mouth, .0085f) * (a > .0f ? 1 : 0); float no = Math.max(0, 1 - ((a - .285f) * (a - .285f) + (u + .030f) * (u + .030f) + (Math.abs(D) - .026f) * (Math.abs(D) - .026f)) / .00016f); k = Math.max(k, no); r += (.10f - r) * k; g += (.04f - g) * k; b += (.13f - b) * k; }
                occ = U < -.06f ? 1 - .38f * Math.min(1, (-.06f - U) / .18f) * (Math.abs(D) < .10f ? 1 : .45f) : 1;
            } else if (m == HORN) { float k = .80f + .20f * (float) Math.sin(s * 19); k = .86f + .14f * k; r *= k; g *= k; b *= k; spec = .22f; }
            else if (m == EYE) { float ga = (float) Math.cos(.62), gl = (float) Math.sin(.62) * s, na = a0 * C - c0 * N, nl = a0 * N + c0 * C, mu = -b0, dot = na * ga + nl * gl + mu * .05f, pa = Math.abs(na * gl - nl * ga) ; if (dot > .74f) { boolean slit = pa < .13f && Math.abs(mu) < .55f; float k = (dot - .74f) / .26f; r = slit ? .03f : .96f - .25f * (1 - k); g = slit ? .02f : .62f + .20f * k; b = slit ? .04f : .12f + .10f * k; } else if (dot > .68f) { r = .22f; g = .12f; b = .08f; } spec = 1.3f; }
            else if (m == GOLD) spec = .6f; else if (m == WING) { boolean un = s < 0; s = Math.abs(s); float vein = .90f + .10f * (float) Math.sin(s * 14); float k = (un ? .80f : 1) * vein * (.80f + .32f * s); r = r * k + .05f * s; g = g * k + .05f * s; b = b * k + .03f * s; spec = .07f; }
            float dl = a0 * sx + b0 * sy + c0 * sz; if (m == WING) dl = .25f + .60f * Math.abs(dl); float di = Math.max(0, (dl + .25f) / 1.25f); di *= di * .35f + .65f; float sky = .5f - .5f * b0, hz = Math.max(0, (dl + c0) * .5f), sp = (float) Math.pow(Math.max(0, (a0 * sx + b0 * sy + c0 * (sz + 1)) / 1.763f), m == EYE ? 60 : 18) * spec, rim = (float) Math.pow(1 - Math.max(0, c0), 3) * .20f * sky;
            float ar = (.34f + .20f * sky) * occ, R = r * (ar + 1.15f * di * occ) + .05f * (1 - sky) * r + sp + rim * .75f, G = g * (ar * 1.02f + 1.12f * di * occ) + .07f * (1 - sky) * g + sp + rim * .80f, B = b * (ar * 1.15f + 1.02f * di * occ) + sp * .9f + rim;
            R = tone(R) * lr * 255; G = tone(G) * lg * 255; B = tone(B) * lb * 255; R += (hr - R) * mist; G += (hg - G) * mist; B += (hb - B) * mist; out[i] = (int) (255 * Math.min(1, cv) * alpha) << 24 | (int) Math.min(255, R) << 16 | (int) Math.min(255, G) << 8 | (int) Math.min(255, B);
        }
        for (int y = ay0; y <= ay1; y++) for (int x = ax0; x <= ax1; x++) if (cov[y * w + x] <= 0) out[y * w + x] = 0;
        Bitmap g = bmp; bmp = other; other = g; int[] o = last; last = lastOther; lastOther = o; int lx = Math.min(x0, last[2] < 0 ? w : last[0]), ly = Math.min(y0, last[2] < 0 ? h : last[1]), hx2 = Math.max(x1, last[2]), hy = Math.max(y1, last[3]); if (hx2 >= lx && hy >= ly) bmp.setPixels(out, ly * w + lx, w, lx, ly, hx2 - lx + 1, hy - ly + 1); last[0] = x0; last[1] = y0; last[2] = x1; last[3] = y1;
    }
    private static float tone(float v) { return v <= .7f ? v : .7f + (v - .7f) * .62f / (1 + (v - .7f) * .62f); }
}
