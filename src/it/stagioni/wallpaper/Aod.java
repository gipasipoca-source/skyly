package it.stagioni.wallpaper;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.*;
import android.graphics.*;
import android.hardware.*;
import android.os.*;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.view.*;
import java.util.Date;
import java.util.Locale;

/**
 * L'Always on di Skyly. Android lascia disegnare nell'Always on di sistema solo le app del produttore (permesso AMBIENT_WALLPAPER),
 * quindi quando lo schermo si spegne si apre questa schermata: lo sfondo scelto, scuro e animato, con ora e data. Spenta di base.
 */
public final class Aod extends Activity {
    static final int OFF = 0, CHARGING = 1, ALWAYS = 2, LOW = 15;
    static int mode(Context c) { int m = Weather.prefs(c).getInt("aod", OFF); return m == CHARGING || m == ALWAYS ? m : OFF; }
    static void setMode(Context c, int m) { Weather.prefs(c).edit().putInt("aod", m).apply(); }
    static boolean allowed(Context c) { return Settings.canDrawOverlays(c); }
    /** Se può stare acceso adesso: in carica sempre; a batteria solo se scelto, sopra il 15% e senza risparmio energetico. */
    static boolean may(int mode, boolean plugged, int percent, boolean saver) { return mode != OFF && (plugged || mode == ALWAYS && percent > LOW && !saver); }
    /** Si parte solo a telefono già bloccato: accendere lo schermo prima annullerebbe il blocco automatico. */
    static boolean safe(boolean secure, boolean locked) { return locked || !secure; }
    /** Luminosità della finestra: poca al buio, un po' di più in piena luce. */
    static float glow(float lux) { return (float) Math.max(.015, Math.min(.40, .015 + .07 * Math.log10(1 + Math.max(0, lux)))); }

