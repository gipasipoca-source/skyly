package it.stagioni.wallpaper;

import android.graphics.*;
import java.util.Random;

/** Regno dei draghi: isole sospese, castello dai tetti a cono, portale magico e gemme nel prato. Disegni originali. */
final class Dragons {
    private static final float CX = .555f; // centro del castello
    static float ridge(int i, float x) {
        if (i == 0) { float y = .630f; float[][] m = {{.04f, .13f, .500f}, {.21f, .10f, .545f}, {.37f, .15f, .478f}, {.60f, .11f, .540f}, {.78f, .15f, .490f}, {.97f, .12f, .525f}}; for (float[] q : m) { float d = Math.abs(x - q[0] - .012f * (float) Math.sin(x * 60)) / q[1]; if (d < 1.6f) y = Math.min(y, .630f - (.630f - q[2]) * (float) (Math.exp(-d * d * 2.6) * .72 + Math.max(0, 1 - d * 2.1) * .28)); } return y; } // guglie morbide
        if (i == 1) return .628f - .026f * (float) Math.sin(x * 7.2f + .6f) - .012f * (float) Math.sin(x * 15 + 2);
        if (i == 2) return .700f - .024f * (float) Math.exp(-Math.pow((x - CX) / .17f, 2)) - .008f * (float) Math.sin(x * 8 + 1);
        return .836f - .018f * (float) Math.sin(x * 3.4f + .7f) + .004f * (float) Math.sin(x * 11);
    }
    private static float white(Land l) { return l.snow > 0 ? .5f + .5f * l.snow : 0; }
    private static void quad(Canvas c, Paint p, int col, float... q) { Path t = new Path(); t.moveTo(q[0], q[1]); for (int i = 2; i < q.length; i += 2) t.lineTo(q[i], q[i + 1]); t.close(); p.setColor(col); c.drawPath(t, p); }
    private static int green(Land l, int c) { return Land.lerpColor(Land.lerpColor(l.grass, c, .55f), 0xffe9eff6, l.snow * .92f); }

    static void build(Land l) {
        float U = l.U, h = l.h, w = l.lw; Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); Random r = new Random(31); l.mountains(0, .44f, .72f, 2);
        Canvas c = l.begin(1, .44f, .78f); int g = green(l, 0xff63b84e); p.setShader(new LinearGradient(0, .58f * h, 0, .74f * h, Land.mul(g, 1.08f), Land.mul(g, .76f), Shader.TileMode.CLAMP)); c.drawPath(l.hill(1, .78f * h), p); p.setShader(null); tiles(l, c, p, 1, .78f * h, g);
        for (int k = 0; k < 40; k++) { float fx = r.nextFloat(), y = l.ridge(1, fx) * h + U * (.01f + .06f * r.nextFloat()), s = U * (.05f + .035f * r.nextFloat()); if (k % 4 == 0) l.conifer(c, p, r, fx * w, y, s * 1.3f); else l.broadleaf(c, p, r, fx * w, y, s); }
        for (float fx : new float[]{.13f, .935f}) tower(l, c, p, fx * w, l.ridge(1, fx) * h + U * .01f, U * .032f, U * .15f, 1, 0xff3f8f9a, .4f);

