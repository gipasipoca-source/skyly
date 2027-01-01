package it.stagioni.wallpaper;

import android.graphics.*;
import java.util.Random;

/** Deserto: montagne tabulari, grandi dune, un'oasi con le tende e una palma davanti. */
final class Desert {
    static float ridge(int i, float x) {
        if (i == 0) { float y = .606f - .010f * Land.fbm(x * 6, 2, 3); float[][] m = {{.10f, .085f, .548f}, {.235f, .028f, .556f}, {.60f, .060f, .562f}, {.80f, .120f, .538f}, {.965f, .035f, .552f}};
            for (float[] q : m) { float a = Math.abs(x - q[0]) / q[1], top = q[2] + .006f * Land.noise(x * 40, q[0] * 20) + (Land.noise(x * 24, 3) > .6f ? .007f : 0); if (a < 1.5f) y = Math.min(y, top + (.606f - top) * (Land.smooth(.72f, .90f, a) * .55f + Land.smooth(.86f, 1.5f, a) * .45f)); } return y; }
        if (i == 1) return .640f;
        if (i == 2) return .698f - .013f * (float) Math.sin(x * 5.0f + .6f) - .006f * (float) Math.sin(x * 11 + 2);
        return .842f - .022f * (float) Math.sin(x * 3.4f + 2.6f) + .003f * (float) Math.sin(x * 9);
    }
    private static int sand(Land l, int c) { return Land.lerpColor(c, 0xffeef3fa, Math.min(.92f, l.snow * 1.05f)); }

