package it.stagioni.wallpaper;

import android.graphics.*;
import java.util.Random;

/** Cascata: due salti d'acqua tra pareti di roccia e muschio, un laghetto, il bosco e una baita. */
final class Falls {
    static final float BASE = .7135f, X = .445f, LIP = .487f, LEDGE = .604f; // salto alto, terrazza, laghetto
    static float ridge(int i, float x) {
        if (i == 0) { float n = 0, a = .5f, f = 2.6f; for (int k = 0; k < 7; k++) { n += a * (1 - Math.abs(2 * Land.noise(x * f + k * 4.3f + 21.4f, 6.5f) - 1)); a *= .49f; f *= 2.05f; } return .60f - .285f * n * (.66f + .34f * (float) Math.sin(x * 3.1f + .2f)); }
        if (i == 1) return .470f + .020f * (float) Math.cos(x * 6.4f) - .045f * Land.fbm(x * 3.2f + 9, 2.9f, 4) + .025f * Land.smooth(.18f, 0, Math.abs(x - X));
        if (i == 2) { float d = Math.abs(x - X), v = LIP - (x < X ? .050f : .034f) * Land.smooth(.035f, .22f, d) - .016f * (Land.fbm(x * 11 + 2, 7.7f, 4) - .45f) * Land.smooth(.03f, .09f, d); return v + (x > X ? .150f * Land.smooth(.74f, .98f, x) : .050f * Land.smooth(.12f, -.02f, x)); }
        return .872f + .026f * (float) Math.sin(x * 3.1f + 4.4f) + .005f * (float) Math.sin(x * 10);
    }