    private static boolean plugged(Intent b) { return b != null && b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0; }
    private static int percent(Intent b) { return b == null ? 100 : b.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) * 100 / Math.max(1, b.getIntExtra(BatteryManager.EXTRA_SCALE, 100)); }
    private static boolean mayNow(Context c, Intent b) { return may(mode(c), plugged(b), percent(b), ((PowerManager) c.getSystemService(POWER_SERVICE)).isPowerSaveMode()); }
    private static Intent battery(Context c) { return c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)); }

    /** Sta nel servizio dello sfondo, che il sistema tiene vivo: aspetta che lo schermo si spenga. */
    static final class Watch extends BroadcastReceiver {
        private final Context c; private final Handler h = new Handler(Looper.getMainLooper()); private final PowerManager.WakeLock awake; private int tries; private final Runnable step = this::step;
        Watch(Context c) { this.c = c; awake = ((PowerManager) c.getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "skyly:aod"); awake.setReferenceCounted(false); IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF); f.addAction(Intent.ACTION_SCREEN_ON); c.registerReceiver(this, f); }
        void close() { stop(); c.unregisterReceiver(this); }
        private void stop() { h.removeCallbacks(step); if (awake.isHeld()) awake.release(); }
        @Override public void onReceive(Context x, Intent i) {
            stop(); if (!Intent.ACTION_SCREEN_OFF.equals(i.getAction())) return;
            boolean was = left != 0 && SystemClock.uptimeMillis() - left < 5000; left = 0; if (shown != null) { shown.finish(); return; } if (was) return; // spento dal tasto mentre era acceso: resta spento
            if (mode(c) == OFF || StagioniService.active() == 0 || !allowed(c) || !mayNow(c, battery(c))) return; tries = 0; awake.acquire(20000); h.postDelayed(step, 500);
        }
        private void step() {
            KeyguardManager k = (KeyguardManager) c.getSystemService(KEYGUARD_SERVICE);
            if (!safe(k.isDeviceSecure(), k.isKeyguardLocked())) { if (++tries < 30) h.postDelayed(step, 500); else stop(); return; }
            try { c.startActivity(new Intent(c, Aod.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION)); } catch (RuntimeException e) { android.util.Log.w("Stagioni", "Always on non aperto: " + e); }
            h.postDelayed(this::stop, 3000);
        }
    }

    private static Aod shown; private static long left; /* quando il tasto l'ha spento: può arrivare prima dell'avviso di schermo spento */ private boolean trial, plugged; private int percent = 100; private long since; private Board board; private PowerManager.WakeLock pocket;
    private final BroadcastReceiver power = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) { plugged = plugged(i); percent = percent(i); if (!trial && !mayNow(c, i)) finish(); } };
    private final SensorEventListener light = new SensorEventListener() {
        private float now = -1; @Override public void onAccuracyChanged(Sensor s, int a) { }
        @Override public void onSensorChanged(SensorEvent e) { float g = glow(e.values[0]); if (now >= 0 && Math.abs(g - now) < .015f) return; now = g; bright(g); } };
    private void bright(float g) { WindowManager.LayoutParams a = getWindow().getAttributes(); a.screenBrightness = g; getWindow().setAttributes(a); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); trial = getIntent().getBooleanExtra("prova", false); Window w = getWindow(); w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true); } else w.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28) { WindowManager.LayoutParams a = w.getAttributes(); a.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES; w.setAttributes(a); }
        bright(glow(5)); setContentView(board = new Board(this)); board.setContentDescription("Always on di Skyly. Tocca per tornare alla schermata di blocco."); board.setOnClickListener(v -> finish());
        board.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE); if (pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) { pocket = pm.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "skyly:tasca"); pocket.setReferenceCounted(false); } // in tasca o a faccia in giù lo schermo si spegne davvero
    }
    @Override protected void onStart() {
        super.onStart(); shown = this; since = SystemClock.uptimeMillis(); registerReceiver(power, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)); SensorManager s = (SensorManager) getSystemService(SENSOR_SERVICE); Sensor l = s.getDefaultSensor(Sensor.TYPE_LIGHT); if (l != null) s.registerListener(light, l, 1_000_000); if (pocket != null && !trial) pocket.acquire(); board.play(true);
        if (!trial && !pm().isInteractive()) { PowerManager.WakeLock w = pm().newWakeLock(PowerManager.SCREEN_DIM_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP, "skyly:accendi"); w.acquire(3000); } // su alcuni telefoni setTurnScreenOn da solo non basta; poi lo tiene acceso la finestra
    }
    private PowerManager pm() { return (PowerManager) getSystemService(POWER_SERVICE); }
    @Override protected void onStop() {
        super.onStop(); board.play(false); unregisterReceiver(power); ((SensorManager) getSystemService(SENSOR_SERVICE)).unregisterListener(light); if (pocket != null && pocket.isHeld()) pocket.release(); if (shown == this) shown = null;
        if (!isFinishing() && SystemClock.uptimeMillis() - since > 2000) { left = SystemClock.uptimeMillis(); finish(); } // appena aperta, a schermo ancora spento, Android può fermarla e riprenderla
    }
    @Override protected void onDestroy() { board.scene.close(); super.onDestroy(); }
    @Override public void finish() { super.finish(); overridePendingTransition(0, 0); }

    /** Lo sfondo scurito, con l'ora: tutto si sposta di poco ogni minuto, per non segnare gli schermi OLED. */
    final class Board extends View {
        final Scene scene = new Scene(false); private final World world = new World(); private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private long last, lastWorld, first; private boolean on;
        Board(Context c) { super(c); scene.calmSky(true); p.setTextAlign(Paint.Align.CENTER); p.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL)); }
        void play(boolean k) { on = k; last = 0; lastWorld = 0; first = 0; if (k) { scene.wake(); invalidate(); } }
        @Override protected void onSizeChanged(int w, int h, int ow, int oh) { if (w > 0 && h > 0) scene.resize(w, h); }
        @Override protected void onDraw(Canvas c) {
            long n = SystemClock.uptimeMillis(), clock = System.currentTimeMillis(); if (first == 0) first = n;
            if (lastWorld == 0 || n - lastWorld > 15000) { lastWorld = n; world.apply(Aod.this, scene); Weather.refreshIfNeeded(Aod.this, () -> post(() -> lastWorld = 0)); }
            paint(c, last == 0 ? .033f : (n - last) / 1000f, clock, plugged ? percent : -1, Math.min(1, (n - first) / 1200f)); last = n; if (on) postInvalidateDelayed(plugged ? 28 : 62); // 30 fotogrammi in carica, 15 a batteria
        }
        void paint(Canvas c, float dt, long clock, int charge, float fade) {
            int w = getWidth(), h = getHeight(); long m = clock / 60000; float u = Math.min(w, h * .6f), dx = u * .016f * (float) Math.sin(m * 1.7), dy = u * .022f * (float) Math.sin(m * 1.1 + 1);
            c.drawColor(0xff000000); c.save(); c.translate(dx * .6f, dy * .6f); c.scale(1.045f, 1.045f, w / 2f, h / 2f); scene.draw(c, dt); c.restore(); p.setShader(null); p.setStyle(Paint.Style.FILL); p.setColor(0x80000000); c.drawRect(0, 0, w, h, p);
            p.setColor(0xe6ffffff); p.setTextSize(u * .235f); float x = w / 2f + dx, y = h * .215f + dy; Date d = new Date(clock); c.drawText(DateFormat.getTimeFormat(getContext()).format(d).replaceAll("[^0-9:.]", ""), x, y, p);
            p.setColor(0xb8ffffff); p.setTextSize(u * .046f); String day = new java.text.SimpleDateFormat("EEEE d MMMM", Locale.ITALIAN).format(d); c.drawText(day, x, y + u * .085f, p); if (charge >= 0) c.drawText("In carica, " + charge + "%", x, y + u * .150f, p);
            if (fade < 1) { p.setColor(((int) (255 * (1 - fade))) << 24); c.drawRect(0, 0, w, h, p); }
        }
    }
}
