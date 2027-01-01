package it.stagioni.wallpaper;

import android.graphics.*;
import java.util.Random;

/** Il paesaggio di un certo giorno dell'anno, disegnato una volta sola in colori "a mezzogiorno".
 *  Luce, foschia e notte vengono applicate dopo, a ogni fotogramma, da Scene. */
final class Land {
    static final int VALLE = 0, MARE = 1, CITTA = 2, LAGO = 3, SPAZIO = 4, COLLINE = 5, GIAPPONE = 6, VILLAGGIO = 7, DESERTO = 8, CASCATA = 9, DRAGHI = 10;
    static final String[] NAMES = {"Valle", "Mare", "Città", "Lago", "Spazio", "Colline", "Giappone", "Villaggio", "Deserto", "Cascata", "Draghi"};
    final int kind, w, h, lw, day, snowStep;
    final Bitmap[] layer = new Bitmap[4];
    final float[] top = new float[4];
    Bitmap trunk, leavesBack, leavesFront;
    float treeX, treeY, treeS, houseX, houseY, houseS; // coordinate nel piano allargato lw
    int leafColor; float leafDensity;
    float waterY; int waterAfter = -1;      // pelo dell'acqua (px) e piano dopo il quale disegnarla
    float beaconX, beaconY;                 // lanterna del faro, sul piano 2
    final java.util.ArrayList<float[]> lights = new java.util.ArrayList<>(); // x0,y0,x1,y1,piano,raggio alone,soglia
    Space space; String key = "";           // solo per lo spazio
    float[] fire, falls;                    // fuoco del campo (piano 2); cascata: x, y del bordo, y del laghetto, mezza larghezza in basso
    Bitmap flag; float[] flags, door; float[] portal, chest; float[][] gems; Bitmap[] isles; // draghi: portale (x, base, altezza), gemme (x, y, misura), isole sospese
    float[] smoke;                          // x, y, scala sul piano 2
    static final float FARO = .335f; // posizione del faro, frazione della larghezza
    static float horizon(int kind) { return kind == MARE ? .60f : kind == CITTA ? .55f : .50f; }

    // --- calendario: giorno, colore chioma, densità chioma*100, colore erba, fiori*100
    private static final int[][] CAL = {
        {1, 0x8a6a45, 0, 0x8d9068, 0}, {55, 0x9a8a50, 0, 0x8c9a62, 0}, {75, 0xf2b8c8, 25, 0x86a855, 15},
        {95, 0xf7c3d2, 85, 0x7db04e, 60}, {115, 0xf0bccb, 85, 0x74b047, 100}, {130, 0x9ccb5a, 90, 0x6fae44, 100},
        {165, 0x5f9f3e, 100, 0x74a640, 70}, {205, 0x4d8a38, 100, 0x9aa748, 35}, {245, 0x6b9440, 100, 0x9da24c, 15},
        {270, 0xb7a03c, 100, 0x96a04c, 5}, {290, 0xe0892c, 98, 0x9a9a4c, 0}, {310, 0xcf5a26, 80, 0x98904e, 0},
        {328, 0xa34a28, 32, 0x918a55, 0}, {342, 0x8a5030, 4, 0x8f8c60, 0}, {366, 0x8a6a45, 0, 0x8d9068, 0}};

    static int lerpColor(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int l = Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return 0xff000000 | clamp(r) << 16 | clamp(g) << 8 | clamp(l);
    }
    static int clamp(int v) { return v < 0 ? 0 : Math.min(v, 255); }
    static int mul(int c, float f) {
        return 0xff000000 | clamp((int) (((c >> 16) & 255) * f)) << 16 | clamp((int) (((c >> 8) & 255) * f)) << 8 | clamp((int) ((c & 255) * f));
    }
    static float smooth(float a, float b, float x) { x = Math.max(0, Math.min(1, (x - a) / (b - a))); return x * x * (3 - 2 * x); }