    /** Una duna: versante al sole, cresta a esse e versante in ombra. */
    private static void dune(Land l, Canvas c, Paint p, Random r, float cx, float cy, float left, float right, float base, int lit, int dark, float bend) {
        float hh = base - cy; Path a = new Path(); a.moveTo(cx - left, base); a.cubicTo(cx - left * .55f, base - hh * .10f, cx - left * .28f, cy + hh * .16f, cx, cy); a.cubicTo(cx + right * .22f, cy + hh * .30f, cx + right * .55f, base - hh * .14f, cx + right, base); a.close();
        p.setShader(new LinearGradient(0, cy, 0, base, Land.mul(lit, 1.07f), Land.mul(lit, .90f), Shader.TileMode.CLAMP)); c.drawPath(a, p);
        Path s = new Path(); s.moveTo(cx, cy); s.cubicTo(cx - left * .10f * bend, cy + hh * .26f, cx + right * .26f * bend, cy + hh * .46f, cx - left * .05f, cy + hh * .74f); s.quadTo(cx - left * .18f, cy + hh * .92f, cx - left * .10f, base); s.lineTo(cx + right, base); s.cubicTo(cx + right * .55f, base - hh * .14f, cx + right * .22f, cy + hh * .30f, cx, cy); s.close();
        p.setShader(new LinearGradient(cx, cy, cx + right * .8f, base, dark, Land.lerpColor(dark, lit, .55f), Shader.TileMode.CLAMP)); c.drawPath(s, p); p.setShader(null);
        c.save(); c.clipPath(a); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Math.max(1, l.U * .0016f)); // increspature del vento
        for (int k = 0; k < 26; k++) { float f = (k + r.nextFloat()) / 26, y = cy + hh * (.16f + .84f * f), x0 = cx - left * (.05f + .95f * f) + left * .12f, x1 = cx - left * .16f; p.setColor(Land.mul(lit, .84f)); p.setAlpha(60); Path q = new Path(); q.moveTo(x0, y + hh * .03f); q.quadTo((x0 + x1) / 2, y - hh * .035f, x1, y + hh * .015f); c.drawPath(q, p); }
        p.setStyle(Paint.Style.FILL); p.setAlpha(255); c.restore();
    }

    static void build(Land l) {
        float U = l.U, h = l.h, w = l.lw; Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); Random r = new Random(17); int lit = sand(l, 0xffecb877), dark = Land.lerpColor(0xffb8764c, 0xffb9c8de, Math.min(.9f, l.snow));
        l.mountains(0, .50f, .72f, 2);
        Canvas c = l.begin(1, .50f, .74f); float b = .74f * h; // dune grandi, dalla più lontana
        dune(l, c, p, r, w * .47f, .588f * h, w * .42f, w * .40f, b, Land.mul(lit, .98f), Land.lerpColor(dark, lit, .25f), .8f); dune(l, c, p, r, w * .90f, .566f * h, w * .46f, w * .30f, b, lit, Land.lerpColor(dark, lit, .12f), 1f); dune(l, c, p, r, w * .20f, .552f * h, w * .34f, w * .48f, b, Land.mul(lit, 1.02f), dark, 1f);

        c = l.begin(2, .54f, .90f); int g = Land.mul(lit, .99f); p.setShader(new LinearGradient(0, .68f * h, 0, .86f * h, Land.mul(g, 1.04f), Land.mul(g, .84f), Shader.TileMode.CLAMP)); c.drawPath(l.hill(2, .90f * h), p); p.setShader(null);
        c.save(); c.clipPath(l.hill(2, .90f * h)); dune(l, c, p, r, w * .97f, .712f * h, w * .42f, w * .3f, .90f * h, lit, dark, 1); dune(l, c, p, r, w * .02f, .752f * h, w * .3f, w * .55f, .90f * h, Land.mul(lit, 1.02f), dark, .8f); c.restore();
        // oasi: pozza, erba, palme
        float ox = w * .400f, oy = .7335f * h; int green = Land.lerpColor(Land.lerpColor(0xff7d9a48, 0xffa3a050, Land.smooth(150, 200, l.day) * (1 - Land.smooth(260, 300, l.day))), 0xffeef3fa, l.snow * .8f);
        p.setColor(green); c.drawOval(new RectF(ox - U * .235f, oy - U * .034f, ox + U * .215f, oy + U * .040f), p); p.setColor(Land.mul(green, .80f)); c.drawOval(new RectF(ox - U * .185f, oy - U * .020f, ox + U * .165f, oy + U * .032f), p); p.setShader(new LinearGradient(0, oy - U * .016f, 0, oy + U * .028f, 0xff9fd0dc, 0xff2f7f92, Shader.TileMode.CLAMP)); c.drawOval(new RectF(ox - U * .172f, oy - U * .015f, ox + U * .152f, oy + U * .027f), p); p.setShader(null);
        float[][] t = {{-.20f, -.022f, .25f}, {-.13f, -.030f, .31f}, {-.03f, -.034f, .22f}, {.06f, -.030f, .28f}, {.13f, -.022f, .34f}, {.19f, -.004f, .23f}, {-.235f, .012f, .20f}};
        for (float[] q : t) palm(l, c, c, p, r, ox + q[0] * U, oy + q[1] * U, q[2] * U, false); 
        for (int k = 0; k < 90; k++) { float a = r.nextFloat() * 6.283f, x = ox - U * .01f + (float) Math.cos(a) * U * .195f, y = oy + U * .004f + (float) Math.sin(a) * U * .030f, s = U * (.012f + .018f * r.nextFloat()); p.setColor(Land.mul(green, .65f + .5f * r.nextFloat())); p.setStrokeWidth(U * .0022f); c.drawLine(x, y, x + (r.nextFloat() - .5f) * s * .7f, y - s, p); }
        tent(l, c, p, w * .645f, .7365f * h, U * .25f, 0xff4b3a33, 0xff8a2f2a); tent(l, c, p, w * .795f, .7445f * h, U * .20f, 0xffe5d6b8, 0xffb5562f);
        float fx = w * .565f, fy = .7560f * h; p.setColor(0xff6b5a50); for (int k = 0; k < 8; k++) { double a = k * Math.PI / 4; c.drawCircle(fx + (float) Math.cos(a) * U * .022f, fy + (float) Math.sin(a) * U * .008f, U * .0055f, p); } p.setStrokeWidth(U * .006f); p.setStrokeCap(Paint.Cap.ROUND); p.setColor(0xff4a3324); c.drawLine(fx - U * .014f, fy, fx + U * .013f, fy - U * .009f, p); c.drawLine(fx + U * .014f, fy, fx - U * .012f, fy - U * .010f, p); l.fire = new float[]{fx, fy - U * .005f}; l.smoke = new float[]{fx, fy - U * .03f, U * .06f};
    }
    private static void quad(Canvas c, Paint p, int col, float... q) { Path t = new Path(); t.moveTo(q[0], q[1]); for (int i = 2; i < q.length; i += 2) t.lineTo(q[i], q[i + 1]); t.close(); p.setColor(col); c.drawPath(t, p); }
    private static void tent(Land l, Canvas c, Paint p, float x, float y, float s, int col, int band) {
        p.setColor(0x2c201008); c.drawOval(new RectF(x - s * .60f, y - s * .03f, x + s * .72f, y + s * .06f), p); int sn = Land.lerpColor(col, 0xfff3f7fd, l.snow * .8f);
        p.setColor(0xff2e211b); quad(c, p, 0xff2e211b, x - s * .42f, y, x - s * .30f, y - s * .25f, x + s * .30f, y - s * .25f, x + s * .42f, y); for (int k = -3; k <= 3; k++) { float o = Math.abs(k) / 3f; l.lights.add(new float[]{x + (k - .5f) * s * .072f, y - s * (.215f - .075f * o * o), x + (k + .5f) * s * .072f, y - s * .008f, 2, k == 0 ? s * .75f : 0, .05f}); }
        for (int k = -1; k <= 1; k += 2) { Path q = new Path(); q.moveTo(x + k * s * .17f, y - s * .24f); q.lineTo(x + k * s * .40f, y - s * .24f); q.lineTo(x + k * s * .54f, y); q.lineTo(x + k * s * .25f, y); q.quadTo(x + k * s * .26f, y - s * .14f, x + k * s * .17f, y - s * .24f); q.close(); p.setColor(Land.mul(col, k < 0 ? .95f : .74f)); c.drawPath(q, p); }
        Path q = new Path(); q.moveTo(x - s * .60f, y - s * .19f); q.quadTo(x - s * .38f, y - s * .27f, x - s * .26f, y - s * .42f); q.quadTo(x, y - s * .33f, x + s * .26f, y - s * .42f); q.quadTo(x + s * .38f, y - s * .27f, x + s * .60f, y - s * .19f); q.quadTo(x, y - s * .25f, x - s * .60f, y - s * .19f); q.close(); p.setColor(sn); c.drawPath(q, p);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(s * .022f); p.setColor(band); q = new Path(); q.moveTo(x - s * .57f, y - s * .195f); q.quadTo(x, y - s * .255f, x + s * .57f, y - s * .195f); c.drawPath(q, p); p.setStrokeWidth(Math.max(1, s * .008f)); p.setColor(0xff6a5440); c.drawLine(x - s * .60f, y - s * .19f, x - s * .76f, y + s * .01f, p); c.drawLine(x + s * .60f, y - s * .19f, x + s * .76f, y + s * .01f, p); p.setStyle(Paint.Style.FILL);
        p.setColor(0xff6a5440); for (int k = -1; k <= 1; k += 2) c.drawRect(x + k * s * .26f - s * .008f, y - s * .48f, x + k * s * .26f + s * .008f, y - s * .40f, p);
    }

    /** Palma da datteri: tronco a scaglie su una tela, chioma sull'altra, così il vento muove solo le foglie. */
    static void palm(Land l, Canvas ct, Canvas cl, Paint p, Random r, float x, float y, float s, boolean big) {
        float lean = (r.nextFloat() - .5f) * s * (big ? .10f : .30f), tx = x + lean, ty = y - s * .70f; int n = big ? 46 : 12;
        for (int k = 0; k < n; k++) { float f = k / (float) n, cx = x + lean * f * f, cy = y - s * .70f * f, a = s * (.034f - .012f * f) * (k % 2 == 0 ? 1.12f : .96f) + (f < .06f ? s * .012f : 0), hh = s * .70f / n; int b = Land.lerpColor(0xff8a6646, 0xff73543a, k % 3 / 2f); quad(ct, p, b, cx - a * 1.10f, cy - hh * 1.1f, cx - a * .85f, cy + hh * .3f, cx + a * .85f, cy + hh * .3f, cx + a * 1.10f, cy - hh * 1.1f); quad(ct, p, Land.mul(b, .68f), cx + a * .25f, cy - hh * 1.1f, cx + a * .2f, cy + hh * .3f, cx + a * .85f, cy + hh * .3f, cx + a * 1.10f, cy - hh * 1.1f); }
        int fr = big ? 21 : 13; p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND);
        for (int k = 0; k < fr; k++) { // prima le foglie basse e secche, poi quelle verdi verso l'alto
            float f = k / (fr - 1f), side = k % 2 == 0 ? -1 : 1, th = -.75f + 2.15f * f + (r.nextFloat() - .5f) * .16f, len = s * (.40f + .08f * r.nextFloat()) * (f < .16f ? .72f : 1), dx0 = side * (float) Math.cos(th), dy0 = -(float) Math.sin(th);
            float mx = tx + dx0 * len * .58f, my = ty + dy0 * len * .58f, ex = tx + dx0 * len * .98f + side * len * .06f, ey = ty + dy0 * len * .62f + len * (.16f + .26f * Math.max(0, (float) Math.cos(th)));
            int col = f < .16f ? 0xffa98a52 : Land.lerpColor(0xff4f7a38, 0xff86a64a, r.nextFloat() * .8f); col = Land.mul(col, (side < 0 ? 1.06f : .86f) * (.72f + .34f * f)); int m = big ? 30 : 9;
            p.setColor(Land.mul(col, .82f)); p.setStrokeWidth(Math.max(1, s * .0065f)); Path q = new Path(); q.moveTo(tx, ty); q.quadTo(mx, my, ex, ey); cl.drawPath(q, p); Path z = new Path(), y2 = new Path();
            for (int j = 2; j <= m; j++) { float u = j / (float) m, g = 1 - u, bx = g * g * tx + 2 * g * u * mx + u * u * ex, by = g * g * ty + 2 * g * u * my + u * u * ey, dx = 2 * g * (mx - tx) + 2 * u * (ex - mx), dy = 2 * g * (my - ty) + 2 * u * (ey - my), d = (float) Math.sqrt(dx * dx + dy * dy), nl = s * (big ? .078f : .085f) * (float) Math.pow(Math.sin(Math.PI * Math.min(.97f, .12f + .85f * u)), .7) * (big ? 1 : 1.15f); dx /= d; dy /= d;
                for (int e = -1; e <= 1; e += 2) { z.moveTo(bx, by); z.lineTo(bx + (dx * .80f - dy * e * .50f) * nl, by + (dy * .80f + dx * e * .50f) * nl + nl * .34f); } if (l.snow > 0 && j % 2 == 0) { y2.moveTo(bx, by); y2.lineTo(bx + dx * nl * .3f, by + dy * nl * .3f); } }
            p.setColor(col); p.setStrokeWidth(Math.max(1, s * (big ? .0046f : .012f))); cl.drawPath(z, p); if (l.snow > 0) { p.setColor(0xfff3f7fd); p.setStrokeWidth(s * .014f * l.snow); cl.drawPath(y2, p); }
        }
        p.setStyle(Paint.Style.FILL); float ripe = Land.smooth(170, 225, l.day) * (1 - Land.smooth(318, 335, l.day)); // datteri dall'estate all'autunno
        if (ripe > .05f) { int dc = Land.lerpColor(0xffc9a53a, 0xffa8521f, Land.smooth(225, 290, l.day)); for (int b = 0; b < (big ? 4 : 2); b++) { float bx = tx + (b - (big ? 1.5f : .5f)) * s * .060f; for (int k = 0; k < (big ? 46 : 5); k++) { float f = r.nextFloat(); p.setColor(Land.mul(dc, .75f + .45f * r.nextFloat())); cl.drawCircle(bx + (r.nextFloat() - .5f) * s * .050f * (1.2f - f), ty + s * (.02f + .115f * f), s * (big ? .0085f : .016f), p); } } }
    }

    /** Sabbia in primo piano: cresta, onde del vento, qualche sasso; in primavera fioriture. */
    static void ground(Land l, Canvas c, Paint p) {
        float U = l.U, h = l.h, w = l.lw; Random r = new Random(9); int lit = sand(l, 0xffe9b372); c.save(); c.clipPath(l.hill(3, h + 2)); p.setShader(new LinearGradient(0, .82f * h, 0, h, Land.mul(lit, 1.05f), Land.mul(lit, l.snow > .2f ? .84f : .70f), Shader.TileMode.CLAMP)); c.drawRect(0, .75f * h, w, h, p); p.setShader(null);
        p.setStyle(Paint.Style.STROKE); for (int k = 0; k < 44; k++) { float d = k / 44f, dd = d * (.35f + .65f * d); for (int pass = 0; pass < 2; pass++) { Path q = new Path(); for (float x = -10; x <= w + 12; x += U * .018f) { float y = l.ridge(3, x / w) * h + U * .012f + (h * 1.02f - .84f * h) * dd + U * (.004f + .011f * d) * (float) (Math.sin(x / U * (17 - 7 * d) + k * 1.1 + 2.2 * Land.noise(x / U * 3, k * .35f)) + .6 * Land.noise(x / U * 6, k)) + (pass == 1 ? U * (.0022f + .005f * d) : 0); if (x < 0) q.moveTo(x, y); else q.lineTo(x, y); } p.setColor(pass == 0 ? Land.mul(lit, 1.13f) : Land.mul(lit, .66f)); p.setAlpha(pass == 0 ? 120 : 85); p.setStrokeWidth(U * (.0018f + .0052f * d)); c.drawPath(q, p); } } p.setStyle(Paint.Style.FILL); p.setAlpha(255);
        for (int k = 0; k < 16; k++) { float x = r.nextFloat() * w, d = r.nextFloat(), y = l.ridge(3, x / w) * h + U * .03f + d * h * .12f, s = U * (.006f + .018f * d); p.setColor(0x40301808); c.drawOval(new RectF(x - s, y - s * .2f, x + s * 1.9f, y + s * .45f), p); p.setColor(Land.lerpColor(0xffa0694a, 0xfff2f6fc, l.snow * .7f)); c.drawOval(new RectF(x - s, y - s * .8f, x + s, y + s * .4f), p); p.setColor(Land.lerpColor(0xffc98f66, 0xffffffff, l.snow * .8f)); c.drawOval(new RectF(x - s * .85f, y - s * .78f, x + s * .35f, y), p); }
        float bloom = Land.smooth(50, 85, l.day) * (1 - Land.smooth(125, 150, l.day)) * (1 - Math.min(1, l.snow * 2)); int[] fc = {0xffe65a9a, 0xfff5c63c, 0xfff7efe6, 0xff9a62d0};
        p.setStrokeCap(Paint.Cap.ROUND); for (int k = 0; k < 24; k++) { float x = (.02f + .96f * r.nextFloat()) * w, d = r.nextFloat(), y = l.ridge(3, x / w) * h + U * .03f + d * h * .11f, s = U * (.018f + .030f * d); int gc = bloom > .1f ? 0xff7d9a4a : 0xffa48a50; for (int j = 0; j < 15; j++) { float a = (r.nextFloat() - .5f) * 2.2f, ex = x + (float) Math.sin(a) * s, ey = y - (float) Math.cos(a) * s * (.7f + .5f * r.nextFloat()); p.setColor(Land.mul(gc, .75f + .45f * r.nextFloat())); p.setStrokeWidth(U * (.0016f + .0022f * d)); c.drawLine(x, y, ex, ey, p); if (r.nextFloat() < bloom * .8f) { p.setColor(fc[k % 4]); c.drawCircle(ex, ey, U * (.0035f + .0045f * d), p); } } }
        c.restore();
    }
}
