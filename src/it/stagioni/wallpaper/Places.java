package it.stagioni.wallpaper;

import android.graphics.*;
import java.util.Random;

/** I pezzi dei paesaggi aggiunti dopo: colline, giardino giapponese, villaggio di montagna. */
final class Places {
    private static final int WHITE = 0xfff3f7fd;
    private static float white(Land l) { return l.snow > 0 ? .5f + .5f * l.snow : 0; }
    private static void poly(Canvas c, Paint p, int col, float... q) { Path t = new Path(); t.moveTo(q[0], q[1]); for (int i = 2; i < q.length; i += 2) t.lineTo(q[i], q[i + 1]); t.close(); p.setColor(col); c.drawPath(t, p); }

    // --- colline: casale in cima al viale di cipressi, vigne davanti
    static void cypress(Land l, Canvas c, Paint p, Random r, float x, float y, float s) {
        int g = Land.lerpColor(0xff2c4a34, 0xff3c5a35, r.nextFloat()); p.setColor(0xff4a3b30); c.drawRect(x - s * .012f, y - s * .10f, x + s * .012f, y, p);
        for (int side = 0; side < 2; side++) { float k = side == 0 ? -1 : 1; Path t = new Path(); t.moveTo(x, y - s); t.cubicTo(x + k * s * .055f, y - s * .72f, x + k * s * .13f, y - s * .30f, x + k * s * .055f, y - s * .035f); t.lineTo(x, y - s * .02f); t.close(); p.setColor(Land.mul(g, side == 0 ? 1.15f : .74f)); c.drawPath(t, p); }
        int n = s > l.U * .25f ? 900 : s > l.U * .08f ? 60 : 0; p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeWidth(s * .008f); // ciuffi
        for (int i = 0; i < n; i++) { float f = r.nextFloat(), wd = s * .092f * (float) Math.pow(Math.sin(Math.PI * Math.pow(f, .62)), .8), q = r.nextFloat() * 2 - 1, bx = x + q * wd, by = y - s * (.03f + .94f * (1 - f)); boolean sn = l.snow > 0 && q < .3f && r.nextFloat() < l.snow * .4f; p.setColor(sn ? 0xffeaf0f8 : Land.mul(g, .98f - q * .30f + r.nextFloat() * .22f)); c.drawLine(bx, by, bx + q * s * .010f, by - s * .026f, p); }
        p.setStyle(Paint.Style.FILL);
    }
    static void hills(Land l) {
        float U = l.U, h = l.h, w = l.lw; Canvas c = l.begin(1, .44f, .80f); Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); Random r = new Random(7); int g = Land.lerpColor(Land.lerpColor(l.grass, 0xffc7b560, .22f), 0xffe9eff6, l.snow * .92f);
        p.setShader(new LinearGradient(0, .55f * h, 0, .76f * h, Land.mul(g, 1.08f), Land.mul(g, .72f), Shader.TileMode.CLAMP)); c.drawPath(l.hill(1, .80f * h), p); p.setShader(null);
        c.save(); c.clipPath(l.hill(1, .80f * h));
        for (int k = 0; k < 7; k++) { // campi a colori diversi, separati da siepi
            float a = -.1f + k * .19f; Path t = new Path(); t.moveTo(w * a, h * .80f); t.quadTo(w * (a + .10f), h * .67f, w * (a * .75f + .20f), h * .55f); t.lineTo(w * (a * .75f + .33f), h * .55f); t.quadTo(w * (a + .27f), h * .67f, w * (a + .19f), h * .80f); t.close();
            p.setColor(k % 3 == 0 ? 0xffd9b95c : k % 3 == 1 ? 0xff5f8a3c : 0xffa98352); p.setAlpha((int) ((k % 3 == 2 ? 55 : 80) * (1 - l.snow * .8f))); c.drawPath(t, p);
        }
        // strada bianca che sale al casale
        float hx = w * .64f, hy = l.ridge(1, .64f) * h + U * .008f; for (int k = 0; k < 90; k++) { float f = k / 89f, x = hx + U * (.02f - .10f * f - .20f * (float) Math.sin(f * 5.2f) * f), y = hy + (.715f * h - hy) * f; p.setColor(Land.lerpColor(0xffe9dcc0, 0xffffffff, l.snow)); c.drawOval(new RectF(x - U * (.005f + .022f * f), y - U * .010f, x + U * (.005f + .022f * f), y + U * .010f), p); }
        c.restore();
        for (int k = 0; k < 7; k++) { float f = (k + .3f) / 7, x = hx + U * (.02f - .10f * f - .20f * (float) Math.sin(f * 5.2f) * f) - U * (.022f + .035f * f), y = hy + (.715f * h - hy) * f; if (k > 0) cypress(l, c, p, r, x, y, U * (.085f + .06f * f)); }
        for (int k = 0; k < 11; k++) { float fx = .03f + .036f * k; cypress(l, c, p, r, fx * w, l.ridge(1, fx) * h + U * .008f, U * (.075f + .02f * r.nextFloat())); } // filare sulla cresta
        for (int k = 0; k < 9; k++) { float fx = .80f + .024f * k; l.broadleaf(c, p, r, fx * w, l.ridge(1, fx) * h + U * .012f, U * (.05f + .02f * r.nextFloat())); }
        // casale con torretta
        float s = U * .20f, x = hx, y = hy + U * .006f; int roof = Land.lerpColor(0xffb4603f, WHITE, white(l));
        p.setColor(0xffe2c398); c.drawRect(x - s * .5f, y - s * .30f, x + s * .5f, y, p); p.setColor(0xffc4a076); c.drawRect(x + s * .30f, y - s * .30f, x + s * .5f, y, p); poly(c, p, roof, x - s * .55f, y - s * .29f, x - s * .42f, y - s * .41f, x + s * .42f, y - s * .41f, x + s * .55f, y - s * .29f);
        p.setColor(0xffe9cda4); c.drawRect(x - s * .22f, y - s * .56f, x + s * .06f, y, p); p.setColor(0xffc4a076); c.drawRect(x, y - s * .56f, x + s * .06f, y, p); poly(c, p, Land.mul(roof, 1.04f), x - s * .27f, y - s * .55f, x - s * .08f, y - s * .67f, x + s * .11f, y - s * .55f);
        p.setColor(0xff6b4a36); c.drawRect(x - s * .13f, y - s * .15f, x - s * .04f, y, p); l.window(c, p, x - s * .12f, y - s * .47f, x - s * .05f, y - s * .37f, 1, U * .05f, .3f);
        for (int k = 0; k < 4; k++) { float wx = x + s * (k == 0 ? -.40f : -.30f + k * .19f + .10f); if (k == 1) wx = x + s * .13f; if (k == 2) wx = x + s * .25f; if (k == 3) wx = x + s * .37f; l.window(c, p, wx, y - s * .20f, wx + s * .06f, y - s * .10f, 1, k == 1 ? U * .07f : 0, k * .15f); }
        cypress(l, c, p, r, x + s * .66f, y + U * .004f, U * .12f); cypress(l, c, p, r, x + s * .80f, y + U * .006f, U * .10f);
        vineyard(l);
    }
    private static final int[][] VINE = {{1, 0x7a5a40, 0}, {90, 0x9ccb5a, 0}, {115, 0x9ccb5a, 40}, {150, 0x6ba23f, 95}, {215, 0x4f8a35, 100}, {262, 0x7b9438, 100}, {288, 0xd79a34, 100}, {308, 0xc0502c, 85}, {326, 0x9a4028, 25}, {338, 0x7a5a40, 0}, {366, 0x7a5a40, 0}};
    private static void vineyard(Land l) {
        float U = l.U, h = l.h, w = l.lw; Canvas c = l.begin(2, .62f, .92f); Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); Random r = new Random(19); int col = 0; float den = 0;
        for (int i = 1; i < VINE.length; i++) if (l.day <= VINE[i][0]) { float f = (l.day - VINE[i - 1][0]) / (float) (VINE[i][0] - VINE[i - 1][0]); col = Land.lerpColor(VINE[i - 1][1], VINE[i][1], f); den = (VINE[i - 1][2] * (1 - f) + VINE[i][2] * f) / 100f; break; }
        int soil = Land.lerpColor(Land.lerpColor(0xffa98560, l.grass, .45f), 0xffe9eff6, Math.min(1, l.snow * 1.3f)); p.setShader(new LinearGradient(0, .68f * h, 0, .86f * h, Land.mul(soil, 1.06f), Land.mul(soil, .72f), Shader.TileMode.CLAMP)); c.drawPath(l.hill(2, .92f * h), p); p.setShader(null);
        c.save(); c.clipPath(l.hill(2, .92f * h + U * .1f)); c.restore();
        float vx = w * .56f; int steps = 74; p.setStrokeCap(Paint.Cap.ROUND);
        for (int d = 0; d < steps; d++) { float z = d / (steps - 1f), s = .13f + .87f * z * z; // dal crinale verso chi guarda
            for (int k = -26; k <= 26; k++) { float x = vx + (k + .5f) * U * .165f * s, fx = x / w; if (fx < -.06f || fx > 1.06f) continue; float y = l.ridge(2, fx) * h + (s - .13f) * h * .185f + U * .004f, v = U * .066f * s;
                if (y - v * 2 > .92f * h) continue; if (z > .25f) { p.setColor(0x26101808); c.drawOval(new RectF(x - v * .2f, y - v * .14f, x + v * 1.0f, y + v * .16f), p); }
                if (d % 6 == 0) { p.setColor(Land.lerpColor(0xff6b5038, 0xffffffff, l.snow * .2f)); c.drawRect(x - v * .05f, y - v * 1.25f, x + v * .05f, y, p); }
                p.setColor(0xff5a4332); p.setStrokeWidth(Math.max(1, v * .08f)); c.drawLine(x, y, x + v * .05f, y - v * .55f, p); if (den < .5f) { p.setStrokeWidth(Math.max(.7f, v * .045f)); for (int m = 0; m < 3; m++) c.drawLine(x, y - v * .55f, x + (r.nextFloat() - .5f) * v * .8f, y - v * (.8f + .35f * r.nextFloat()), p); }
                int n = Math.round((z < .3f ? 3 : z < .7f ? 6 : 11) * den + r.nextFloat() * .4f * Math.min(1, den * 9));
                for (int m = 0; m < n; m++) { float ax = (r.nextFloat() - .5f) * .72f, ay = r.nextFloat(), q = v * (.17f + .12f * r.nextFloat()) * (z < .3f ? 1.4f : 1); int cc = Land.lerpColor(col, l.day > 262 ? (r.nextBoolean() ? 0xffe0b23c : 0xffa83a28) : 0xffb5cc62, r.nextFloat() * .38f); p.setColor(Land.mul(cc, .62f + .50f * ay - ax * .42f)); c.drawCircle(x + ax * v, y - v * (.45f + .72f * ay), q, p); }
                if (l.snow > .1f && d % 2 == 0) { p.setColor(0xfff4f8ff); c.drawOval(new RectF(x - v * .20f, y - v * .66f, x + v * .20f, y - v * .54f), p); }
            } }
    }
    static void bigCypresses(Land l, Canvas c, Paint p) { Random r = new Random(4); float s = Math.min(l.U * .58f, l.h * .30f); cypress(l, c, p, r, l.lw * .85f, l.ridge(3, .85f) * l.h + l.h * .012f, s * .78f); cypress(l, c, p, r, l.lw * .775f, l.ridge(3, .775f) * l.h + l.h * .022f, s); }

    // --- giardino giapponese: pagoda e ponte sulla riva
    static void japan(Land l) {
        float U = l.U, h = l.h, w = l.lw, wh = white(l); Canvas c = l.begin(2, .46f, .80f); Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); Random r = new Random(8); int g = Land.lerpColor(Land.mul(l.grass, .84f), 0xffe9eff6, l.snow * .92f);
        p.setShader(new LinearGradient(0, .68f * h, 0, .73f * h, Land.mul(g, 1.06f), Land.mul(g, .74f), Shader.TileMode.CLAMP)); c.drawPath(l.hill(2, .80f * h), p); p.setShader(null);
        for (int k = 0; k < 26; k++) { float fx = r.nextFloat(); if (fx > .13f && fx < .31f || fx > .36f && fx < .69f) continue; float x = fx * w, y = l.ridge(2, fx) * h + U * .012f, s = U * (.09f + .05f * r.nextFloat()); if (k % 3 == 0) l.broadleaf(c, p, r, x, y, s); else pine(l, c, p, r, x, y, s * 1.15f); }
        pagoda(l, c, p, w * .225f, l.ridge(2, .225f) * h + U * .014f, U * .46f, wh);
        for (int k = 0; k < 10; k++) { float fx = .08f + .034f * k; if (k > 6) fx = .69f + .05f * (k - 7); float y = l.ridge(2, fx) * h + U * .020f, q = U * (.022f + .012f * r.nextFloat()); p.setColor(Land.lerpColor(Land.lerpColor(0xff4f7a3e, l.leafColor, l.day > 262 && k % 3 == 0 ? .6f : .05f), WHITE, wh * .8f)); c.drawOval(new RectF(x(fx, w) - q * 1.5f, y - q, x(fx, w) + q * 1.5f, y + q * .7f), p); } // siepi tonde
        // ponte rosso ad arco
        float x0 = w * .395f, x1 = w * .655f, yb = .7135f * h, arch = U * .105f, th = U * .017f; int red = 0xffc8402f; p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.BUTT);
        for (int k = 1; k < 6; k++) { float f = k / 6f, x = x0 + (x1 - x0) * f, y = yb - arch * 4 * f * (1 - f); p.setColor(0xff8f2c22); p.setStrokeWidth(U * .009f); c.drawLine(x, y, x, yb + U * .01f, p); }
        for (int pass = 0; pass < 3; pass++) { Path t = new Path(); for (int k = 0; k <= 40; k++) { float f = k / 40f, x = x0 + (x1 - x0) * f, y = yb - arch * 4 * f * (1 - f) - (pass == 2 ? U * .050f : pass == 1 ? th * .62f : 0); if (k == 0) t.moveTo(x, y); else t.lineTo(x, y); } p.setColor(pass == 0 ? 0xff9e3226 : pass == 1 ? Land.lerpColor(0xffe0694f, WHITE, wh) : Land.lerpColor(red, WHITE, wh * .6f)); p.setStrokeWidth(pass == 0 ? th : pass == 1 ? th * .45f : U * .008f); c.drawPath(t, p); }
        for (int k = 0; k <= 10; k++) { float f = k / 10f, x = x0 + (x1 - x0) * f, y = yb - arch * 4 * f * (1 - f); p.setColor(red); p.setStrokeWidth(U * .009f); c.drawLine(x, y, x, y - U * .060f, p); if (k % 5 == 0) { p.setColor(0xffd9b04a); p.setStrokeWidth(U * .012f); c.drawLine(x, y - U * .060f, x, y - U * .072f, p); } }
        p.setStyle(Paint.Style.FILL);
    }
    private static float x(float f, float w) { return f * w; }
    private static void pine(Land l, Canvas c, Paint p, Random r, float x, float y, float s) { // pino a nuvole
        p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setColor(0xff57412f); p.setStrokeWidth(s * .055f); float k = r.nextBoolean() ? 1 : -1; Path t = new Path(); t.moveTo(x, y); t.cubicTo(x + k * s * .10f, y - s * .3f, x - k * s * .12f, y - s * .5f, x + k * s * .04f, y - s * .86f); c.drawPath(t, p); p.setStyle(Paint.Style.FILL);
        float[][] b = {{-.24f, .42f, .22f}, {.22f, .54f, .21f}, {-.14f, .70f, .19f}, {.06f, .88f, .17f}}; for (float[] q : b) for (int pass = 0; pass < 3; pass++) { if (pass == 2 && l.snow <= 0) continue; float cx = x + k * q[0] * s, cy = y - q[1] * s, a = q[2] * s; p.setColor(pass == 0 ? 0xff27482f : pass == 1 ? 0xff3f6b3f : Land.lerpColor(0xff3f6b3f, 0xfff2f7fd, l.snow)); c.drawOval(new RectF(cx - a, cy - a * (pass == 0 ? .34f : .42f), cx + a * (pass == 0 ? 1 : .8f), cy + a * (pass == 0 ? .34f : pass == 1 ? .10f : -.10f)), p); }
    }
    private static void pagoda(Land l, Canvas c, Paint p, float x, float y, float s, float wh) {
        p.setColor(0xff8d877c); c.drawRect(x - s * .235f, y - s * .035f, x + s * .235f, y + s * .02f, p); float by = y - s * .03f; int roof = Land.lerpColor(0xff4a5660, WHITE, wh);
        for (int k = 0; k < 5; k++) { float bw = s * (.145f - .015f * k), bh = s * .092f, rw = s * (.25f - .024f * k), ty = by - bh;
            p.setColor(0xfff0e4d0); c.drawRect(x - bw, ty, x + bw, by, p); p.setColor(0xffcfbfa8); c.drawRect(x + bw * .45f, ty, x + bw, by, p); p.setColor(0xffb93c2c); for (int m = -2; m <= 2; m++) c.drawRect(x + m * bw * .48f - bw * .045f, ty, x + m * bw * .48f + bw * .045f, by, p); c.drawRect(x - bw * 1.12f, by - s * .020f, x + bw * 1.12f, by - s * .008f, p); c.drawRect(x - bw * 1.05f, ty, x + bw * 1.05f, ty + s * .012f, p);
            l.window(c, p, x - bw * .40f, ty + bh * .30f, x - bw * .06f, by - s * .022f, 2, k == 0 ? s * .20f : k == 2 ? s * .15f : 0, k * .16f); l.window(c, p, x + bw * .06f, ty + bh * .30f, x + bw * .40f, by - s * .022f, 2, 0, k * .16f);
            for (int pass = 0; pass < 2; pass++) { float d = pass == 0 ? s * .010f : 0; Path t = new Path(); t.moveTo(x - rw * 1.04f, ty - s * .012f + d); t.quadTo(x - rw * .62f, ty + s * .006f + d, x, ty + s * .006f + d); t.quadTo(x + rw * .62f, ty + s * .006f + d, x + rw * 1.04f, ty - s * .012f + d); t.quadTo(x + rw * .62f, ty - s * .022f + d, x + bw * .80f, ty - s * .064f + d); t.lineTo(x - bw * .80f, ty - s * .064f + d); t.quadTo(x - rw * .62f, ty - s * .022f + d, x - rw * 1.04f, ty - s * .012f + d); t.close(); p.setColor(pass == 0 ? 0xff7c2d22 : roof); c.drawPath(t, p); }
            by = ty - s * .055f; }
        p.setColor(0xffc9a04a); c.drawRect(x - s * .006f, by - s * .20f, x + s * .006f, by, p); for (int k = 0; k < 6; k++) { float q = s * (.022f - .0022f * k); c.drawRect(x - q, by - s * (.05f + .021f * k), x + q, by - s * (.041f + .021f * k), p); } c.drawCircle(x, by - s * .20f, s * .012f, p);
    }
    static void lantern(Land l, Canvas c, Paint p) { // lanterna di pietra in primo piano
        float x = l.lw * .33f, y = l.ridge(3, .33f) * l.h + l.U * .055f, s = l.U * .25f, wh = white(l); int a = 0xffa29c90, b = 0xff7d776c;
        p.setColor(0x38101808); c.drawOval(new RectF(x - s * .25f, y - s * .05f, x + s * .42f, y + s * .06f), p); poly(c, p, b, x - s * .20f, y, x - s * .15f, y - s * .10f, x + s * .15f, y - s * .10f, x + s * .20f, y); p.setColor(a); c.drawRect(x - s * .065f, y - s * .52f, x + s * .065f, y - s * .10f, p); p.setColor(b); c.drawRect(x + s * .015f, y - s * .52f, x + s * .065f, y - s * .10f, p);
        poly(c, p, a, x - s * .10f, y - s * .50f, x - s * .19f, y - s * .60f, x + s * .19f, y - s * .60f, x + s * .10f, y - s * .50f); p.setColor(b); c.drawRect(x - s * .13f, y - s * .80f, x + s * .13f, y - s * .60f, p); p.setColor(a); c.drawRect(x - s * .13f, y - s * .80f, x - s * .085f, y - s * .60f, p); l.window(c, p, x - s * .075f, y - s * .775f, x + s * .075f, y - s * .625f, 3, l.U * .15f, 0);
        Path t = new Path(); t.moveTo(x - s * .29f, y - s * .815f); t.quadTo(x - s * .13f, y - s * .85f, x - s * .05f, y - s * .97f); t.lineTo(x + s * .05f, y - s * .97f); t.quadTo(x + s * .13f, y - s * .85f, x + s * .29f, y - s * .815f); t.lineTo(x + s * .24f, y - s * .775f); t.lineTo(x - s * .24f, y - s * .775f); t.close(); p.setColor(Land.lerpColor(0xff938d81, WHITE, wh)); c.drawPath(t, p); p.setColor(Land.lerpColor(a, WHITE, wh)); c.drawOval(new RectF(x - s * .05f, y - s * 1.06f, x + s * .05f, y - s * .955f), p);
    }

    // --- villaggio di montagna
    static void alps(Land l) {
        float U = l.U, h = l.h, w = l.lw, wh = white(l); l.mountains(1, .50f, .78f, 1); Canvas c = new Canvas(l.layer[1]); c.translate(0, -l.top[1]); Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); Random r = new Random(12);
        for (int k = 0; k < 420; k++) { float d = k / 420f, fx = r.nextFloat(), y0 = l.ridge(1, fx) * h, y = y0 + U * .01f + d * h * .13f; if (Land.noise(fx * 9, d * 5 + 3) < .42f) continue; l.conifer(c, p, r, fx * w, y, U * (.035f + .045f * d) * (.8f + .4f * r.nextFloat())); }
        c = l.begin(2, .50f, .90f); int g = Land.lerpColor(Land.mul(l.grass, .92f), 0xffe9eff6, l.snow * .92f); p.setShader(new LinearGradient(0, .69f * h, 0, .86f * h, Land.mul(g, 1.08f), Land.mul(g, .74f), Shader.TileMode.CLAMP)); c.drawPath(l.hill(2, .90f * h), p); p.setShader(null);
        for (int k = 0; k < 16; k++) { float fx = r.nextFloat(); l.conifer(c, p, r, fx * w, l.ridge(2, fx) * h + U * .01f, U * (.08f + .04f * r.nextFloat())); }
        church(l, c, p, w * .43f, l.ridge(2, .43f) * h + U * .028f, U * .42f, wh);
        float[][] q = {{.13f, .012f, .17f}, {.30f, .020f, .15f}, {.60f, .018f, .155f}, {.76f, .010f, .16f}, {.92f, .022f, .17f}, {.21f, .046f, .20f}, {.50f, .058f, .20f}, {.69f, .050f, .19f}, {.06f, .062f, .20f}};
        for (int i = 0; i < q.length; i++) chalet(l, c, p, r, q[i][0] * w, (l.ridge(2, q[i][0]) + q[i][1]) * h, U * q[i][2], i, wh);
        for (int k = 0; k < 9; k++) { float fx = r.nextFloat(), o = .035f + .04f * r.nextFloat(); boolean ok = true; for (float[] a : q) if (Math.abs(a[0] - fx) * w < U * .12f) ok = false; if (ok) l.conifer(c, p, r, fx * w, (l.ridge(2, fx) + o) * h, U * (.10f + .04f * r.nextFloat())); }
    }
    private static void chalet(Land l, Canvas c, Paint p, Random r, float x, float y, float s, int i, float wh) {
        int wood = new int[]{0xff8a5a38, 0xff7a4d30, 0xff9a6a44}[i % 3]; float a = s * .42f; l.cover(x - a, y - s * .46f, x + a, y); l.cover(x - s * .24f, y - s * .68f, x + s * .24f, y);
        p.setColor(0xffeae0d0); c.drawRect(x - a, y - s * .26f, x + a, y, p); p.setColor(0xffc9bca8); c.drawRect(x + a * .72f, y - s * .26f, x + a, y, p); poly(c, p, wood, x - a, y - s * .26f, x - a, y - s * .46f, x, y - s * .74f, x + a, y - s * .46f, x + a, y - s * .26f);
        p.setColor(Land.mul(wood, .82f)); for (int k = 0; k < 4; k++) c.drawRect(x - a, y - s * (.30f + .05f * k), x + a, y - s * (.292f + .05f * k), p);
        p.setColor(0xff5a3a24); c.drawRect(x - a * 1.08f, y - s * .285f, x + a * 1.08f, y - s * .25f, p); // balcone, fiorito d'estate
        if (l.day > 140 && l.day < 275 && l.snow == 0) for (int k = 0; k < 14; k++) { p.setColor(k % 3 == 0 ? 0xfff08aa0 : 0xffd8383a); c.drawCircle(x - a + 2 * a * k / 13f, y - s * .295f, s * .016f, p); }
        for (int k = 0; k < 3; k++) { float wx = x - a * .78f + k * a * .60f; l.window(c, p, wx, y - s * .19f, wx + s * .11f, y - s * .07f, 2, k == 1 ? s * .55f : 0, r.nextFloat() * .8f); } for (int k = 0; k < 2; k++) { float wx = x - s * .16f + k * s * .21f; l.window(c, p, wx, y - s * .47f, wx + s * .10f, y - s * .36f, 2, 0, r.nextFloat() * 1.2f); }
        p.setColor(0xff8c7a6c); c.drawRect(x + s * .20f, y - s * .84f, x + s * .28f, y - s * .58f, p); int roof = Land.lerpColor(0xff6a4634, WHITE, wh); float e = s * (.045f + .03f * l.snow);
        poly(c, p, 0xff4a3022, x - s * .58f, y - s * .40f, x, y - s * .80f, x + s * .58f, y - s * .40f, x + s * .53f, y - s * .375f, x, y - s * .735f, x - s * .53f, y - s * .375f); poly(c, p, roof, x - s * .59f, y - s * .405f, x - s * .57f, y - s * .405f - e, x, y - s * .81f - e, x + s * .57f, y - s * .405f - e, x + s * .59f, y - s * .405f, x, y - s * .81f);
        if (i == 6) l.smoke = new float[]{x + s * .24f, y - s * .86f, s * .55f};
    }
    private static void church(Land l, Canvas c, Paint p, float x, float y, float s, float wh) {
        int roof = Land.lerpColor(0xff7a5140, WHITE, wh); p.setColor(0xfff1ebdf); c.drawRect(x, y - s * .26f, x + s * .46f, y, p); poly(c, p, roof, x - s * .02f, y - s * .25f, x + s * .05f, y - s * .42f, x + s * .42f, y - s * .42f, x + s * .50f, y - s * .25f); for (int k = 0; k < 3; k++) l.window(c, p, x + s * (.13f + .11f * k), y - s * .19f, x + s * (.17f + .11f * k), y - s * .07f, 2, k == 1 ? s * .16f : 0, .1f);
        p.setColor(0xfff6f1e6); c.drawRect(x - s * .10f, y - s * .62f, x + s * .10f, y, p); p.setColor(0xffcfc6b6); c.drawRect(x + s * .04f, y - s * .62f, x + s * .10f, y, p); p.setColor(0xff6f8a99); c.drawCircle(x - s * .02f, y - s * .40f, s * .035f, p); l.window(c, p, x - s * .045f, y - s * .58f, x + s * .03f, y - s * .47f, 2, s * .30f, 0);
        poly(c, p, roof, x - s * .125f, y - s * .61f, x, y - s * 1.12f, x + s * .125f, y - s * .61f); poly(c, p, Land.mul(roof, .78f), x + s * .03f, y - s * .61f, x, y - s * 1.12f, x + s * .125f, y - s * .61f); p.setColor(0xffc9a04a); c.drawRect(x - s * .005f, y - s * 1.19f, x + s * .005f, y - s * 1.10f, p); c.drawRect(x - s * .020f, y - s * 1.165f, x + s * .020f, y - s * 1.155f, p);
    }
    static void fence(Land l, Canvas c, Paint p) {
        float U = l.U, h = l.h, w = l.lw; int wood = 0xff7d5f45; float px = 0, py = 0; Random r = new Random(2);
        for (int k = 0; k < 11; k++) { float fx = -.02f + k * .058f, x = fx * w, y = l.ridge(3, fx) * h + U * (.045f - .002f * k), s = U * (.105f - .004f * k); if (k > 0) for (int m = 0; m < 2; m++) { float o = s * (.42f + .36f * m), t = U * .012f; poly(c, p, Land.mul(wood, 1.05f - .15f * m), px, py - o - t / 2, x, y - o - t / 2, x, y - o + t / 2, px, py - o + t / 2); if (l.snow > 0) poly(c, p, 0xfff2f6fc, px, py - o - t * (.5f + .7f * l.snow), x, y - o - t * (.5f + .7f * l.snow), x, y - o - t / 2, px, py - o - t / 2); } px = x; py = y; }
        for (int k = 0; k < 11; k++) { float fx = -.02f + k * .058f, x = fx * w, y = l.ridge(3, fx) * h + U * (.045f - .002f * k), s = U * (.105f - .004f * k); p.setColor(Land.mul(wood, .85f)); c.drawRect(x - U * .009f, y - s, x + U * .009f, y + U * .006f, p); p.setColor(Land.mul(wood, 1.12f)); c.drawRect(x - U * .009f, y - s, x - U * .003f, y + U * .006f, p); if (l.snow > 0) { p.setColor(0xfff4f8ff); c.drawOval(new RectF(x - U * .013f, y - s - U * .012f * l.snow, x + U * .013f, y - s + U * .006f), p); } }
    }
    /** Il grande abete; restituisce i punti dove, sotto Natale, si accendono le lucine. */
    static float[][] fir(Land l, Canvas c, Paint p, Random r) {
        float s = l.treeS; p.setColor(0xff4a382b); c.drawRect(-s * .030f, -s * .16f, s * .030f, s * .015f, p); p.setStrokeCap(Paint.Cap.ROUND); p.setStyle(Paint.Style.STROKE); int tiers = 17; java.util.ArrayList<float[]> pts = new java.util.ArrayList<>();
        for (int k = 0; k < tiers; k++) { float f = k / (tiers - 1f), y = -s * (.10f + .93f * (float) Math.pow(f, .92)), wd = s * (.36f * (float) Math.pow(1 - f, .88) + .018f); int n = 26 - (int) (f * 14); // rami dal basso verso la cima
            for (int j = 0; j < n; j++) { float a = (j + r.nextFloat()) / n * 2 - 1, len = wd * Math.abs(a) * (.88f + .24f * r.nextFloat()), dir = a < 0 ? -1 : 1, front = 1 - Math.abs(a), ex = dir * len, ey = y + s * (.055f * Math.abs(a) + .060f * front) * (1 - f * .6f), sy = y - s * .035f;
                int col = Land.mul(Land.lerpColor(0xff28503a, 0xff3d6b41, r.nextFloat()), .84f - a * .22f + .10f * f); Path q = new Path(); float mx = ex * .5f, my = sy + (ey - sy) * .35f; int ne = 9;
                for (int m = 0; m <= ne; m++) { float t = m / (float) ne, bx = 2 * t * (1 - t) * mx + t * t * ex, by = (1 - t) * (1 - t) * sy + 2 * t * (1 - t) * my + t * t * ey, nl = s * (.030f - .014f * t) * (1 - .45f * f); for (int side = -1; side <= 1; side += 2) { q.moveTo(bx, by); q.lineTo(bx + dir * nl * .55f + side * nl * .25f, by + nl * (.75f + .15f * side)); } }
                p.setColor(Land.mul(col, .72f)); p.setStrokeWidth(s * .0085f); c.drawPath(q, p); c.save(); c.translate(-s * .003f, -s * .006f); p.setColor(col); p.setStrokeWidth(s * .0055f); c.drawPath(q, p); c.restore();
                if (l.snow > 0 && r.nextFloat() < .35f + .6f * l.snow) { Path z = new Path(); z.moveTo(ex * .25f, sy + (ey - sy) * .16f); z.quadTo(ex * .65f, my, ex, ey - s * .004f); p.setColor(a > .3f ? 0xffd6e0ee : 0xfff4f8ff); p.setStrokeWidth(s * (.007f + .013f * l.snow) * (1 - .4f * f)); c.drawPath(z, p); }
            }
            if (k < tiers - 1) for (int j = 0; j < 5 - (int) (f * 3.5f); j++) { int m = 5 - (int) (f * 3.5f); float a = ((j + .5f) / m * 2 - 1) * .88f + (k % 2 - .5f) * .12f; pts.add(new float[]{a * wd / s, (y + s * .045f * (1 - f * .6f)) / s, r.nextFloat()}); }
        }
        p.setStyle(Paint.Style.FILL); return pts.toArray(new float[0][]);
    }
}
