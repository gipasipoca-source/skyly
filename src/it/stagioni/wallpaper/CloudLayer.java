package it.stagioni.wallpaper;

import android.graphics.*;

/** Strato delle nuvole a risoluzione ridotta, disegnato dalla scheda grafica (Android 10+). Con il cielo coperto le nuvole si sovrappongono decine di volte: a schermo pieno erano la parte più lenta. */
final class CloudLayer {
    interface Draw { void on(Canvas c); }
    private final RenderNode node = new RenderNode("nuvole");
    CloudLayer() { node.setUseCompositingLayer(true, null); node.setClipToBounds(true); }
    void draw(Canvas c, int w, int h, int q, Draw d) {
        int lw = (w + q - 1) / q, lh = (h + q - 1) / q; node.setPosition(0, 0, lw, lh);
        RecordingCanvas r = node.beginRecording(lw, lh); try { r.scale(1f / q, 1f / q); d.on(r); } finally { node.endRecording(); }
        c.save(); c.scale(q, q); c.drawRenderNode(node); c.restore();
    }
    void close() { node.discardDisplayList(); }
}