    private static void cliff(Land l) { // pareti disegnate punto per punto: strati, fessure, muschio, roccia bagnata vicino all'acqua
        int y0 = (int) (.35f * l.h), bh = (int) Math.ceil(.735f * l.h) - y0, bw = l.lw; int[] px = new int[bw * bh]; float U = l.U, h = l.h, base = BASE * h; int moss = Land.lerpColor(Land.lerpColor(0xff4f7434, l.grass, .45f), 0xffeef3fa, l.snow * .9f);
        for (int x = 0; x < bw; x++) { float fx = x / (float) bw, r = ridge(2, fx) * h, dx = Math.abs(fx - X) * bw / U, sl = (ridge(2, fx + .012f) - ridge(2, fx - .012f)) * h / (U * .03f); // pieghe verticali della parete
            float fold = Land.fbm(x / U * 7f + 3, 1.7f, 3), fold2 = Land.fbm(x / U * 7f + 3.22f, 1.7f, 3);
            for (int y = Math.max(0, (int) r - y0 - 1); y < bh; y++) { float yy = y0 + y, u = x / U, v = yy / U, dep = (yy - r) / U; if (yy > base) break;
                float cover = Math.max(0, Math.min(1, yy - r + .5f)), n = Land.fbm(u * 9 + 2, v * 7, 5), n1 = Land.fbm(u * 9 + 2.25f, v * 7 + .25f, 5), st = Land.fbm(u * 2.2f + .6f * n, v * 26, 3), cr = Math.abs(Land.noise(u * 24 + n * 3, v * 7) - .5f);
                float lit = .74f + (fold - fold2) * 2.3f + (n - n1) * 1.9f + (st - .45f) * .42f - .22f * Land.smooth(.05f, 0, cr) + (fx < X ? -.05f : .07f); lit -= .16f * Land.smooth(.14f, .05f, dx); lit = Math.max(.34f, Math.min(1.12f, lit));
                int c = Land.lerpColor(0xff8f8a84, 0xff6e6a63, Land.smooth(.35f, .65f, st)); c = Land.lerpColor(c, 0xff8d7a62, Land.smooth(.50f, .70f, Land.noise(u * 5, v * 4 + 7)) * .5f);
                float m = Land.smooth(.055f, .008f, dep + (n - .5f) * .09f), led = Land.smooth(.54f, .64f, st + (n - .5f) * .3f) * Land.smooth(.46f, .60f, Land.noise(u * 7 + 4, v * 5)); m = Math.max(m, led * .85f); // erba sul bordo e muschio sulle cenge
                c = Land.lerpColor(c, moss, m * .9f); if (l.snow > 0) c = Land.lerpColor(c, 0xfff2f6fd, led * l.snow * .9f);
                px[y * bw + x] = Land.mul(c, lit * (m > .5f ? 1.10f : 1)) & 0xffffff | (int) (cover * 255) << 24; } }
        l.layer[2] = Bitmap.createBitmap(px, bw, bh, Bitmap.Config.ARGB_8888).copy(Bitmap.Config.ARGB_8888, true); l.top[2] = y0;
    }
    private static void rock(Land l, Canvas c, Paint p, Random r, float x, float y, float s) {
        int g = Land.lerpColor(0xff77746f, 0xff8f877c, r.nextFloat()); Path t = new Path(); int n = 9; float[] q = new float[n]; for (int k = 0; k < n; k++) q[k] = .82f + .30f * r.nextFloat();
        for (int pass = 0; pass < 3; pass++) { t.reset(); for (int k = 0; k <= n; k++) { float a = (float) Math.PI * (1 + k / (float) n), e = k == n ? q[0] : q[k], f = pass == 0 ? 1 : pass == 1 ? .80f : .62f, px = x + (float) Math.cos(a) * s * e * f - (pass > 0 ? s * .12f : 0), py = y + (float) Math.sin(a) * s * .72f * e * (pass == 2 ? 1 : f) - (pass == 1 ? s * .08f : 0); if (pass == 2) py = Math.min(py, y - s * .44f); if (k == 0) t.moveTo(px, py); else t.lineTo(px, py); } t.close(); p.setColor(pass == 0 ? Land.mul(g, .66f) : pass == 1 ? g : l.snow > 0 ? 0xfff3f7fd : Land.lerpColor(0xff5f8040, l.grass, .4f)); if (pass == 2) p.setAlpha(l.snow > 0 ? (int) (120 + 135 * l.snow) : 190); c.drawPath(t, p); p.setAlpha(255); }
    }
    static void build(Land l) {
        float U = l.U, h = l.h, w = l.lw, base = BASE * h; Random r = new Random(13); Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); l.mountains(0, .30f, .72f, 2); l.mountains(1, .35f, .72f, 1);
        Canvas c = new Canvas(l.layer[1]); c.translate(0, -l.top[1]); for (int k = 0; k < 620; k++) { float d = k / 620f, fx = r.nextFloat(), y = l.ridge(1, fx) * h + U * .014f + d * h * .12f, s = U * (.045f + .040f * d) * (.8f + .4f * r.nextFloat()); if (r.nextFloat() < .32f) l.broadleaf(c, p, r, fx * w, y, s); else l.conifer(c, p, r, fx * w, y, s); }
        cliff(l); c = new Canvas(l.layer[2]); c.translate(0, -l.top[2]); float x = X * w, y0 = LIP * h, y1 = LEDGE * h;
        // l'acqua ferma di base, che si vede anche riflessa; il movimento lo aggiunge Scene
        float a = U * .046f, b = U * .088f; l.falls = new float[]{x, y0 + U * .003f, y1, base, a, b}; int w0 = 0xfff4fafd, w1 = 0xffbfd6e2;
        p.setColor(0x66222a2c); c.drawRect(x - a * 1.35f, y0, x + a * 1.4f, y1, p); c.drawRect(x - b * 1.25f, y1, x + b * 1.28f, base, p);
        for (int k = 0; k < 2; k++) { float top = k == 0 ? y0 : y1 - U * .006f, bot = k == 0 ? y1 : base, t0 = k == 0 ? a * .82f : b * .82f, t1 = k == 0 ? a * 1.15f : b * 1.16f; Path t = new Path(); t.moveTo(x - t0, top); t.quadTo(x, top - U * .004f, x + t0, top); t.cubicTo(x + t0 * 1.05f, top + (bot - top) * .3f, x + t1 * .94f, top + (bot - top) * .6f, x + t1, bot); t.lineTo(x - t1, bot); t.cubicTo(x - t1 * .94f, top + (bot - top) * .6f, x - t0 * 1.05f, top + (bot - top) * .3f, x - t0, top); t.close(); p.setShader(new LinearGradient(0, top, 0, bot, w1, w0, Shader.TileMode.CLAMP)); c.drawPath(t, p); p.setShader(null);
            c.save(); c.clipPath(t); for (int j = 0; j < 70; j++) { float u = x + (r.nextFloat() * 2 - 1) * t1, len = (bot - top) * (.2f + .6f * r.nextFloat()), v = top + (bot - top) * (r.nextFloat() * 1.2f - .2f); p.setColor(j % 2 == 0 ? 0xffffffff : 0xff88a9ba); p.setAlpha(70); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeWidth(U * (.002f + .004f * r.nextFloat())); c.drawLine(u, v, u + (u - x) * .06f, v + len, p); } p.setAlpha(255); c.restore(); }
        for (int k = -1; k <= 1; k += 2) { rock(l, c, p, r, x + k * b * 1.12f, y1 + U * .012f, U * .034f); rock(l, c, p, r, x + k * a * 1.45f, y0 + U * .010f, U * .022f); } rock(l, c, p, r, x + b * .18f, y1 + U * .010f, U * .020f);
        if (l.snow > .3f) for (int k = 0; k < 46; k++) { boolean up = k % 2 == 0; float q = up ? a : b, sd = r.nextBoolean() ? 1 : -1, u = x + sd * q * (1.02f + .75f * r.nextFloat()), v = up ? y0 + U * (.012f + .05f * r.nextFloat()) : y1 + U * (.02f + .03f * r.nextFloat()), len = U * (.03f + .09f * r.nextFloat()) * l.snow, t = U * .0055f; Path z = new Path(); z.moveTo(u - t, v); z.lineTo(u + t, v); z.lineTo(u, v + len); z.close(); p.setColor(k % 3 == 0 ? 0xffb5d3e6 : 0xffe6f2fa); p.setAlpha(225); c.drawPath(z, p); p.setAlpha(255); } // ghiaccioli
        for (int k = 0; k < 44; k++) { float fx = r.nextFloat(); if (Math.abs(fx - X) < .075f) continue; float y = l.ridge(2, fx) * h + U * .014f, s = U * (.085f + .060f * r.nextFloat()); if (k % 3 == 0) l.broadleaf(c, p, r, fx * w, y, s); else l.conifer(c, p, r, fx * w, y, s * 1.1f); } // bosco sul bordo
        // rive d'erba ai lati, con la baita
        int g = Land.lerpColor(Land.mul(l.grass, .86f), 0xffe9eff6, l.snow * .92f); for (int k = 0; k < 2; k++) { Path t = new Path(); if (k == 0) { t.moveTo(w * .665f, base); t.cubicTo(w * .72f, base - U * .022f, w * .76f, base - U * .062f, w * .86f, base - U * .075f); t.lineTo(w, base - U * .10f); t.lineTo(w, base); } else { t.moveTo(w * .275f, base); t.cubicTo(w * .22f, base - U * .03f, w * .14f, base - U * .035f, 0, base - U * .085f); t.lineTo(0, base); } t.close(); p.setShader(new LinearGradient(0, base - U * .1f, 0, base, Land.mul(g, 1.08f), Land.mul(g, .78f), Shader.TileMode.CLAMP)); c.drawPath(t, p); p.setShader(null); }
        for (float[] q : new float[][]{{.02f, .070f, .18f}, {.065f, .055f, .20f}, {.115f, .040f, .15f}, {.70f, .020f, .17f}, {.78f, .050f, .20f}, {.90f, .080f, .20f}, {.97f, .070f, .18f}, {.265f, .008f, .11f}}) { if (q[2] == .17f || q[2] == .18f) l.broadleaf(c, p, r, q[0] * w, base - q[1] * U, q[2] * U); else l.conifer(c, p, r, q[0] * w, base - q[1] * U, q[2] * U * 1.1f); }
        cabin(l, c, p, w * .195f, base - U * .022f, U * .165f);
        for (int k = 0; k < 17; k++) { float fx = .20f + .55f * k / 16f + .02f * r.nextFloat(); if (Math.abs(fx - X) * w < b * .9f) continue; rock(l, c, p, r, fx * w, base + U * .004f, U * (.014f + .026f * r.nextFloat())); }
    }
    private static void cabin(Land l, Canvas c, Paint p, float x, float y, float s) {
        float a = s * .46f; l.cover(x - a, y - s * .8f, x + a, y); p.setColor(0xff8b8479); c.drawRect(x - a, y - s * .10f, x + a, y + s * .05f, p); p.setColor(0xff8a5d3c); c.drawRect(x - a, y - s * .44f, x + a, y - s * .10f, p); p.setColor(0xff6e472c); for (int k = 0; k < 6; k++) c.drawRect(x - a, y - s * (.155f + .055f * k), x + a, y - s * (.145f + .055f * k), p); p.setColor(0x34000000); c.drawRect(x + a * .72f, y - s * .44f, x + a, y, p);
        p.setColor(0xff4f3423); c.drawRect(x + a * .18f, y - s * .36f, x + a * .50f, y - s * .06f, p); l.window(c, p, x - a * .74f, y - s * .35f, x - a * .34f, y - s * .18f, 2, s * .75f, 0); p.setColor(0xfff0e6d4); c.drawRect(x - a * .555f, y - s * .35f, x - a * .525f, y - s * .18f, p);
        int roof = Land.lerpColor(0xff6b4b3a, 0xfff3f7fd, l.snow > 0 ? .5f + .5f * l.snow : 0); p.setColor(0xff9a8f84); c.drawRect(x + a * .42f, y - s * .88f, x + a * .66f, y - s * .60f, p); Path t = new Path(); t.moveTo(x - s * .60f, y - s * .40f); t.lineTo(x - s * .38f, y - s * (.74f + .03f * l.snow)); t.lineTo(x + s * .38f, y - s * (.74f + .03f * l.snow)); t.lineTo(x + s * .60f, y - s * .40f); t.close(); p.setColor(roof); c.drawPath(t, p); p.setColor(0xff3f2b20); c.drawRect(x - s * .60f, y - s * .41f, x + s * .60f, y - s * .385f, p); l.smoke = new float[]{x + a * .54f, y - s * .90f, s * .65f};
    }
}