    private static float hash(int x, int y) {
        int n = x * 374761393 + y * 668265263; n = (n ^ (n >>> 13)) * 1274126177;
        return ((n ^ (n >>> 16)) & 0xffff) / 65535f;
    }
    static float noise(float x, float y) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y);
        float u = x - xi, v = y - yi; u = u * u * (3 - 2 * u); v = v * v * (3 - 2 * v);
        return (hash(xi, yi) * (1 - u) + hash(xi + 1, yi) * u) * (1 - v) + (hash(xi, yi + 1) * (1 - u) + hash(xi + 1, yi + 1) * u) * v;
    }
    static float fbm(float x, float y, int oct) {
        float s = 0, a = .5f;
        for (int i = 0; i < oct; i++) { s += a * noise(x, y); x = x * 2.03f + 17.1f; y = y * 2.03f + 9.7f; a *= .5f; }
        return s;
    }

    final float snow, U;
    int grass; private float flowers; float[][] xmas; // lucine dell'abete: x, y in unità treeS, fase

    Land(Space.View v, int w, int h) {
        kind = SPAZIO; this.w = w; this.h = h; day = v.day; snowStep = 0; lw = w; snow = 0; U = Math.min(w, h * .6f); key = v.key(); space = new Space(v, w, h);
    }

    Land(int kind, int w, int h, int day, int snowStep) {
        this.kind = kind; this.w = w; this.h = h; this.day = day; this.snowStep = snowStep;
        lw = Math.round(w * 1.2f); snow = snowStep / 4f; U = Math.min(w, h * .6f);
        for (int i = 1; i < CAL.length; i++) if (day <= CAL[i][0] || i == CAL.length - 1) {
            int[] a = CAL[i - 1], b = CAL[i];
            float t = Math.max(0, Math.min(1, (day - a[0]) / (float) (b[0] - a[0])));
            leafColor = lerpColor(a[1], b[1], t); leafDensity = (a[2] + (b[2] - a[2]) * t) / 100f;
            grass = lerpColor(a[3], b[3], t); flowers = (a[4] + (b[4] - a[4]) * t) / 100f;
            break;
        }
        if (kind == MARE) { mountains(0, .50f, .604f, 2); mountains(1, .52f, .625f, 1); coast(); waterY = .60f * h; waterAfter = 0; }
        else if (kind == CITTA) { mountains(0, .44f, .72f, 2); skyline(); palazzi(); }
        else if (kind == COLLINE) { mountains(0, .44f, .72f, 2); Places.hills(this); }
        else if (kind == GIAPPONE) {
            if (day > 70 && day < 124) { leafColor = 0xfff5b3cb; leafDensity = Math.max(leafDensity, .95f * smooth(72, 88, day)); } else if (day > 262 && day < 340) leafColor = lerpColor(leafColor, 0xffc62f22, smooth(262, 300, day) * .85f); // ciliegio, poi acero
            mountains(0, .38f, .73f, 2); mountains(1, .56f, .74f, 2); Places.japan(this); waterY = .715f * h; waterAfter = 2; }
        else if (kind == VILLAGGIO) { mountains(0, .30f, .72f, 2); Places.alps(this); leafDensity = 0; }
        else if (kind == DESERTO) { Desert.build(this); leafDensity = 0; }
        else if (kind == CASCATA) { Falls.build(this); waterY = Falls.BASE * h; waterAfter = 2; }
        else if (kind == DRAGHI) Dragons.build(this);
        else { mountains(0, .37f, .70f, 2); mountains(1, .52f, .78f, 2); forest(); if (kind == LAGO) { waterY = .715f * h; waterAfter = 2; } }
        meadow(); tree();
    }

    float ridge(int i, float x) { // quota della cresta, frazione dell'altezza
        if (kind == MARE) {
            if (i == 0) return .603f - .062f * fbm(x * 3.1f + 12, 6.2f, 5) * smooth(.95f, .35f, x);
            if (i == 1) { float d = (x - .70f) / .10f; return .640f - .058f * (float) Math.sqrt(Math.max(0, 1 - d * d)) - .02f * fbm(x * 22, 3, 3); }
            if (i == 2) { // il promontorio finisce con un terrazzo piano per il faro, poi scende a picco
                float flat = smooth(.27f, FARO - .035f, x), top = .535f + .03f * (float) Math.sin(x * 9 + 1.2f) + .018f * fbm(x * 14, 2.2f, 4);
                return top * (1 - flat) + .538f * flat + .22f * smooth(FARO + .055f, FARO + .15f, x + .035f * (fbm(x * 40, 7, 3) - .45f));
            }
            return .868f - .020f * (float) Math.sin(x * 3.4f + 3.3f) + .004f * (float) Math.sin(x * 11);
        }
        if (kind == CITTA) {
            if (i == 0) return .60f - .06f * fbm(x * 2.4f + 21, 4.4f, 5);
            if (i == 3) return .845f - .012f * (float) Math.sin(x * 3.6f + 1.1f);
        }
        if (kind == LAGO) {
            if (i == 0) x += 2.37f;
            if (i == 2) return .694f + .014f * (float) Math.sin(x * 5 + 4) - .022f * fbm(x * 4 + 3, 5.5f, 3);
            if (i == 3) return .872f + .028f * (float) Math.sin(x * 3.3f + 4.6f) + .005f * (float) Math.sin(x * 10);
        }
        if (kind == COLLINE) {
            if (i == 0) return .592f - .050f * (float) Math.sin(x * 4.1f + .4f) * .5f - .055f * fbm(x * 2.1f + 31, 2.4f, 3);
            if (i == 1) return .612f - .030f * (float) Math.sin(x * 4.4f - 1.1f) - .012f * (float) Math.sin(x * 9 + 2);
            if (i == 2) return .690f + .016f * (float) Math.sin(x * 3.6f + .9f);
            return .838f - .014f * (float) Math.sin(x * 3.3f + 2.2f) + .004f * (float) Math.sin(x * 10);
        }
        if (kind == GIAPPONE) {
            if (i == 0) { float d = Math.abs(x - .50f), cone = Math.min(.865f + .016f * noise(x * 90, 2), (float) Math.exp(-d * 4.3f)); return .690f - .285f * cone - .012f * fbm(x * 12, 4, 4) * (1 - cone); }
            if (i == 1) return .672f - .085f * fbm(x * 3.4f + 14, 7.7f, 4) - .02f * (float) Math.cos(x * 6.2f);
            if (i == 2) return .692f - .010f * fbm(x * 5, 3, 3) + .040f * smooth(.395f, .425f, x) * smooth(.655f, .625f, x);
            return .872f + .022f * (float) Math.sin(x * 3.3f + 4.2f) + .005f * (float) Math.sin(x * 10);
        }
        if (kind == VILLAGGIO) {
            if (i == 0) { float n = 0, a = .5f, f = 2.9f; for (int k = 0; k < 7; k++) { n += a * (1 - Math.abs(2 * noise(x * f + k * 5.1f + 8.2f, 4.5f) - 1)); a *= .50f; f *= 2.05f; } return .665f - .335f * n * (.62f + .38f * (float) Math.sin(x * 3.4f + .5f)); }
            if (i == 1) return .648f - .10f * Math.abs(x - .45f) - .06f * fbm(x * 3 + 22, 1.3f, 4);
            if (i == 2) return .700f + .010f * (float) Math.sin(x * 5 + 1);
            return .838f - .018f * (float) Math.sin(x * 3.1f + .9f) + .004f * (float) Math.sin(x * 11);
        }
        if (kind == DESERTO) return Desert.ridge(i, x);
        if (kind == CASCATA) return Falls.ridge(i, x);
        if (kind == DRAGHI) return Dragons.ridge(i, x);
        if (i == 0) {
            float n = 0, a = .5f, f = 2.3f;
            for (int k = 0; k < 6; k++) { n += a * (1 - Math.abs(2 * noise(x * f + k * 7.3f + 3.4f, 1.5f) - 1)); a *= .47f; f *= 2.1f; }
            return .665f - .245f * n * (.55f + .45f * (float) Math.sin(x * 2.6f + .55f));
        }
        if (i == 1) return .655f - .10f * fbm(x * 2.6f + 40, 3.3f, 5) + .02f * (float) Math.cos(x * 5);
        if (i == 2) return .708f + .022f * (float) Math.sin(x * 4.2f + 2.2f) - .02f * fbm(x * 3 + 9, 8.8f, 3);
        return .792f - .022f * (float) Math.sin(x * 3.1f + .3f) + .006f * (float) Math.sin(x * 9);
    }

    float shore(float x) { return ridge(3, x); }

    void mountains(int i, float t0, float t1, int q) {
        int bw = lw / q, y0 = (int) (t0 * h), bh = (int) ((t1 - t0) * h) / q;
        int[] px = new int[bw * bh];
        float winter = .5f + .5f * (float) Math.cos((day - 25) / 365f * 2 * Math.PI);
        boolean peaks = i == 0 && (kind == VALLE || kind == LAGO || kind == GIAPPONE || kind == VILLAGGIO || kind == CASCATA);
        float line = kind == CASCATA && peaks ? .40f + .20f * winter * winter + .3f * snow : kind == GIAPPONE && peaks ? .470f + .075f * winter * winter + .3f * snow : peaks ? .47f + .17f * winter * winter + .3f * snow : .30f + .55f * snow;
        int rock = kind == MARE && i > 0 ? 0xffa79a86 : i == 0 ? 0xff7b8498 : lerpColor(0xff6f8070, grass, .35f), low = i == 0 ? 0xff6d8088 : lerpColor(0xff4f6e4c, grass, .35f);
        if (kind == COLLINE) { rock = lerpColor(0xff7f9a80, grass, .30f); low = lerpColor(0xff7d9470, grass, .45f); }
        if (kind == GIAPPONE) { if (i == 0) { rock = 0xff66789a; low = 0xff7488a0; } else { rock = lerpColor(0xff5c7f62, grass, .25f); low = lerpColor(0xff4a6d4c, grass, .25f); } }
        if (kind == DESERTO) { rock = 0xffb5694c; low = 0xffd59a6c; }
        if (kind == DRAGHI) { rock = 0xff8d7cc4; low = lerpColor(0xff6fa79a, grass, .25f); }
        float sc = 3.2f / U;
        for (int x = 0; x < bw; x++) {
            float fx = x * q, r = ridge(i, fx / lw) * h;
            for (int y = Math.max(0, (int) ((r - y0) / q) - 1); y < bh; y++) {
                float yy = y0 + y * q, dep = (yy - r) / h;
                float cover = Math.max(0, Math.min(1, (yy - r) / q + .5f));
                // rilievo: rumore stirato lungo il pendio, illuminato da sinistra
                float nx = fx * sc * 1.7f, ny = yy * sc * 1.5f, wx = fbm(nx + 5, ny + 2, 3) * .8f;
                float n0 = fbm(nx + wx, ny, 5), n1 = fbm(nx + wx + .07f, ny + .03f, 5);
                float slope = (ridge(i, (fx + U * .02f) / lw) - ridge(i, (fx - U * .02f) / lw)) * h / (U * .04f);
                float lit = .84f + (n0 - n1) * 3.4f - Math.max(-1, Math.min(1, slope)) * .20f * (1 - smooth(0, .12f, dep));
                lit = Math.max(.5f, Math.min(1.22f, lit));
                int c = lerpColor(rock, low, smooth(.02f, .13f, dep + (n0 - .5f) * .05f));
                float s = 1 - smooth(-.012f, .012f, yy / h - line + (n0 - .48f) * .13f);
                if (kind == VILLAGGIO && peaks) s *= 1 - .80f * (1 - smooth(.70f, .86f, lit)) * (1 - .6f * snow); // roccia nuda sulle pareti in ombra
                if (!peaks) s *= smooth(0, .2f, snow);
                if (s > 0) c = lerpColor(c, 0xfff4f7fc, s * .95f);
                c = mul(c, s > .5f ? .55f + lit * .45f : lit);
                px[y * bw + x] = (c & 0xffffff) | (int) (cover * 255) << 24;
            }
        }
        layer[i] = Bitmap.createBitmap(px, bw, bh, Bitmap.Config.ARGB_8888); if (q == 1) layer[i] = layer[i].copy(Bitmap.Config.ARGB_8888, true);
        top[i] = y0;
    }

    Canvas begin(int i, float t0, float t1) {
        top[i] = (int) (t0 * h);
        layer[i] = Bitmap.createBitmap(lw, (int) Math.ceil(t1 * h - top[i]) + 1, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(layer[i]); c.translate(0, -top[i]); return c;
    }

    Path hill(int i, float bottom) {
        Path p = new Path(); p.moveTo(-5, bottom);
        for (int x = -5; x <= lw + 8; x += 6) p.lineTo(x, ridge(i, x / (float) lw) * h);
        p.lineTo(lw + 8, bottom); p.close(); return p;
    }

    private void forest() {
        Canvas c = begin(2, .60f, .88f); Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); Random r = new Random(5);
        int g = lerpColor(mul(grass, .86f), 0xffe9eff6, snow * .92f);
        p.setShader(new LinearGradient(0, .69f * h, 0, .86f * h, mul(g, 1.08f), mul(g, .74f), Shader.TileMode.CLAMP));
        c.drawPath(hill(2, .88f * h), p); p.setShader(null);
        houseX = lw * (kind == LAGO ? .50f : .30f); houseS = U * .085f; houseY = kind == LAGO ? .7135f * h : ridge(2, .30f) * h + U * .05f;
        // campi morbidi
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(U * .004f);
        for (int k = 0; k < 9; k++) {
            Path f = new Path(); float off = .012f + k * .010f; p.setColor(mul(g, k % 2 == 0 ? .93f : 1.07f)); p.setAlpha(110);
            for (int x = 0; x <= lw; x += 10) { float y = (ridge(2, x / (float) lw) + off + .008f * (float) Math.sin(x / (float) lw * 6 + k)) * h; if (x == 0) f.moveTo(x, y); else f.lineTo(x, y); }
            c.drawPath(f, p);
        }
        p.setStyle(Paint.Style.FILL);
        for (int row = 0; row < 3; row++) for (int k = 0; k < 62; k++) {
            float fx = r.nextFloat(), x = fx * lw, clump = noise(fx * 7 + row * 5, 4.4f);
            float s = U * (.045f + .045f * r.nextFloat()) * (.8f + row * .22f);
            if (clump < .42f || Math.abs(x - houseX) < U * .13f && row > 0) continue;
            float y = ridge(2, fx) * h + U * (.004f + row * .028f);
            boolean broad = r.nextFloat() < .38f;
            if (broad) broadleaf(c, p, r, x, y, s * .8f); else conifer(c, p, r, x, y, s);
        }
        house(c, p);
    }

    void conifer(Canvas c, Paint p, Random r, float x, float y, float s) {
        int g = lerpColor(0xff2f5a45, 0xff456b42, r.nextFloat());
        p.setColor(0xff4a3b30); c.drawRect(x - s * .03f, y - s * .15f, x + s * .03f, y, p);
        for (int k = 0; k < 5; k++) {
            float b = y - s * (.1f + k * .18f), wd = s * (.30f - k * .052f), hh = s * .34f;
            for (int side = 0; side < 2; side++) {
                Path t = new Path(); t.moveTo(x, b - hh); t.lineTo(x + (side == 0 ? -wd : wd), b + s * .02f); t.lineTo(x, b - s * .02f); t.close();
                p.setColor(mul(g, side == 0 ? 1.18f : .82f)); c.drawPath(t, p);
                if (snow > 0) {
                    Path n = new Path(); float q = .35f + .4f * snow; n.moveTo(x, b - hh); n.lineTo(x + (side == 0 ? -wd : wd) * q, b - hh * (1 - q)); n.lineTo(x, b - hh * (1 - q * .7f)); n.close();
                    p.setColor(side == 0 ? 0xfff6f9ff : 0xffd3ddeb); c.drawPath(n, p);
                }
            }
        }
    }

    void broadleaf(Canvas c, Paint p, Random r, float x, float y, float s) {
        p.setColor(0xff5a4838); p.setStrokeWidth(s * .05f); p.setStyle(Paint.Style.STROKE);
        c.drawLine(x, y, x, y - s * .5f, p); p.setStrokeWidth(s * .022f);
        for (int k = 0; k < 7; k++) { float a = -1.57f + (k - 3) * .33f; c.drawLine(x, y - s * .4f, x + (float) Math.cos(a) * s * .42f, y - s * .45f + (float) Math.sin(a) * s * .42f, p); }
        p.setStyle(Paint.Style.FILL);
        boolean blossom = day > 80 && day < 122 && r.nextFloat() < .4f;
        int col = blossom ? leafColor : day > 80 && day < 130 ? 0xff8dbb55 : leafColor;
        col = lerpColor(col, 0xff6a8a3c, r.nextFloat() * .3f);
        int n = (int) (70 * leafDensity);
        for (int k = 0; k < n; k++) {
            float a = r.nextFloat() * 6.28f, d = (float) Math.sqrt(r.nextFloat()), dx = (float) Math.cos(a) * d * .36f, dy = (float) Math.sin(a) * d * .36f;
            p.setColor(mul(col, .88f - dx * .35f - dy * .6f + r.nextFloat() * .12f));
            c.drawCircle(x + dx * s, y - s * .68f + dy * s, s * (.05f + r.nextFloat() * .05f), p);
        }
    }

    private void house(Canvas c, Paint p) {
        float x = houseX, y = houseY, s = houseS;
        p.setColor(0xffe9dcc4); c.drawRect(x - s * .5f, y - s * .5f, x + s * .5f, y, p);
        p.setColor(0xffcbb898); c.drawRect(x + s * .12f, y - s * .5f, x + s * .5f, y, p);
        p.setColor(0xff8c6a58); c.drawRect(x + s * .2f, y - s * .98f, x + s * .33f, y - s * .6f, p);
        Path t = new Path(); t.moveTo(x - s * .62f, y - s * .45f); t.lineTo(x - s * .36f, y - s * .9f); t.lineTo(x + s * .36f, y - s * .9f); t.lineTo(x + s * .62f, y - s * .45f); t.close();
        p.setColor(lerpColor(0xffb0563c, 0xfff3f7fd, snow > 0 ? .5f + snow * .5f : 0)); c.drawPath(t, p);
        p.setColor(0xff6b4a36); c.drawRect(x + s * .22f, y - s * .32f, x + s * .38f, y, p);
        smoke = new float[]{x + s * .27f, y - s, s};
        window(c, p, x - s * .38f, y - s * .34f, x - s * .22f, y - s * .15f, 2, 0, 0); window(c, p, x - s * .11f, y - s * .34f, x + s * .05f, y - s * .15f, 2, s * 1.7f, 0);
    }
    /** Toglie le luci del piano 2 che finiscono dietro un edificio disegnato davanti. */
    void cover(float x0, float y0, float x1, float y1) { lights.removeIf(q -> q[4] == 2 && q[2] > x0 && q[0] < x1 && q[3] > y0 && q[1] < y1); }
    void window(Canvas c, Paint p, float x0, float y0, float x1, float y1, int plane, float glow, float at) {
        p.setColor(0xff6d8797); c.drawRect(x0, y0, x1, y1, p); lights.add(new float[]{x0, y0, x1, y1, plane, glow, at});
    }

    // --- mare: promontorio con paese e faro
    private void coast() {
        mountains(2, .38f, .705f, 1);
        Canvas c = new Canvas(layer[2]); c.translate(0, -top[2]); Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); Random r = new Random(9);
        int[] wall = {0xffe8b36b, 0xffd9775a, 0xfff0dcae, 0xffe59a86, 0xffc9d2b4, 0xfff2c98a};
        float x = lw * FARO, y = ridge(2, FARO) * h + U * .004f, s = U * .23f, lx = x, ly = y;
        for (int row = 0; row < 4; row++) for (int k = 0; k < 6; k++) {
            float bw = U * (.050f + .018f * r.nextFloat()); x = lw * .025f + k * U * .066f + (row % 2) * U * .03f; y = (ridge(2, x / lw) + .034f + row * .030f) * h; float bh = U * (.075f + .045f * r.nextFloat());
            if (x > lw * .335f || y > .694f * h || r.nextFloat() < .12f) continue;
            if (x + bw * 1.1f > lx - s * .14f && y - bh - bw * .34f < ly + U * .006f) continue; // niente case addosso al faro
            int col = wall[r.nextInt(wall.length)]; p.setColor(col); c.drawRect(x, y - bh, x + bw, y, p); p.setColor(mul(col, .78f)); c.drawRect(x + bw * .78f, y - bh, x + bw, y, p);
            Path t = new Path(); t.moveTo(x - bw * .08f, y - bh); t.lineTo(x + bw * .5f, y - bh - bw * .32f); t.lineTo(x + bw * 1.08f, y - bh); t.close(); p.setColor(lerpColor(0xffb3593f, 0xfff3f7fd, snow > 0 ? .5f + snow * .5f : 0)); c.drawPath(t, p);
            for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) { float wx = x + bw * (.14f + a * .34f), wy = y - bh * (.86f - b * .42f); window(c, p, wx, wy, wx + bw * .17f, wy + bh * .20f, 2, a + b == 0 ? U * .05f : 0, r.nextFloat() * .8f); }
        }
        for (int k = 0; k < 16; k++) { float fx = .02f + r.nextFloat() * .26f; conifer(c, p, r, fx * lw, ridge(2, fx) * h + U * .015f, U * (.035f + .025f * r.nextFloat())); }
        x = lx; y = ly; // faro, con il suo basamento
        p.setColor(0xff8f8678); c.drawRect(x - s * .15f, y - s * .035f, x + s * .15f, y + s * .012f, p); p.setColor(0xffb3aa9a); c.drawRect(x - s * .15f, y - s * .035f, x + s * .15f, y - s * .018f, p); y -= s * .03f;
        Path t = new Path(); t.moveTo(x - s * .11f, y); t.lineTo(x - s * .07f, y - s * .76f); t.lineTo(x + s * .07f, y - s * .76f); t.lineTo(x + s * .11f, y); t.close();
        p.setShader(new LinearGradient(x - s * .1f, 0, x + s * .1f, 0, 0xfffbf7ee, 0xffc4bfb6, Shader.TileMode.CLAMP)); c.drawPath(t, p); p.setShader(null);
        c.save(); c.clipPath(t); p.setColor(0xffc94a3c); c.drawRect(x - s, y - s * .62f, x + s, y - s * .47f, p); c.drawRect(x - s, y - s * .30f, x + s, y - s * .15f, p); c.restore();
        p.setColor(0xff3d4650); c.drawRect(x - s * .10f, y - s * .78f, x + s * .10f, y - s * .745f, p); p.setColor(0xffdfe9ea); c.drawRect(x - s * .055f, y - s * .89f, x + s * .055f, y - s * .78f, p);
        p.setColor(0xffb8392f); Path k = new Path(); k.moveTo(x - s * .08f, y - s * .88f); k.lineTo(x, y - s * .98f); k.lineTo(x + s * .08f, y - s * .88f); k.close(); c.drawPath(k, p);
        p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); // spuma e scogli alla base
        for (int j = 0; j < 70; j++) { float fx = r.nextFloat() * .455f * lw, len = U * (.01f + .03f * r.nextFloat()), fy = .7035f * h - r.nextFloat() * U * .010f; p.setColor(j % 3 == 0 ? 0xff6f675c : 0xe6f4fafc); p.setStrokeWidth(U * (.003f + .004f * r.nextFloat())); c.drawLine(fx, fy, fx + len, fy, p); }
        p.setStyle(Paint.Style.FILL);
        beaconX = x; beaconY = y - s * .835f;
    }

    // --- città: profilo lontano con cupola e campanile, poi i palazzi sul parco
    private void skyline() {
        Canvas c = begin(1, .50f, .80f); Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); Random r = new Random(14); float base = .80f * h, white = snow > 0 ? .4f + .5f * snow : 0;
        for (float x = -U * .03f; x < lw; ) {
            float bw = U * (.06f + .07f * r.nextFloat()), bh = h * (.135f + .06f * r.nextFloat()); int col = lerpColor(0xffb79a86, 0xff9aa0ac, r.nextFloat());
            p.setColor(col); c.drawRect(x, base - bh, x + bw, base, p); p.setColor(lerpColor(mul(col, .72f), 0xfff3f7fd, white)); c.drawRect(x - U * .003f, base - bh, x + bw + U * .003f, base - bh + U * .011f, p);
            for (float wy = base - bh + U * .025f; wy < .74f * h; wy += U * .026f) for (float wx = x + U * .010f; wx < x + bw - U * .012f; wx += U * .018f) if (r.nextFloat() < .5f) { p.setColor(0xff7d8593); c.drawRect(wx, wy, wx + U * .007f, wy + U * .012f, p); if (r.nextFloat() < .4f) lights.add(new float[]{wx, wy, wx + U * .007f, wy + U * .012f, 1, 0, r.nextFloat()}); }
            x += bw;
        }
        float x = lw * .33f, y = .625f * h, d = U * .115f; // cupola
        p.setColor(0xffcdb9a0); c.drawRect(x - d * .92f, y - d * .1f, x + d * .92f, base, p); p.setColor(0xffb9a48c); for (int k = -3; k <= 3; k++) c.drawRect(x + k * d * .26f - d * .05f, y + d * .05f, x + k * d * .26f + d * .05f, y + d * .5f, p);
        Path q = new Path(); q.moveTo(x - d * .85f, y - d * .1f); q.cubicTo(x - d * .8f, y - d * .95f, x - d * .3f, y - d * 1.25f, x, y - d * 1.3f); q.cubicTo(x + d * .3f, y - d * 1.25f, x + d * .8f, y - d * .95f, x + d * .85f, y - d * .1f); q.close();
        p.setShader(new LinearGradient(x - d, 0, x + d, 0, lerpColor(0xffa3c0b0, 0xfff3f7fd, white), lerpColor(0xff5f8478, 0xffc5d2e0, white), Shader.TileMode.CLAMP)); c.drawPath(q, p); p.setShader(null);
        p.setColor(0xffd8c6aa); c.drawRect(x - d * .13f, y - d * 1.55f, x + d * .13f, y - d * 1.27f, p); p.setColor(0xff6d8f82); c.drawCircle(x, y - d * 1.56f, d * .13f, p); c.drawRect(x - d * .015f, y - d * 1.95f, x + d * .015f, y - d * 1.6f, p);
        x = lw * .52f; float bt = .535f * h, tw = U * .034f; // campanile
        p.setColor(0xffc98f6c); c.drawRect(x - tw, bt, x + tw, base, p); p.setColor(0xffa87354); c.drawRect(x + tw * .35f, bt, x + tw, base, p); p.setColor(0xff5b4a44); c.drawRect(x - tw * .5f, bt + tw * .7f, x + tw * .5f, bt + tw * 2.2f, p);
        lights.add(new float[]{x - tw * .5f, bt + tw * .7f, x + tw * .5f, bt + tw * 2.2f, 1, U * .15f, 0}); // la cella campanaria si illumina di notte
        q = new Path(); q.moveTo(x - tw * 1.2f, bt); q.lineTo(x, bt - tw * 2.6f); q.lineTo(x + tw * 1.2f, bt); q.close(); p.setColor(lerpColor(0xffa9553d, 0xfff3f7fd, white)); c.drawPath(q, p);
    }
    private void palazzi() {
        Canvas c = begin(2, .62f, .90f); Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); Random r = new Random(3); float base = .875f * h, white = snow > 0 ? .5f + .5f * snow : 0;
        int[] wall = {0xffe6b980, 0xffd98f6b, 0xffecd9b2, 0xffd7a59a, 0xffc7c9ae, 0xffe9c79a}; int prev = -1;
        for (float x = -U * .02f; x < lw; ) {
            int nw = 3 + r.nextInt(2), fl = 4 + r.nextInt(2); float cw = U * .052f, bw = nw * cw + U * .02f, fh = U * .072f, bh = fl * fh + U * .13f, y0 = base - bh; int ci = r.nextInt(wall.length); if (ci == prev) ci = (ci + 1) % wall.length; prev = ci; int col = wall[ci];
            p.setShader(new LinearGradient(0, y0, 0, base, mul(col, 1.03f), mul(col, .78f), Shader.TileMode.CLAMP)); c.drawRect(x, y0, x + bw, base, p); p.setShader(null);
            p.setColor(mul(col, .70f)); c.drawRect(x + bw - U * .004f, y0, x + bw, base, p);
            Path t = new Path(); t.moveTo(x - U * .008f, y0); t.lineTo(x + U * .022f, y0 - U * .040f); t.lineTo(x + bw - U * .022f, y0 - U * .040f); t.lineTo(x + bw + U * .008f, y0); t.close(); p.setColor(lerpColor(0xffad5a40, 0xfff3f7fd, white)); c.drawPath(t, p);
            float cx = x + bw * (.2f + .5f * r.nextFloat()); p.setColor(0xff9a6a55); c.drawRect(cx, y0 - U * .062f, cx + U * .017f, y0 - U * .022f, p); if (smoke == null && x > lw * .18f) smoke = new float[]{cx + U * .008f, y0 - U * .062f, U * .07f};
            int sh = r.nextBoolean() ? 0xff4f7061 : 0xff6e5140;
            for (int f = 0; f < fl; f++) for (int k = 0; k < nw; k++) { float wx = x + U * .010f + (k + .5f) * cw, wy = y0 + U * .020f + f * fh, ww = U * .009f, wh = U * .036f;
                p.setColor(mul(col, 1.13f)); c.drawRect(wx - ww * 1.3f, wy - U * .003f, wx + ww * 1.3f, wy + wh + U * .003f, p); p.setColor(sh); c.drawRect(wx - ww * 2.1f, wy, wx - ww, wy + wh, p); c.drawRect(wx + ww, wy, wx + ww * 2.1f, wy + wh, p);
                window(c, p, wx - ww, wy, wx + ww, wy + wh, 2, 0, r.nextFloat() * 1.7f); }
            x += bw;
        }
        for (float x = U * .05f; x < lw; x += U * (.13f + .05f * r.nextFloat())) broadleaf(c, p, r, x, .862f * h, U * (.13f + .03f * r.nextFloat())); // viale alberato
    }
    private void cityPark(Canvas c, Paint p) {
        for (float fx : new float[]{.20f, .46f, .93f}) { // lampioni
            float x = fx * lw, y = ridge(3, fx) * h + U * .035f, s = U * .26f; p.setColor(0xff2f3a40); c.drawRect(x - s * .012f, y - s, x + s * .012f, y, p); c.drawRect(x - s * .035f, y - s * .06f, x + s * .035f, y, p); c.drawRect(x - s * .07f, y - s * 1.145f, x + s * .07f, y - s * 1.12f, p); c.drawRect(x - s * .05f, y - s * 1.0f, x + s * .05f, y - s * .985f, p);
            window(c, p, x - s * .045f, y - s * 1.12f, x + s * .045f, y - s, 3, U * .20f, 0);
        }
        float x = lw * .34f, y = ridge(3, .34f) * h + U * .075f, s = U * .15f; // panchina
        p.setColor(0xff30383c); c.drawRect(x - s * .8f, y - s * .3f, x - s * .75f, y, p); c.drawRect(x + s * .75f, y - s * .3f, x + s * .8f, y, p);
        p.setColor(lerpColor(0xff8a5a3a, 0xfff3f7fd, snow > 0 ? .5f + snow * .4f : 0)); c.drawRect(x - s * .9f, y - s * .34f, x + s * .9f, y - s * .27f, p); p.setColor(0xff7d5033); c.drawRect(x - s * .9f, y - s * .68f, x + s * .9f, y - s * .60f, p); c.drawRect(x - s * .9f, y - s * .54f, x + s * .9f, y - s * .46f, p);
    }
    private void beach(Canvas c, Paint p) {
        float sum = smooth(150, 165, day) * (1 - smooth(245, 262, day)); if (sum < .5f || snow > 0) return; // ombrellone solo d'estate
        float x = lw * .36f, y = ridge(3, .36f) * h + U * .10f, s = U * .25f; p.setColor(0x38402c10); c.drawOval(x - s * .1f, y - s * .06f, x + s * .85f, y + s * .10f, p);
        p.setColor(0xfff4efe4); c.save(); c.rotate(-8, x, y); c.drawRect(x - s * .015f, y - s, x + s * .015f, y, p);
        for (int k = 0; k < 6; k++) { Path t = new Path(); float a = -1 + k / 3f, b = -1 + (k + 1) / 3f; t.moveTo(x, y - s * 1.12f); t.quadTo(x + a * s * .42f, y - s * 1.06f, x + a * s * .56f, y - s * .74f); t.quadTo(x + (a + b) / 2 * s * .56f, y - s * .80f, x + b * s * .56f, y - s * .74f); t.quadTo(x + b * s * .42f, y - s * 1.06f, x, y - s * 1.12f); p.setColor(k % 2 == 0 ? 0xffe8604c : 0xfffaf3e6); c.drawPath(t, p); }
        c.restore(); p.setColor(0xff3f8fb5); Path t = new Path(); t.moveTo(x + s * .25f, y + s * .06f); t.lineTo(x + s * .95f, y + s * .02f); t.lineTo(x + s * 1.02f, y + s * .12f); t.lineTo(x + s * .30f, y + s * .17f); t.close(); c.drawPath(t, p);
    }
    private void pier(Canvas c, Paint p) { // pontile di legno sul lago
        float x = lw * .60f, y = ridge(3, .60f) * h + U * .05f, x2 = lw * .52f, y2 = .775f * h; int wood = lerpColor(0xff8b6a4d, 0xffeef3fa, snow * .85f);
        for (int k = 0; k < 6; k++) { float f = k / 5f, wd = U * (.075f - .042f * f), cx = x + (x2 - x) * f, cy = y + (y2 - y) * f; p.setColor(0xff4d3a2c); c.drawRect(cx - wd, cy - U * .004f, cx - wd + U * .010f, cy + U * (.045f - .02f * f), p); c.drawRect(cx + wd - U * .010f, cy - U * .004f, cx + wd, cy + U * (.045f - .02f * f), p); }
        int n = 26; for (int k = n - 1; k >= 0; k--) { float f = k / (float) n, f2 = (k + .86f) / n, a = U * (.075f - .042f * f), b = U * (.075f - .042f * f2), ax = x + (x2 - x) * f, ay = y + (y2 - y) * f, bx = x + (x2 - x) * f2, by = y + (y2 - y) * f2;
            Path t = new Path(); t.moveTo(ax - a, ay); t.lineTo(ax + a, ay); t.lineTo(bx + b, by); t.lineTo(bx - b, by); t.close(); p.setColor(mul(wood, k % 3 == 0 ? .90f : k % 3 == 1 ? 1.05f : 1)); c.drawPath(t, p); }
    }

    private void meadow() {
        Canvas c = begin(3, kind == CITTA ? .66f : kind == COLLINE ? .50f : .755f, 1f); Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); Random r = new Random(11);
        boolean sand = kind == MARE; int ground = sand ? 0xffe6d2a4 : grass, g = lerpColor(ground, 0xffeef3fa, Math.min(1, snow * 1.5f));
        if (kind == LAGO) pier(c, p);
        p.setShader(new LinearGradient(0, .77f * h, 0, h, mul(g, 1.05f), mul(g, snow > .2f ? .86f : sand ? .80f : .50f), Shader.TileMode.CLAMP));
        c.drawPath(hill(3, h + 2), p); p.setShader(null);
        float[] tx = {.74f, .80f, .74f, .20f, .5f, .21f, .87f, .77f, .185f, .895f, .93f}, ts = {.82f, .60f, .66f, .74f, .7f, .60f, .66f, .72f, .74f, .62f, .47f};
        treeX = lw * tx[kind]; treeY = ridge(3, tx[kind]) * h + h * .022f; treeS = Math.min(U * ts[kind], h * .40f);
        if (kind == CITTA) cityPark(c, p); else if (sand) beach(c, p); else if (kind == COLLINE) Places.bigCypresses(this, c, p); else if (kind == GIAPPONE) Places.lantern(this, c, p); else if (kind == VILLAGGIO) Places.fence(this, c, p); else if (kind == DESERTO) Desert.ground(this, c, p);
        // ombra morbida sotto l'albero
        p.setShader(new RadialGradient(0, 0, 1, 0x50101c18, 0, Shader.TileMode.CLAMP));
        c.save(); c.translate(treeX + treeS * .05f, treeY); c.scale(treeS * (.22f + .22f * leafDensity), treeS * .055f); c.drawCircle(0, 0, 1, p); c.restore(); p.setShader(null);
        p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND);
        int blades = (int) ((kind == DESERTO ? 0 : 5200) * (1 - .96f * (float) Math.sqrt(snow)));
        for (int k = 0; k < blades; k++) { // dal fondo verso chi guarda
            float d = k / (float) blades, x = r.nextFloat() * lw, y0 = ridge(3, x / lw) * h, y = y0 + (h - y0) * d + h * .003f;
            if (sand && x < lw * .5f || sand && noise(x / U * 4.5f, y / U * 7) + .55f * smooth(.45f, .9f, x / lw) < .78f) continue; // ciuffi sulla duna
            float len = U * (.010f + .040f * d) * (.6f + r.nextFloat() * .8f), lean = (r.nextFloat() - .4f) * len * .7f;
            int gc = lerpColor(grass, r.nextFloat() < .5f ? 0xffc9c26a : 0xff3f7a3c, r.nextFloat() * .35f);
            if (snow > .1f) { gc = lerpColor(gc, 0xffd6d2c0, .55f); len *= .6f; }
            p.setColor(mul(gc, (1.12f - .55f * d) * (.8f + r.nextFloat() * .35f))); p.setStrokeWidth(U * (.0016f + .0034f * d));
            Path q = new Path(); q.moveTo(x, y); q.quadTo(x + lean * .2f, y - len * .6f, x + lean, y - len); c.drawPath(q, p);
        }
        p.setStyle(Paint.Style.FILL);
        int[] fc = {0xfff6f2ea, 0xfff2c33c, 0xffe25a55, 0xffa582d8, 0xfff3a6c0};
        int nf = (int) ((kind == DESERTO ? 0 : 330) * flowers * (1 - Math.min(1, snow * 2)));
        for (int k = 0; k < nf; k++) {
            float d = k / (float) nf, x = r.nextFloat() * lw, y0 = ridge(3, x / lw) * h, y = y0 + (h - y0) * d;
            float s = U * (.0028f + .0062f * d); if (sand && (k % 4 != 0 || x < lw * .5f)) continue; int col = fc[(int) (noise(x / U * 5, y / U * 5) * 4.99f)];
            p.setColor(mul(col, 1.02f - .25f * d));
            for (int a = 0; a < 5; a++) c.drawCircle(x + (float) Math.cos(a * 1.257f) * s, y - s * 3 + (float) Math.sin(a * 1.257f) * s * .8f, s * .72f, p);
            p.setColor(0xffe8b030); c.drawCircle(x, y - s * 3, s * .5f, p);
        }
        if (kind == CASCATA) Falls.shore(this, c, p); else if (kind == DRAGHI) Dragons.ground(this, c, p);
        // foglie cadute in autunno
        float fall = kind == DESERTO ? 0 : smooth(280, 318, day) * (1 - smooth(345, 366, day)) * (1 - Math.min(1, snow * 1.5f));
        for (int k = 0; k < 520 * fall; k++) {
            float spread = (float) r.nextGaussian(), x = treeX + spread * U * .30f, y0 = ridge(3, x / lw) * h, d = (float) Math.pow(r.nextFloat(), 1.4), y = y0 + h * .012f + (h - y0) * d * .75f;
            p.setColor(mul(lerpColor(0xffd9862c, 0xffb4432a, r.nextFloat()), 1.05f - .35f * d));
            c.save(); c.translate(x, y); c.rotate(r.nextInt(360)); float s = U * (.005f + .007f * d); c.drawOval(-s, -s * .45f, s, s * .45f, p); c.restore();
        }
    }

    // --- albero in primo piano
    private final java.util.ArrayList<float[]> tips = new java.util.ArrayList<>();
    static final float TW = 1.5f, TH = 1.2f; // riquadro dell'albero in unità treeS, base al centro in basso

    private void tree() {
        int bw = (int) (treeS * TW), bh = (int) (treeS * TH);
        trunk = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(trunk); c.translate(bw / 2f, bh - treeS * .04f);
        Random r = new Random(new int[]{23, 52, 88, 41, 1, 52, 41, 6, 6, 52, 23}[kind]);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setStrokeCap(Paint.Cap.ROUND);
        float s = treeS;
        if (kind == DESERTO) { leavesFront = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888); Canvas cl = new Canvas(leavesFront); cl.translate(bw / 2f, bh - treeS * .04f); Desert.palm(this, c, cl, p, r, 0, 0, s, true); return; }
        if (kind == VILLAGGIO) xmas = Places.fir(this, c, p, r); else {
        // radici
        p.setColor(0xff4c392d);
        Path root = new Path(); root.moveTo(-s * .085f, s * .015f); root.quadTo(-s * .035f, -s * .01f, -s * .030f, -s * .12f); root.lineTo(s * .030f, -s * .12f); root.quadTo(s * .04f, -s * .01f, s * .095f, s * .018f); root.close(); c.drawPath(root, p);
        branch(c, p, r, 0, -s * .06f, -1.60f, s * .235f, s * .034f, 0); }
        p.setStyle(Paint.Style.FILL); p.setStrokeCap(Paint.Cap.ROUND); s = treeS;
        for (int k = 0; k < 90; k++) { // erba (o neve) davanti alla base, così il tronco è piantato nel prato
            float q = r.nextFloat() * 2 - 1, bx = q * s * .13f, by = s * (.022f + r.nextFloat() * .012f), len = s * (.022f + .03f * r.nextFloat());
            p.setColor(snow > .1f && r.nextFloat() < .3f + snow ? 0xffe6edf6 : mul(kind == MARE && k % 3 > 0 ? 0xffe6d2a4 : grass, .72f + .3f * r.nextFloat())); p.setStrokeWidth(s * .0045f);
            c.drawLine(bx, by, bx + (r.nextFloat() - .4f) * len * .6f, by - len, p);
        }
        if (leafDensity <= .01f) return;
        leavesBack = leaves(bw, bh, new Random(31), .78f, .5f); leavesFront = leaves(bw, bh, new Random(77), 1f, .5f);
    }

    private void branch(Canvas c, Paint p, Random r, float x, float y, float a, float len, float th, int lv) {
        int seg = 6; float[][] pt = new float[seg + 1][]; pt[0] = new float[]{x, y, th};
        for (int i = 1; i <= seg; i++) {
            x += (float) Math.cos(a) * len / seg; y += (float) Math.sin(a) * len / seg; a += (r.nextFloat() - .5f) * .22f;
            pt[i] = new float[]{x, y, th * (1 - .30f * i / seg)};
        }
        for (int pass = 0; pass < 4; pass++) for (int i = 0; i < seg; i++) {
            float t = pt[i][2], x1 = pt[i][0], y1 = pt[i][1], x2 = pt[i + 1][0], y2 = pt[i + 1][1];
            if (pass == 0) { p.setColor(0xff4c392d); p.setStrokeWidth(t * 2); c.drawLine(x1, y1, x2, y2, p); }
            else if (pass == 1) { p.setColor(0xff66503f); p.setStrokeWidth(t * .9f); c.drawLine(x1 - t * .42f, y1, x2 - t * .42f, y2, p); }
            else if (pass == 2) { p.setColor(0xff7f6651); p.setStrokeWidth(t * .35f); c.drawLine(x1 - t * .6f, y1, x2 - t * .6f, y2, p); }
            else if (snow > 0 && Math.abs(Math.cos(a)) > .25) { p.setColor(0xfff2f6fc); p.setStrokeWidth(t * (.5f + snow * .6f)); c.drawLine(x1, y1 - t * .8f, x2, y2 - t * .8f, p); }
        }
        if (lv >= 3) tips.add(new float[]{x, y});
        if (lv >= 7 || len < treeS * .02f) return;
        int n = lv == 0 ? 4 : r.nextFloat() < .35f ? 3 : 2;
        for (int k = 0; k < n; k++) {
            float sp = lv == 0 ? (k - 1.5f) * .52f : (k - (n - 1) / 2f) * (.75f + r.nextFloat() * .25f);
            float na = a + sp + (r.nextFloat() - .5f) * .2f; na += (-1.57f - na) * .13f;
            branch(c, p, r, x, y, na, len * (.70f + r.nextFloat() * .12f), th * (n > 2 ? .56f : .64f), lv + 1);
        }
    }

    private Bitmap leaves(int bw, int bh, Random r, float shade, float keep) {
        Bitmap b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b); c.translate(bw / 2f, bh - treeS * .04f);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        int n = (int) (13000 * leafDensity * keep); float s = treeS;
        boolean blossom = day > 60 && day < 124;
        for (int k = 0; k < n; k++) {
            float[] t = tips.get(r.nextInt(tips.size())); float spread = s * .036f;
            float x = t[0] + (float) r.nextGaussian() * spread, y = t[1] + (float) r.nextGaussian() * spread * .85f;
            // luce: chiaro in alto a sinistra di ogni ciuffo e della chioma intera
            float local = -((x - t[0]) + 1.4f * (y - t[1])) / spread, global = -(x * .5f + (y + s * .62f)) / s;
            float lit = shade * (.80f + .13f * local * (k / (float) n + .3f) + .42f * global + r.nextFloat() * .16f);
            int col = lerpColor(leafColor, blossom ? 0xffffffff : day > 285 && day < 335 && k % 3 == 0 ? 0xffb8402a : 0xffe8c84a, r.nextFloat() * (blossom ? .45f : day > 262 && day < 335 ? .5f : .22f));
            p.setColor(mul(col, Math.max(.42f, Math.min(1.25f, lit))));
            float sz = s * (.0055f + r.nextFloat() * .0065f);
            c.save(); c.translate(x, y); c.rotate(r.nextInt(180)); c.drawOval(-sz, -sz * .58f, sz, sz * .58f, p); c.restore();
            if (snow > 0 && local > .8f && r.nextFloat() < snow * .6f) { p.setColor(0xfff4f8ff); c.drawCircle(x, y - sz * .5f, sz * .8f, p); }
        }
        return b;
    }
}
