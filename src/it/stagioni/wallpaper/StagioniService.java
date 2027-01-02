package it.stagioni.wallpaper;

import android.app.WallpaperColors;
import android.graphics.*;
import android.os.*;
import android.service.wallpaper.WallpaperService;
import android.view.Choreographer;
import android.view.Surface;
import android.view.SurfaceHolder;

public class StagioniService extends WallpaperService {
    /** Lo sfondo riparte con il telefono: qui si riprogramma il controllo degli aggiornamenti, che un riavvio cancella. */
    private Aod.Watch watch;
    @Override public void onCreate() { super.onCreate(); UpdateNotifier.sync(this); watch = new Aod.Watch(this); }
    @Override public void onDestroy() { watch.close(); super.onDestroy(); }
    @Override public Engine onCreateEngine() { return new E(); }

    /** Sfondi veri in funzione, anteprime escluse: alcuni telefoni (Xiaomi) non dicono all'app che lo sfondo è il suo. */
    private static int running;
    static synchronized int active() { return running; }
    private static synchronized void count(int d) { running += d; }

    private final class E extends Engine {
        private boolean counted;
        private final Scene scene = new Scene(false); private final World world = new World();
        private HandlerThread thread; private Handler h;
        // usati solo dal thread di disegno
        private boolean visible, surface; private int[] colors; private long last, lastWorld; private int fps = 30, asked; private boolean keep; private long lastLock;
        private final Choreographer.FrameCallback frame = this::frame;

        @Override public void onCreate(SurfaceHolder holder) {
            super.onCreate(holder); if (!isPreview()) { counted = true; count(1); } setOffsetNotificationsEnabled(true);
            thread = new HandlerThread("sfondo", android.os.Process.THREAD_PRIORITY_DISPLAY); thread.start(); h = new Handler(thread.getLooper());
        }
        @Override public void onSurfaceChanged(SurfaceHolder holder, int f, int w, int ht) { h.post(() -> { surface = true; asked = 0; scene.resize(w, ht); kick(); }); }
        @Override public void onSurfaceDestroyed(SurfaceHolder holder) { // si aspetta che il disegno in corso finisca
            ConditionVariable done = new ConditionVariable(); h.post(() -> { surface = false; Choreographer.getInstance().removeFrameCallback(frame); done.open(); }); done.block(1000);
            super.onSurfaceDestroyed(holder);
        }
        @Override public void onVisibilityChanged(boolean v) { h.post(() -> { visible = v; if (v) { scene.wake(); last = 0; lastWorld = 0; lastLock = 0; boolean k = locked(); if (k && Build.VERSION.SDK_INT >= 27) new Handler(Looper.getMainLooper()).post(this::notifyColorsChanged); scene.calmSky(k); kick(); } else Choreographer.getInstance().removeFrameCallback(frame); }); }
        @Override public void onOffsetsChanged(float x, float y, float sx, float sy, int px, int py) { scene.offset = sx > 0 && sx < 1 ? x : .5f; }
        @Override public void onDestroy() { if (counted) { counted = false; count(-1); } h.post(scene::close); thread.quitSafely(); super.onDestroy(); }

        /** Così la tavolozza di Android 12+ (e il tema Dinamico) segue lo sfondo scelto, e l'orologio della schermata di blocco è chiaro. */
        @Override public WallpaperColors onComputeColors() { World w = new World(); Scene s = new Scene(false); w.apply(StagioniService.this, s); WallpaperColors k = World.wallpaperColors(s.kind, s.day); s.close(); return k; }

        private boolean locked() { return !isPreview() && ((android.app.KeyguardManager) getSystemService(KEYGUARD_SERVICE)).isKeyguardLocked(); }
        private void kick() { Choreographer k = Choreographer.getInstance(); k.removeFrameCallback(frame); if (visible && surface) k.postFrameCallback(frame); }
        /** A 120 fotogrammi si chiede allo schermo di andare a 120 Hz; altrimenti decide il telefono. */
        private void hint(int hz) {
            if (hz == asked || Build.VERSION.SDK_INT < 30) return; asked = hz;
            try { getSurfaceHolder().getSurface().setFrameRate(hz, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT); } catch (IllegalStateException | IllegalArgumentException e) { android.util.Log.w("Stagioni", "frequenza non impostata: " + e); }
        }
        /** Un fotogramma, a tempo con lo schermo: così il movimento è regolare. */
        private void frame(long ns) {
            if (!visible || !surface) return;
            long now = SystemClock.uptimeMillis();
            if (lastWorld == 0 || now - lastWorld > 15000) { lastWorld = now; fps = World.fps(StagioniService.this); scene.fast = fps >= 60; keep = World.keepFps(StagioniService.this); world.apply(StagioniService.this, scene); int[] now3 = World.colors(scene.kind, scene.day); if (!java.util.Arrays.equals(now3, colors)) { colors = now3; if (Build.VERSION.SDK_INT >= 27) new Handler(Looper.getMainLooper()).post(this::notifyColorsChanged); } Weather.refreshIfNeeded(StagioniService.this, () -> h.post(() -> lastWorld = 0)); }
            if (now - lastLock > 300) { lastLock = now; boolean k = locked(); if (k && !scene.locked && Build.VERSION.SDK_INT >= 27) new Handler(Looper.getMainLooper()).post(this::notifyColorsChanged); scene.locked = k; }
            Canvas c = null; SurfaceHolder sh = getSurfaceHolder();
            try { c = sh.getSurface().lockHardwareCanvas(); scene.draw(c, last == 0 ? .033f : (ns - last) / 1e9f); }
            catch (IllegalStateException | IllegalArgumentException e) { android.util.Log.w("Stagioni", "fotogramma saltato: " + e); }
            finally { if (c != null) try { sh.getSurface().unlockCanvasAndPost(c); } catch (IllegalStateException | IllegalArgumentException e) { android.util.Log.w("Stagioni", "superficie persa: " + e); } }
            last = ns;
            boolean saver = ((PowerManager) getSystemService(POWER_SERVICE)).isPowerSaveMode();
            int goal = World.target(fps, saver, keep); hint(goal == 120 ? 120 : 0); long wait = 1000 / goal - 4 - (System.nanoTime() - ns) / 1_000_000; // 4 ms di margine per non saltare il battito dello schermo giusto
            Choreographer.getInstance().postFrameCallbackDelayed(frame, Math.max(0, wait));
        }
    }
}
