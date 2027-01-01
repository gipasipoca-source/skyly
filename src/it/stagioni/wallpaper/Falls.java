package it.stagioni.wallpaper;

import android.graphics.*;
import java.util.Random;

/** Cascata: tre balzi d'acqua tra pareti di roccia e muschio, un laghetto, il bosco e una baita. */
final class Falls {
    static final float BASE = .7135f, X = .445f, LIP = .487f; // bordo e laghetto
    static float ridge(int i, float x) {
        if (i == 0) { float n = 0, a = .5f, f = 2.6f; for (int k = 0; k < 7; k++) { n += a * (1 - Math.abs(2 * Land.noise(x * f + k * 4.3f + 21.4f, 6.5f) - 1)); a *= .49f; f *= 2.05f; } return .60f - .285f * n * (.66f + .34f * (float) Math.sin(x * 3.1f + .2f)); }
        if (i == 1) return .470f + .020f * (float) Math.cos(x * 6.4f) - .045f * Land.fbm(x * 3.2f + 9, 2.9f, 4) + .025f * Land.smooth(.18f, 0, Math.abs(x - X));
        if (i == 2) { float d = Math.abs(x - X), v = LIP - (x < X ? .050f : .034f) * Land.smooth(.035f, .22f, d) - .016f * (Land.fbm(x * 11 + 2, 7.7f, 4) - .45f) * Land.smooth(.03f, .09f, d); return v + (x > X ? .150f * Land.smooth(.74f, .98f, x) : .050f * Land.smooth(.12f, -.02f, x)); }
        return .872f + .026f * (float) Math.sin(x * 3.1f + 4.4f) + .005f * (float) Math.sin(x * 10);
    }

    /** Forma dell'acqua lungo la discesa (v da 0, il bordo, a 1, il laghetto), in unità U: tre balzi, ognuno più largo e un po' spostato. */
    static final float S1 = .37f, S2 = .69f;
    static float mid(float v) { return .012f * (float) Math.sin(v * 5) + .020f * Land.smooth(S1 - .02f, S1 + .05f, v) - .030f * Land.smooth(S2 - .02f, S2 + .05f, v); }
    static float half(float v) { return .040f + .016f * v + .028f * Land.smooth(S1 - .015f, S1 + .035f, v) + .046f * Land.smooth(S2 - .015f, S2 + .040f, v); }