        c = l.begin(2, .36f, .90f); g = green(l, 0xff58b046); p.setShader(new LinearGradient(0, .67f * h, 0, .86f * h, Land.mul(g, 1.08f), Land.mul(g, .72f), Shader.TileMode.CLAMP)); c.drawPath(l.hill(2, .90f * h), p); p.setShader(null); tiles(l, c, p, 2, .90f * h, g);
        float cx = w * CX, cy = l.ridge(2, CX) * h + U * .030f; c.save(); c.clipPath(l.hill(2, .90f * h)); // sentiero di lastre
        for (int k = 0; k < 70; k++) { float f = k / 69f, x = cx - U * (.05f * f + .16f * (float) Math.sin(f * 3.6f)), y = cy + (.855f * h - cy) * f, a = U * (.022f + .050f * f); p.setColor(Land.lerpColor(0xffcbb78e, 0xfff6f9fd, l.snow)); c.drawOval(new RectF(x - a, y - U * .009f, x + a, y + U * .009f), p); if (k % 3 == 0) { p.setColor(Land.lerpColor(0xffa58f68, 0xffdfe7f0, l.snow)); c.drawOval(new RectF(x - a * .55f, y - U * .004f, x + a * .1f, y + U * .004f), p); } } c.restore();
        for (int k = 0; k < 20; k++) { float fx = r.nextFloat(); if (fx > .11f && fx < .36f || fx > .32f && fx < .80f) continue; float y = l.ridge(2, fx) * h + U * (.01f + .04f * r.nextFloat()); if (k % 3 == 0) l.conifer(c, p, r, fx * w, y, U * .15f); else l.broadleaf(c, p, r, fx * w, y, U * (.09f + .04f * r.nextFloat())); }
        castle(l, c, p, cx, cy, U * .56f);
        float gx = w * .215f, gy = .758f * h, s = U * .27f; arch(l, c, p, gx, gy, s); l.portal = new float[]{gx, gy, s};
        l.isles = new Bitmap[3]; for (int k = 0; k < 3; k++) l.isles[k] = isle(l, k);
    }
    /** Chiazze d'erba chiare e scure, come un prato a scacchi tondi. */
    private static void tiles(Land l, Canvas c, Paint p, int i, float bottom, int g) {
        c.save(); c.clipPath(l.hill(i, bottom)); float y0 = l.h * (i == 1 ? .60f : .67f); for (int row = 0; row < 16; row++) { float f = row / 15f, y = y0 + (bottom - y0) * f, rh = l.U * (.010f + .018f * f) * (i == 1 ? .8f : 1), cw = l.U * (.055f + .07f * f); for (int k = 0; k * cw < l.lw + cw; k++) if ((row + k) % 2 == 0) { float x = k * cw + (float) Math.sin(row * 1.3) * cw * .3f, yy = y + l.U * .02f * (float) Math.sin(x / l.lw * 9); p.setColor(Land.mul(g, 1.13f)); p.setAlpha(75); c.drawOval(new RectF(x - cw * .52f, yy - rh, x + cw * .52f, yy + rh), p); } } p.setAlpha(255); c.restore();
    }
    private static void stones(Canvas c, Paint p, float x, float y, float a, float hh, float s, int col, int seed) {
        Random r = new Random(seed); p.setColor(0xff000000); p.setShader(new LinearGradient(x - a, 0, x + a, 0, new int[]{Land.mul(col, .98f), Land.mul(col, 1.10f), Land.mul(col, .66f)}, new float[]{0, .32f, 1}, Shader.TileMode.CLAMP)); c.drawRect(x - a, y - hh, x + a, y, p); p.setShader(null);
        int n = (int) (a * hh / (s * s) * 1.4f); for (int k = 0; k < n; k++) { float bw = s * (.45f + .35f * r.nextFloat()), u = x - a + r.nextFloat() * (2 * a - bw), v = y - hh + r.nextFloat() * (hh - s * .35f); p.setColor(r.nextBoolean() ? 0x24503a20 : 0x30fff4d8); c.drawRoundRect(new RectF(u, v, u + bw, v + s * .34f), s * .1f, s * .1f, p); }
    }
    private static void cone(Land l, Canvas c, Paint p, float x, float y, float a, float hh, int col) {
        for (int side = 0; side < 2; side++) { float k = side == 0 ? -1 : 1; Path t = new Path(); t.moveTo(x, y - hh); t.quadTo(x + k * a * .30f, y - hh * .36f, x + k * a * 1.32f, y); t.quadTo(x + k * a * .6f, y + a * .16f, x, y + a * .18f); t.close(); p.setColor(Land.lerpColor(Land.mul(col, side == 0 ? 1.15f : .76f), side == 0 ? 0xfff3f7fd : 0xffcfdbe9, white(l))); c.drawPath(t, p); }
        p.setColor(0xffe8bf4a); c.drawCircle(x, y - hh, a * .13f, p); c.drawRect(x - a * .03f, y - hh - a * .45f, x + a * .03f, y - hh, p);
    }
    private static void tower(Land l, Canvas c, Paint p, float x, float y, float a, float hh, int plane, int roof, float at) {
        stones(c, p, x, y, a, hh, a * .42f, 0xffd8c49c, (int) (x + hh)); p.setColor(0xffb49d74); c.drawRect(x - a * 1.16f, y - hh - a * .10f, x + a * 1.16f, y - hh + a * .14f, p); arched(l, c, p, x - a * .05f, y - hh * .62f, a * .26f, a * .85f, plane, 0, at); cone(l, c, p, x, y - hh - a * .08f, a, a * 2.9f, roof);
    }
    private static void arched(Land l, Canvas c, Paint p, float x, float y, float a, float hh, int plane, float glow, float at) {
        for (int k = 0; k < 2; k++) { float q = k == 0 ? a * 1.4f : a, d = k == 0 ? a * .4f : 0; Path t = new Path(); t.moveTo(x - q, y + d * .5f); t.lineTo(x - q, y - hh + a); t.quadTo(x - q, y - hh - d, x, y - hh - d); t.quadTo(x + q, y - hh - d, x + q, y - hh + a); t.lineTo(x + q, y + d * .5f); t.close(); p.setColor(k == 0 ? 0xffa58f68 : 0xff4d5a78); c.drawPath(t, p); }
        l.lights.add(new float[]{x - a * .8f, y - hh + a * .5f, x + a * .8f, y - a * .1f, plane, glow, at});
    }
    private static void castle(Land l, Canvas c, Paint p, float x, float y, float s) {
        int st = 0xffdcc8a0, vio = 0xff6a55b8, tea = 0xff3f8f9a; p.setColor(0x30101808); c.drawOval(new RectF(x - s * .50f, y - s * .03f, x + s * .56f, y + s * .045f), p);
        tower(l, c, p, x - s * .17f, y - s * .20f, s * .065f, s * .33f, 2, tea, .5f); tower(l, c, p, x + s * .20f, y - s * .20f, s * .060f, s * .25f, 2, vio, .7f); tower(l, c, p, x + s * .02f, y - s * .24f, s * .095f, s * .42f, 2, vio, .15f);
        stones(c, p, x, y, s * .30f, s * .33f, s * .038f, st, 4); merlons(l, c, p, x, y - s * .33f, s * .30f, s * .030f, st); stones(c, p, x, y, s * .40f, s * .18f, s * .038f, Land.mul(st, .94f), 5); merlons(l, c, p, x, y - s * .18f, s * .40f, s * .026f, Land.mul(st, .94f));
        tower(l, c, p, x - s * .40f, y + s * .010f, s * .080f, s * .30f, 2, vio, .3f); tower(l, c, p, x + s * .40f, y + s * .010f, s * .080f, s * .30f, 2, tea, .0f);
        for (int k = -1; k <= 1; k++) arched(l, c, p, x + k * s * .120f, y - s * .215f, s * .022f, s * .075f, 2, k == 0 ? s * .22f : 0, .1f + .2f * (k + 1));
        // portone e stendardi
        Path t = new Path(); t.moveTo(x - s * .088f, y); t.lineTo(x - s * .088f, y - s * .10f); t.quadTo(x - s * .088f, y - s * .175f, x, y - s * .175f); t.quadTo(x + s * .088f, y - s * .175f, x + s * .088f, y - s * .10f); t.lineTo(x + s * .088f, y); t.close(); p.setColor(0xffa58f68); c.drawPath(t, p); t = new Path(); t.moveTo(x - s * .066f, y); t.lineTo(x - s * .066f, y - s * .095f); t.quadTo(x - s * .066f, y - s * .152f, x, y - s * .152f); t.quadTo(x + s * .066f, y - s * .152f, x + s * .066f, y - s * .095f); t.lineTo(x + s * .066f, y); t.close(); p.setColor(0xff7a4c2c); c.drawPath(t, p); p.setColor(0xff573318); for (int k = -2; k <= 2; k++) c.drawRect(x + k * s * .025f - s * .0015f, y - s * .135f, x + k * s * .025f + s * .0015f, y, p); p.setColor(0xffe0b548); c.drawRect(x - s * .066f, y - s * .055f, x + s * .066f, y - s * .047f, p); c.drawRect(x - s * .066f, y - s * .105f, x + s * .066f, y - s * .097f, p);
        for (int k = -1; k <= 1; k += 2) banner(l, c, p, x + k * s * .232f, y - s * .350f, s * .118f, s * .285f);
        for (int k = -1; k <= 1; k += 2) { float bx = x + k * s * .118f; p.setColor(0xff4a3a2c); c.drawRect(bx - s * .005f, y - s * .115f, bx + s * .005f, y - s * .080f, p); l.window(c, p, bx - s * .010f, y - s * .135f, bx + s * .010f, y - s * .115f, 2, s * .16f, 0); } // torce
    }
    /** Striscione col volto del cattivo di questo mondo, un re folletto rosso inventato: corona di ferro, orecchie a punta e ghigno. */
    private static void banner(Land l, Canvas c, Paint p, float x, float y, float bw, float bh) {
        float a = bw / 2; p.setColor(0xff5a4028); c.drawRect(x - a * 1.25f, y - bw * .05f, x + a * 1.25f, y + bw * .03f, p); p.setColor(0xffe8bf4a); c.drawCircle(x - a * 1.25f, y - bw * .01f, bw * .065f, p); c.drawCircle(x + a * 1.25f, y - bw * .01f, bw * .065f, p);
        for (int k = 0; k < 2; k++) { float m = k * bw * .07f; quad(c, p, k == 0 ? 0xffe8bf4a : 0xff2b2f5c, x - a + m, y, x + a - m, y, x + a - m, y + bh - m * 1.1f, x, y + bh - bw * .30f - m * 1.1f, x - a + m, y + bh - m * 1.1f); } quad(c, p, 0x30200008, x + a * .45f, y, x + a * .86f, y, x + a * .86f, y + bh * .93f, x + a * .45f, y + bh * .82f);
        float f = bw * .40f, fy = y + bh * .46f; int sk = 0xffe2523c, dk = 0xffa8302a, ink = 0xff241a26; quad(c, p, dk, x - f * .70f, fy - f * .25f, x - f * 1.28f, fy - f * .62f, x - f * .62f, fy + f * .28f); quad(c, p, dk, x + f * .70f, fy - f * .25f, x + f * 1.28f, fy - f * .62f, x + f * .62f, fy + f * .28f); // orecchie
        Path t = new Path(); t.moveTo(x - f * .82f, fy - f * .55f); t.lineTo(x + f * .82f, fy - f * .55f); t.quadTo(x + f * .86f, fy + f * .45f, x, fy + f * 1.10f); t.quadTo(x - f * .86f, fy + f * .45f, x - f * .82f, fy - f * .55f); t.close(); p.setColor(sk); c.drawPath(t, p);
        quad(c, p, 0xff8a93a6, x - f * .92f, fy - f * .48f, x - f * 1.0f, fy - f * 1.35f, x - f * .48f, fy - f * .88f, x, fy - f * 1.55f, x + f * .48f, fy - f * .88f, x + f * 1.0f, fy - f * 1.35f, x + f * .92f, fy - f * .48f); p.setColor(0xffe8bf4a); c.drawCircle(x, fy - f * .74f, f * .15f, p); // corona
        for (int k = -1; k <= 1; k += 2) { quad(c, p, 0xfffff0a0, x + k * f * .14f, fy + f * .05f, x + k * f * .66f, fy - f * .20f, x + k * f * .56f, fy + f * .22f); p.setColor(0xff3a1030); c.drawCircle(x + k * f * .40f, fy + f * .05f, f * .105f, p); quad(c, p, ink, x + k * f * .06f, fy + f * .02f, x + k * f * .76f, fy - f * .36f, x + k * f * .74f, fy - f * .16f, x + k * f * .10f, fy + f * .15f); } // occhi e sopracciglia
        quad(c, p, dk, x - f * .13f, fy + f * .36f, x, fy + f * .10f, x + f * .13f, fy + f * .36f); t = new Path(); t.moveTo(x - f * .50f, fy + f * .42f); t.quadTo(x, fy + f * .62f, x + f * .50f, fy + f * .42f); t.quadTo(x, fy + f * .98f, x - f * .50f, fy + f * .42f); t.close(); p.setColor(ink); c.drawPath(t, p); for (int k = -1; k <= 1; k += 2) quad(c, p, 0xfffdf8ea, x + k * f * .34f, fy + f * .49f, x + k * f * .16f, fy + f * .53f, x + k * f * .23f, fy + f * .72f); // ghigno
    }
    private static void merlons(Land l, Canvas c, Paint p, float x, float y, float a, float q, int st) { for (float u = x - a; u < x + a - q * .5f; u += q * 1.75f) { p.setColor(Land.mul(st, u > x + a * .5f ? .80f : 1.02f)); c.drawRect(u, y - q, u + q, y + 1, p); if (l.snow > 0) { p.setColor(0xfff4f8ff); c.drawRect(u, y - q * (1 + .35f * l.snow), u + q, y - q * .9f, p); } } }
    /** Punto del portale: f va dal piede sinistro (0) al destro (1), o è la distanza dal vano, in frazioni di s. */
    static float[] gate(float x, float y, float s, float f, float o) {
        double an = Math.toRadians(145 + 250 * Math.max(0, Math.min(1, (f - .12f) / .76f))); float leg = f < .12f ? f / .12f : f > .88f ? (1 - f) / .12f : 1, ry = .44f + o, top = .53f - ry * (float) Math.sin(an); return new float[]{x + s * (.300f + o) * (float) Math.cos(an) + (f < .5f ? -1 : 1) * s * .016f * (1 - leg), y - s * top * leg};
    }
    static Path opening(float x, float y, float s, float o) { Path q = new Path(); for (int i = 0; i <= 60; i++) { float[] e = gate(x, y, s, i / 60f, o); if (i == 0) q.moveTo(e[0], e[1]); else q.lineTo(e[0], e[1]); } q.close(); return q; }
    private static void slab(Canvas c, Paint p, int col, float x, float y, float s, float f0, float f1, float o0, float o1) {
        Path q = new Path(); for (int i = 0; i <= 8; i++) { float[] e = gate(x, y, s, f0 + (f1 - f0) * i / 8, o1); if (i == 0) q.moveTo(e[0], e[1]); else q.lineTo(e[0], e[1]); } for (int i = 8; i >= 0; i--) { float[] e = gate(x, y, s, f0 + (f1 - f0) * i / 8, o0); q.lineTo(e[0], e[1]); } q.close(); p.setColor(col); c.drawPath(q, p);
    }
    /** Arco di pietra chiara con riquadri blu bordati d'oro. */
    private static void arch(Land l, Canvas c, Paint p, float x, float y, float s) {
        p.setColor(0x38101808); c.drawOval(new RectF(x - s * .56f, y - s * .05f, x + s * .66f, y + s * .08f), p); for (int k = 0; k < 2; k++) { float a = s * (.54f - .07f * k); p.setColor(Land.lerpColor(k == 0 ? 0xff8f97a8 : 0xffc9d0dc, 0xfff3f7fd, l.snow * .8f)); c.drawOval(new RectF(x - a, y - s * (.045f + .045f * k), x + a, y + s * (.060f - .045f * k)), p); }
        for (int k = -1; k <= 1; k += 2) { Path t = new Path(); t.moveTo(x + k * s * .17f, y - s * 1.06f); t.quadTo(x + k * s * .30f, y - s * 1.12f, x + k * s * .36f, y - s * 1.32f); t.quadTo(x + k * s * .42f, y - s * 1.06f, x + k * s * .30f, y - s * .92f); t.close(); p.setColor(k < 0 ? 0xfff0e3c4 : 0xffcdbd98); c.drawPath(t, p); } // corna sull'arco
        p.setColor(0xff4aaee6); c.drawPath(opening(x, y, s, .01f), p); slab(c, p, 0xff7e8aa6, x, y, s, 0, 1, 0, .158f);
        for (int k = 0; k < 2; k++) { float a = k * .5f, b = a + .5f; slab(c, p, k == 0 ? 0xffe3e8f0 : 0xffb9c2d2, x, y, s, a, b, .010f, .150f); slab(c, p, k == 0 ? 0xfff6f9fd : 0xffd3dbe8, x, y, s, a, b, .006f, .030f); } // spigolo interno illuminato
        for (int k = 0; k < 8; k++) { float a = .016f + k * .1235f, b = a + .1045f; boolean d = k > 3; slab(c, p, d ? 0xffb98f35 : 0xffe2bd58, x, y, s, a, b, .038f, .140f); slab(c, p, d ? 0xff2c4a8c : 0xff3f66b4, x, y, s, a + .007f, b - .007f, .050f, .128f); slab(c, p, d ? 0xff3a5ca4 : 0xff5d86d2, x, y, s, a + .007f, b - .007f, .096f, .128f);
            float[] m = gate(x, y, s, (a + b) / 2, .088f); float z = s * .021f; quad(c, p, d ? 0xff86b6e0 : 0xffb4dcf8, m[0], m[1] - z * 1.3f, m[0] + z, m[1], m[0], m[1] + z * 1.3f, m[0] - z, m[1]); } // rombo inciso
        quad(c, p, 0xff2fb5c9, x, y - s * 1.24f, x + s * .070f, y - s * 1.11f, x, y - s * .97f, x - s * .070f, y - s * 1.11f); quad(c, p, 0xff8fe6f0, x, y - s * 1.24f, x, y - s * 1.10f, x - s * .070f, y - s * 1.11f);
        if (l.snow > 0) { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(s * .04f * l.snow); p.setStrokeCap(Paint.Cap.ROUND); p.setColor(0xfff6f9fd); Path q = new Path(); for (int i = 0; i <= 20; i++) { float[] e = gate(x, y, s, .30f + .40f * i / 20, .155f); if (i == 0) q.moveTo(e[0], e[1]); else q.lineTo(e[0], e[1]); } c.drawPath(q, p); p.setStyle(Paint.Style.FILL); }
    }
    /** Isola sospesa su una tela sua, così galleggia: 0 albero, 1 torre, 2 cascatella. */
    private static Bitmap isle(Land l, int k) {
        float s = l.U * new float[]{.34f, .27f, .19f}[k]; int bw = (int) (s * 1.1f), bh = (int) (s * 1.5f); Bitmap b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); Random r = new Random(40 + k); float x = bw / 2f, y = s * .72f, a = s * .48f; int g = green(l, 0xff5fb84a);
        int m = 9; float[] px = new float[m + 1], py = new float[m + 1]; for (int i = 0; i <= m; i++) { float f = i / (float) m * 2 - 1; px[i] = x + f * a * .97f; py[i] = y + s * (.10f + .56f * (float) Math.pow(1 - Math.abs(f), .85) * (.75f + .40f * r.nextFloat())); }
        for (int i = 0; i < m; i++) { float q = .62f + .5f * (1 - i / (float) m) + .14f * r.nextFloat(); quad(c, p, Land.mul(0xff8a7090, q), px[i], y, px[i + 1], y, px[i + 1], py[i + 1], (px[i] + px[i + 1]) / 2, Math.max(py[i], py[i + 1]) + s * .03f, px[i], py[i]); quad(c, p, Land.mul(0xffa58aa4, q), px[i], y, (px[i] + px[i + 1]) / 2, y, (px[i] + px[i + 1]) / 2 - s * .01f, y + (py[i] - y) * .62f, px[i], y + (py[i] - y) * .8f); }
        p.setColor(Land.mul(g, .70f)); c.drawOval(new RectF(x - a, y - s * .085f, x + a, y + s * .125f), p); for (int i = 0; i < 15; i++) { float f = (i + .5f) / 15 * 2 - 1, d = (float) Math.sqrt(1 - f * f); c.drawOval(new RectF(x + f * a - s * .045f, y, x + f * a + s * .045f, y + s * (.06f + .11f * d + .05f * r.nextFloat())), p); } p.setColor(g); c.drawOval(new RectF(x - a, y - s * .10f, x + a, y + s * .095f), p); p.setColor(Land.mul(g, 1.13f)); c.drawOval(new RectF(x - a * .82f, y - s * .085f, x + a * .5f, y + s * .035f), p);
        if (k == 0) { l.conifer(c, p, r, x - s * .27f, y, s * .30f); l.broadleaf(c, p, r, x + s * .06f, y + s * .02f, s * .60f); l.conifer(c, p, r, x + s * .32f, y + s * .02f, s * .24f); }
        else if (k == 1) { java.util.ArrayList<float[]> keep = new java.util.ArrayList<>(l.lights); tower(l, c, p, x + s * .02f, y + s * .02f, s * .105f, s * .30f, 2, 0xffb5503c, 0); l.lights.clear(); l.lights.addAll(keep); l.broadleaf(c, p, r, x - s * .26f, y + s * .03f, s * .26f); l.conifer(c, p, r, x + s * .30f, y + s * .02f, s * .26f); }
        else { l.conifer(c, p, r, x - s * .20f, y, s * .42f); l.conifer(c, p, r, x + s * .02f, y - s * .02f, s * .32f); p.setShader(new LinearGradient(0, y, 0, y + s * .66f, 0xffdff2fb, 0x00dff2fb, Shader.TileMode.CLAMP)); c.drawRect(x + s * .20f, y + s * .01f, x + s * .32f, y + s * .66f, p); p.setShader(null); p.setColor(0xffa9d8ea); c.drawOval(new RectF(x + s * .08f, y - s * .035f, x + s * .33f, y + s * .035f), p); }
        return b;
    }
    /** In primo piano: scrigno, funghi d'autunno e posti delle gemme. */
    static void ground(Land l, Canvas c, Paint p) {
        float U = l.U, h = l.h, w = l.lw, s = U * .17f, x = w * .50f, y = l.ridge(3, .50f) * h + U * .115f; Random r = new Random(15);
        p.setColor(0x48101808); c.drawOval(new RectF(x - s * .58f, y - s * .07f, x + s * .66f, y + s * .10f), p); int wood = 0xff8d5630; p.setColor(0xff000000); p.setShader(new LinearGradient(0, y - s * .42f, 0, y, Land.mul(wood, 1.1f), Land.mul(wood, .72f), Shader.TileMode.CLAMP)); c.drawRect(x - s * .50f, y - s * .42f, x + s * .50f, y, p); p.setShader(null); p.setColor(0xff5f3718); for (int k = 1; k < 4; k++) c.drawRect(x - s * .50f, y - s * .105f * k, x + s * .50f, y - s * .105f * k + s * .012f, p);
        Path t = new Path(); t.moveTo(x - s * .53f, y - s * .41f); t.cubicTo(x - s * .53f, y - s * .82f, x + s * .53f, y - s * .82f, x + s * .53f, y - s * .41f); t.close(); p.setColor(Land.lerpColor(Land.mul(wood, 1.18f), 0xfff4f8ff, l.snow * .9f)); c.drawPath(t, p); p.setColor(0xffe2b443); for (int k = -1; k <= 1; k++) { float bx = x + k * s * .40f; if (k == 0) continue; c.drawRect(bx - s * .045f, y - s * .62f, bx + s * .045f, y, p); } c.drawRect(x - s * .54f, y - s * .455f, x + s * .54f, y - s * .385f, p); p.setColor(0xfff2d372); c.drawRoundRect(new RectF(x - s * .09f, y - s * .50f, x + s * .09f, y - s * .27f), s * .03f, s * .03f, p); p.setColor(0xff5a3a1a); c.drawCircle(x, y - s * .39f, s * .027f, p); c.drawRect(x - s * .010f, y - s * .39f, x + s * .010f, y - s * .31f, p);
        if (l.day > 235 && l.day < 330 && l.snow == 0) for (int k = 0; k < 9; k++) { float mx = w * (.10f + .085f * k) + U * .03f * r.nextFloat(), d = r.nextFloat(), my = l.ridge(3, mx / w) * h + U * (.05f + .22f * d), q = U * (.018f + .020f * d); if (Math.abs(mx - x) < s * .8f) continue; p.setColor(0xfff3e9d6); c.drawRoundRect(new RectF(mx - q * .28f, my - q * 1.1f, mx + q * .28f, my), q * .2f, q * .2f, p); p.setColor(0xffcf3d34); c.drawArc(new RectF(mx - q, my - q * 1.9f, mx + q, my - q * .3f), 180, 180, true, p); p.setColor(0xfff8f2e6); c.drawCircle(mx - q * .4f, my - q * 1.35f, q * .15f, p); c.drawCircle(mx + q * .2f, my - q * 1.6f, q * .17f, p); c.drawCircle(mx + q * .58f, my - q * 1.28f, q * .11f, p); }
        float[][] g = {{.15f, .060f}, {.235f, .175f}, {.33f, .075f}, {.395f, .225f}, {.60f, .060f}, {.665f, .190f}, {.735f, .100f}, {.80f, .255f}, {.14f, .285f}}; l.gems = new float[g.length][]; for (int k = 0; k < g.length; k++) { float gs = U * (.020f + .055f * g[k][1]), gx = g[k][0] * w, gy = l.ridge(3, g[k][0]) * h + g[k][1] * U; l.gems[k] = new float[]{gx, gy, gs}; p.setColor(0x50101808); c.drawOval(new RectF(gx - gs * .8f, gy - gs * .12f, gx + gs * .8f, gy + gs * .22f), p); }
    }
}