    private static float rnd(int x, int y, int k) { int n = x * 374761393 + y * 668265263 + k * 974711; n = (n ^ (n >>> 13)) * 1274126177; return ((n ^ (n >>> 16)) & 0xffff) / 65535f; }
    /** Blocchi di roccia: luce della faccia (0..1) e distanza dalla fessura più vicina. */
    private static void block(float x, float y, int k, float[] o) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y); float a = 9, b = 9, sh = 0, sx = 0, sy = 0;
        for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) { float cx = xi + i + .12f + .76f * rnd(xi + i, yi + j, k), cy = yi + j + .12f + .76f * rnd(xi + i, yi + j, k + 1), dx = x - cx, dy = y - cy, d = Math.max(Math.abs(dx), Math.abs(dy)) * .88f + (Math.abs(dx) + Math.abs(dy)) * .12f; if (d < a) { b = a; a = d; sh = rnd(xi + i, yi + j, k + 2); sx = dx; sy = dy; } else if (d < b) b = d; }
        o[0] = sh - sx * .34f - sy * .46f; o[1] = b - a;
    }
    private static void cliff(Land l) { // pareti disegnate punto per punto: blocchi squadrati, fessure, muschio, roccia bagnata e veli d'acqua
        int y0 = (int) (.35f * l.h), bh = (int) Math.ceil(.735f * l.h) - y0, bw = l.lw; int[] px = new int[bw * bh]; float U = l.U, h = l.h, base = BASE * h, lip = LIP * h; int moss = Land.lerpColor(Land.lerpColor(0xff4f7434, l.grass, .45f), 0xffeef3fa, l.snow * .9f); float[] big = new float[2], sml = new float[2];
        for (int x = 0; x < bw; x++) { float fx = x / (float) bw, r = ridge(2, fx) * h, dx = (fx - X) * bw / U, u = x / U, bulge = Land.fbm(u * 3.2f + 3, 1.7f, 2) - Land.fbm(u * 3.2f + 3.25f, 1.7f, 2);
            for (int y = Math.max(0, (int) r - y0 - 1); y < bh; y++) { float yy = y0 + y, v = yy / U, dep = (yy - r) / U; if (yy > base) break;
                float cover = Math.max(0, Math.min(1, yy - r + .5f)), n = Land.fbm(u * 10 + 2, v * 10, 3), g = Land.noise(u * 95, v * 70), wx = u + (n - .45f) * .05f, wy = v + .030f * (float) Math.sin(u * 7) + (n - .45f) * .03f;
                block(wx * 6.5f, wy * 9.5f, 3, big); block(wx * 19 + big[0] * 3, wy * 31, 11, sml); float gap = Land.smooth(.060f, .0f, big[1]), gap2 = Land.smooth(.075f, 0, sml[1]);
                float lit = .60f + (big[0] - .3f) * .34f + (sml[0] - .3f) * .17f + bulge * .9f + (g - .5f) * .06f - .20f * gap - .09f * gap2, w = (yy - lip) / (base - lip), dist = Math.abs(dx - mid(Math.max(0, w))) - half(Math.max(0, w));
                lit -= w > -.02f ? .20f * Land.smooth(.085f, .005f, dist) : 0; lit = Math.max(.24f, Math.min(1.12f, lit)); // bagnata vicino all'acqua
                int c = Land.lerpColor(0xffa39a8e, 0xff8a8a8c, rnd((int) Math.floor(wx * 6.5f), (int) Math.floor(wy * 9.5f), 5)); c = Land.lerpColor(c, 0xff9a7c5c, Land.smooth(.52f, .74f, Land.noise(u * 4.4f, v * 5 + 7)) * .5f);
                float m = Land.smooth(.050f, .012f, dep + (n - .5f) * .10f), top = Land.smooth(.62f, .86f, sml[0]) * Land.smooth(.50f, .62f, Land.noise(u * 6 + 4, v * 7)); m = Math.max(m, top * .9f); // erba sul bordo, muschio sopra i blocchi
                c = Land.lerpColor(c, moss, m * .9f); if (l.snow > 0) c = Land.lerpColor(c, 0xfff2f6fd, Land.smooth(.58f, .84f, sml[0]) * l.snow * .9f * (1 - gap)); c = Land.mul(c, lit * (m > .5f ? 1.22f : 1.08f));
                if (w >= -.004f && dist < .03f) { w = Math.max(0, w); float q = (dx - mid(w)) / half(w), fl = Land.fbm(q * 7 * half(w) / .05f + 30, w * 2.6f, 3), ed = Land.noise(w * 24, q > 0 ? 3 : 9) * .26f + Land.noise(w * 70, q > 0 ? 5 : 1) * .10f, a = Land.smooth(1.06f - ed, .82f - ed, Math.abs(q));
                    for (int k = 0; k < 3; k++) { float gx = k == 0 ? -.42f : k == 1 ? .34f : .05f, g0 = k == 2 ? S1 : S2, t = (w - g0 - .015f) / (k == 2 ? .16f : .24f); if (t > 0 && t < 1) a *= 1 - .92f * Land.smooth(.13f * (1 - t) + .02f, .03f * (1 - t), Math.abs(q - gx - .05f * (float) Math.sin(t * 4))); } // lo scoglio divide l'acqua in rivoli
                    a *= .70f + .30f * Land.smooth(.30f, .46f, fl); float jump = Math.max(Land.smooth(.045f, 0, Math.abs(w - S1 - .012f)), Math.max(Land.smooth(.045f, 0, Math.abs(w - S2 - .012f)), Land.smooth(.90f, 1, w))); a = Math.max(a, a * .3f + .6f * jump * Land.smooth(1.15f, .9f, Math.abs(q)));
                    c = Land.lerpColor(c, Land.lerpColor(Land.lerpColor(0xff8fb0c2, 0xfff6fbfe, Land.smooth(.28f, .60f, fl)), 0xffffffff, jump * .8f), a); }
                px[y * bw + x] = c & 0xffffff | (int) (cover * 255) << 24; } }
        l.layer[2] = Bitmap.createBitmap(px, bw, bh, Bitmap.Config.ARGB_8888).copy(Bitmap.Config.ARGB_8888, true); l.top[2] = y0;
    }
    private static void rock(Land l, Canvas c, Paint p, Random r, float x, float y, float s) {
        int g = Land.lerpColor(0xff77746f, 0xff8f877c, r.nextFloat()); Path t = new Path(); int n = 9; float[] q = new float[n]; for (int k = 0; k < n; k++) q[k] = .82f + .30f * r.nextFloat();
        for (int pass = 0; pass < 3; pass++) { t.reset(); for (int k = 0; k <= n; k++) { float a = (float) Math.PI * (1 + k / (float) n), e = k == n ? q[0] : q[k], f = pass == 0 ? 1 : pass == 1 ? .80f : .62f, px = x + (float) Math.cos(a) * s * e * f - (pass > 0 ? s * .12f : 0), py = y + (float) Math.sin(a) * s * .72f * e * (pass == 2 ? 1 : f) - (pass == 1 ? s * .08f : 0); if (pass == 2) py = Math.min(py, y - s * .44f); if (k == 0) t.moveTo(px, py); else t.lineTo(px, py); } t.close(); p.setColor(pass == 0 ? Land.mul(g, .66f) : pass == 1 ? g : l.snow > 0 ? 0xfff3f7fd : Land.lerpColor(0xff5f8040, l.grass, .4f)); if (pass == 2) p.setAlpha(l.snow > 0 ? (int) (120 + 135 * l.snow) : 190); c.drawPath(t, p); p.setAlpha(255); }
    }
    static void build(Land l) {
        float U = l.U, h = l.h, w = l.lw, base = BASE * h; Random r = new Random(13); Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); l.mountains(0, .30f, .72f, 2); l.mountains(1, .35f, .72f, 1);
        Canvas c = new Canvas(l.layer[1]); c.translate(0, -l.top[1]); for (int k = 0; k < 620; k++) { float d = k / 620f, fx = r.nextFloat(), y = l.ridge(1, fx) * h + U * .014f + d * h * .12f, s = U * (.045f + .040f * d) * (.8f + .4f * r.nextFloat()); if (r.nextFloat() < .32f) l.broadleaf(c, p, r, fx * w, y, s); else l.conifer(c, p, r, fx * w, y, s); }
        cliff(l); c = new Canvas(l.layer[2]); c.translate(0, -l.top[2]); float x = X * w, y0 = LIP * h;
        float hh = base - y0; l.falls = new float[]{x, y0, base, half(1) * U};
        if (l.snow > .3f) for (int k = 0; k < 54; k++) { float v = (k % 3 == 0 ? .03f : k % 3 == 1 ? S1 + .03f : S2 + .03f), sd = r.nextBoolean() ? 1 : -1, u = x + (mid(v) + sd * half(v) * (.95f + .7f * r.nextFloat())) * U, yy = y0 + hh * v + U * .03f * r.nextFloat(), len = U * (.03f + .07f * r.nextFloat()) * l.snow, t = U * .0055f; Path z = new Path(); z.moveTo(u - t, yy); z.lineTo(u + t, yy); z.lineTo(u, yy + len); z.close(); p.setColor(k % 2 == 0 ? 0xffb5d3e6 : 0xffe6f2fa); p.setAlpha(225); c.drawPath(z, p); p.setAlpha(255); } // ghiaccioli
        for (int k = 0; k < 44; k++) { float fx = r.nextFloat(); if (Math.abs(fx - X) < .075f) continue; float y = l.ridge(2, fx) * h + U * .014f, s = U * (.085f + .060f * r.nextFloat()); if (k % 3 == 0) l.broadleaf(c, p, r, fx * w, y, s); else l.conifer(c, p, r, fx * w, y, s * 1.1f); } // bosco sul bordo
        // rive d'erba ai lati, con la baita
        int g = Land.lerpColor(Land.mul(l.grass, .86f), 0xffe9eff6, l.snow * .92f); for (int k = 0; k < 2; k++) { Path t = new Path(); if (k == 0) { t.moveTo(w * .665f, base); t.cubicTo(w * .72f, base - U * .022f, w * .76f, base - U * .062f, w * .86f, base - U * .075f); t.lineTo(w, base - U * .10f); t.lineTo(w, base); } else { t.moveTo(w * .275f, base); t.cubicTo(w * .22f, base - U * .03f, w * .14f, base - U * .035f, 0, base - U * .085f); t.lineTo(0, base); } t.close(); p.setShader(new LinearGradient(0, base - U * .1f, 0, base, Land.mul(g, 1.08f), Land.mul(g, .78f), Shader.TileMode.CLAMP)); c.drawPath(t, p); p.setShader(null); }
        for (float[] q : new float[][]{{.02f, .070f, .18f}, {.065f, .055f, .20f}, {.115f, .040f, .15f}, {.70f, .020f, .17f}, {.78f, .050f, .20f}, {.90f, .080f, .20f}, {.97f, .070f, .18f}}) { if (q[2] == .17f || q[2] == .18f) l.broadleaf(c, p, r, q[0] * w, base - q[1] * U, q[2] * U); else l.conifer(c, p, r, q[0] * w, base - q[1] * U, q[2] * U * 1.1f); }
        cabin(l, c, p, w * .195f, base - U * .022f, U * .165f);
        for (int k = 0; k < 17; k++) { float fx = .20f + .55f * k / 16f + .02f * r.nextFloat(); if (Math.abs(fx - X) * w < half(1) * U * .95f) continue; rock(l, c, p, r, fx * w, base + U * .004f, U * (.014f + .026f * r.nextFloat())); }
    }
    /** Sgabello, secchio e lanterna del pescatore, sulla riva vicina. */
    static final float SEAT = .275f;
    static void shore(Land l, Canvas c, Paint p) {
        float s = l.U * .17f, x = l.lw * SEAT, y = l.ridge(3, SEAT) * l.h + l.U * .040f; p.setColor(0x40101808); c.drawOval(new RectF(x - s * .55f, y - s * .05f, x + s * .50f, y + s * .07f), p); Random r = new Random(3); rock(l, c, p, r, x - s * .05f, y + s * .02f, s * .29f);
        float bx = x - s * .62f; p.setColor(0xff5f7f92); Path t = new Path(); t.moveTo(bx - s * .11f, y - s * .20f); t.lineTo(bx + s * .11f, y - s * .20f); t.lineTo(bx + s * .085f, y + s * .02f); t.lineTo(bx - s * .085f, y + s * .02f); t.close(); c.drawPath(t, p); p.setColor(0xff86a6b8); c.drawOval(new RectF(bx - s * .11f, y - s * .225f, bx + s * .11f, y - s * .175f), p); p.setColor(0xff35505e); c.drawOval(new RectF(bx - s * .09f, y - s * .215f, bx + s * .09f, y - s * .185f), p);
    }
    private static void cabin(Land l, Canvas c, Paint p, float x, float y, float s) {
        float a = s * .46f; l.cover(x - a, y - s * .8f, x + a, y); p.setColor(0xff8b8479); c.drawRect(x - a, y - s * .10f, x + a, y + s * .05f, p); p.setColor(0xff8a5d3c); c.drawRect(x - a, y - s * .44f, x + a, y - s * .10f, p); p.setColor(0xff6e472c); for (int k = 0; k < 6; k++) c.drawRect(x - a, y - s * (.155f + .055f * k), x + a, y - s * (.145f + .055f * k), p); p.setColor(0x34000000); c.drawRect(x + a * .72f, y - s * .44f, x + a, y, p);
        p.setColor(0xff4f3423); c.drawRect(x + a * .18f, y - s * .36f, x + a * .50f, y - s * .06f, p); l.window(c, p, x - a * .74f, y - s * .35f, x - a * .34f, y - s * .18f, 2, s * .75f, 0); p.setColor(0xfff0e6d4); c.drawRect(x - a * .555f, y - s * .35f, x - a * .525f, y - s * .18f, p);
        int roof = Land.lerpColor(0xff6b4b3a, 0xfff3f7fd, l.snow > 0 ? .5f + .5f * l.snow : 0); p.setColor(0xff9a8f84); c.drawRect(x + a * .42f, y - s * .88f, x + a * .66f, y - s * .60f, p); Path t = new Path(); t.moveTo(x - s * .60f, y - s * .40f); t.lineTo(x - s * .38f, y - s * (.74f + .03f * l.snow)); t.lineTo(x + s * .38f, y - s * (.74f + .03f * l.snow)); t.lineTo(x + s * .60f, y - s * .40f); t.close(); p.setColor(roof); c.drawPath(t, p); p.setColor(0xff3f2b20); c.drawRect(x - s * .60f, y - s * .41f, x + s * .60f, y - s * .385f, p); l.smoke = new float[]{x + a * .54f, y - s * .90f, s * .65f};
    }
}
