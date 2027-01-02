package it.stagioni.wallpaper;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.location.*;
import android.os.*;
import android.text.InputType;
import android.text.TextUtils;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.text.DateFormat;
import java.util.*;

/** Interfaccia nello stile di Voltly: titolo che si riduce scorrendo, schede arrotondate, barra flottante in basso. */
public class MainActivity extends Activity {
    private static final String[] TABS = {"Sfondi", "Prova", "Dettagli"}, TITLES = {"Skyly", "Prova", "Dettagli"};
    private static final int[] ICONS = {R.drawable.ic_sfondi, R.drawable.ic_prova, R.drawable.ic_dettagli}, THUMBS = {R.drawable.t0, R.drawable.t1, R.drawable.t2, R.drawable.t3, R.drawable.t4, R.drawable.t5, R.drawable.t6, R.drawable.t7, R.drawable.t8, R.drawable.t9, R.drawable.t10};
    private static final String[] SUB = {"Prati, monti e una casa", "Borgo, faro e spiaggia", "Palazzi, cupola e parco", "Bosco, pontile e riflessi", "La Terra vista dall'orbita", "Vigne, cipressi e casale", "Pagoda, ponte e ciliegio", "Chalet, chiesa e abeti", "Dune, oasi e carovana", "Rocce, laghetto e pescatore", "Isole sospese, castello e gemme"};

    private final World world = new World();
    private Look look; private float dp; private int tab, insetTop, insetBottom, headMax;
    private Preview preview; private FrameLayout root, full; private ScrollView scroll; private final LinearLayout[] page = new LinearLayout[TABS.length]; private final FrameLayout[] slot = new FrameLayout[2];
    private FrameLayout header; private TextView big, small; private LinearLayout nav; private final LinearLayout[] navItem = new LinearLayout[TABS.length];
    private LinearLayout duelCard; private final View[] pick = new View[Land.NAMES.length]; private Button apply;
    private TextView vPlace, vTime; private UpdateUi updates;

    /** Con 120 fotogrammi anche l'anteprima chiede lo schermo a 120 Hz. */
    private void screenRate() { android.view.WindowManager.LayoutParams a = getWindow().getAttributes(); a.preferredRefreshRate = World.fps(this) == 120 ? 120 : 0; getWindow().setAttributes(a); }

    private final class Preview extends View {
        final Scene scene = new Scene(false); private long last;
        Preview(Context c) { super(c); setContentDescription("Anteprima dello sfondo. Tocca per vederla a tutto schermo."); }
        @Override protected void onSizeChanged(int w, int h, int ow, int oh) { if (w > 0 && h > 0) scene.resize(w, h); }
        @Override protected void onDraw(Canvas c) { long n = SystemClock.uptimeMillis(); int f = World.fps(MainActivity.this); scene.fast = f >= 60; scene.draw(c, last == 0 ? .016f : (n - last) / 1000f); last = n; if (isShown()) { if (f >= 60) postInvalidateOnAnimation(); else postInvalidateDelayed(28); } }
        @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); last = 0; invalidate(); }
        /** Il primo disegno può arrivare prima che la finestra sia visibile: qui l'animazione riparte comunque. */
        @Override public void onVisibilityAggregated(boolean v) { super.onVisibilityAggregated(v); if (v) { last = 0; invalidate(); } }
    }
    private final Runnable tick = new Runnable() { @Override public void run() { refresh(); preview.postDelayed(this, 15000); } };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); dp = getResources().getDisplayMetrics().density; look = Look.of(this); updates = new UpdateUi(this, look); tab = b == null ? 0 : Math.min(TABS.length - 1, b.getInt("tab"));
        getWindow().setBackgroundDrawable(new ColorDrawable(look.bg));
        root = new FrameLayout(this); preview = new Preview(this); preview.setOnClickListener(v -> fullscreen(full.getVisibility() != View.VISIBLE));
        scroll = new ScrollView(this); scroll.setVerticalScrollBarEnabled(false); scroll.setClipToPadding(false);
        LinearLayout body = column(); FrameLayout pages = new FrameLayout(this); LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2); rp.bottomMargin = px(12); body.addView(updates.reminder(), rp); body.addView(pages); scroll.addView(body); root.addView(scroll);
        for (int i = 0; i < TABS.length; i++) { page[i] = column(); pages.addView(page[i]); }
        sfondi(page[0]); prova(page[1]); dettagli(page[2]);

        header = new FrameLayout(this); header.setBackgroundColor(look.bg);
        big = text("", 34, look.text); big.setTypeface(Typeface.DEFAULT_BOLD); big.setGravity(Gravity.CENTER); header.addView(big, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        small = text("", 19, look.text); small.setTypeface(Typeface.DEFAULT_BOLD); FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START); sp.leftMargin = px(24); sp.bottomMargin = px(15); header.addView(small, sp);
        root.addView(header, new FrameLayout.LayoutParams(-1, px(220)));
        scroll.setOnScrollChangeListener((v, x, y, ox, oy) -> shrink(y));

        nav = new LinearLayout(this); nav.setBackground(shape(look.glass, 40, look.edge)); nav.setElevation(px(8)); nav.setPadding(px(6), px(6), px(6), px(6));
        for (int i = 0; i < TABS.length; i++) { final int k = i; LinearLayout t = column(); t.setGravity(Gravity.CENTER_HORIZONTAL); t.setPadding(0, px(9), 0, px(8)); t.setMinimumHeight(px(52));
            ImageView ic = new ImageView(this); ic.setImageResource(ICONS[i]); t.addView(ic, new LinearLayout.LayoutParams(px(22), px(22))); TextView l = text(TABS[i], 11.5f, look.muted); l.setTypeface(Typeface.DEFAULT_BOLD); l.setSingleLine(); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.topMargin = px(4); t.addView(l, lp);
            t.setOnClickListener(v -> { show(k); scroll.scrollTo(0, 0); }); t.setContentDescription(TABS[i]); navItem[i] = t; LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(px(74), -2); if (i > 0) np.leftMargin = px(4); nav.addView(t, np); }
        root.addView(nav, new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));

        full = new FrameLayout(this); full.setBackgroundColor(0xff000000); full.setVisibility(View.GONE); full.setElevation(px(16)); root.addView(full);
        root.setOnApplyWindowInsetsListener((v, in) -> { insetTop = in.getSystemWindowInsetTop(); insetBottom = in.getSystemWindowInsetBottom(); measureHead(); return in; });
        setContentView(root); bars(false); measureHead(); show(tab); updates.intent(getIntent());
    }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("tab", tab); }
    @Override public void onConfigurationChanged(android.content.res.Configuration c) { super.onConfigurationChanged(c); measureHead(); }
    @Override protected void onResume() { super.onResume(); if (Look.of(this).signature() != look.signature()) { recreate(); return; } screenRate(); tick.run(); preview.invalidate(); updates.resume(); aodState(); }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); updates.intent(i); }
    @Override protected void onStop() { super.onStop(); updates.stop(); }
    @Override protected void onPause() { super.onPause(); updates.pause(); preview.removeCallbacks(tick); }
    @Override protected void onDestroy() { super.onDestroy(); updates.destroy(); preview.scene.close(); }
    @SuppressWarnings("deprecation") @Override public void onBackPressed() { if (full.getVisibility() == View.VISIBLE) fullscreen(false); else super.onBackPressed(); }

    // --- struttura
    private void measureHead() {
        int win = getResources().getDisplayMetrics().heightPixels; headMax = Math.max(px(190), Math.min(px(280), Math.round(win * .27f))) + insetTop;
        int side = Math.max(px(14), (getResources().getDisplayMetrics().widthPixels - px(560)) / 2);
        scroll.setPadding(side, headMax, side, px(116) + insetBottom);
        FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) nav.getLayoutParams(); p.bottomMargin = px(16) + insetBottom; nav.setLayoutParams(p); shrink(scroll.getScrollY());
    }
    private void shrink(int y) { // da grande al centro a piccolo in alto a sinistra
        int min = px(60) + insetTop, h = Math.max(min, headMax - Math.max(0, y)); float f = (headMax - h) / (float) Math.max(1, headMax - min);
        ViewGroup.LayoutParams p = header.getLayoutParams(); if (p.height != h) { p.height = h; header.setLayoutParams(p); }
        big.setTranslationY(insetTop / 2f); big.setAlpha(Math.max(0, 1 - f * 2)); small.setAlpha(Math.max(0, f * 2 - 1));
    }
    private void show(int k) {
        tab = k; big.setText(TITLES[k]); small.setText(TITLES[k]);
        for (int i = 0; i < TABS.length; i++) { boolean on = i == k; page[i].setVisibility(on ? View.VISIBLE : View.GONE); navItem[i].setBackground(ripple(on ? look.sel : 0, 34)); navItem[i].setSelected(on);
            int c = on ? look.text : look.muted; ((ImageView) navItem[i].getChildAt(0)).setImageTintList(ColorStateList.valueOf(c)); ((TextView) navItem[i].getChildAt(1)).setTextColor(c); }
        if (k < 2) seat(slot[k]);
        refresh();
    }
    private void seat(FrameLayout into) { ViewGroup old = (ViewGroup) preview.getParent(); if (old == into) return; if (old != null) old.removeView(preview); into.addView(preview, 0, new FrameLayout.LayoutParams(-1, -1)); }
    private void fullscreen(boolean on) { full.setVisibility(on ? View.VISIBLE : View.GONE); seat(on ? full : slot[tab]); bars(on); }
    @SuppressWarnings("deprecation") private void bars(boolean dark) {
        int f = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        getWindow().getDecorView().setSystemUiVisibility(look.light && !dark ? f | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : f);
    }
    private FrameLayout stage(LinearLayout into, int h) {
        FrameLayout f = new FrameLayout(this); f.setBackground(shape(look.card, look.radius, look.edge)); f.setClipToOutline(true); f.setElevation(px(1));
        TextView hint = text("Tocca per ingrandire", 12, 0xffffffff); hint.setTypeface(Typeface.DEFAULT_BOLD); hint.setBackground(shape(0x66000000, 14, 0)); hint.setPadding(px(12), px(5), px(12), px(5)); FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END); p.setMargins(0, 0, px(14), px(14)); f.addView(hint, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, px(h)); lp.bottomMargin = px(14); into.addView(f, lp); return f;
    }

    // --- schede
    private void sfondi(LinearLayout p) {
        slot[0] = stage(p, 360); apply = button("Imposta come sfondo", 1, v -> setWallpaper()); add(p, apply, 0); ((LinearLayout.LayoutParams) apply.getLayoutParams()).bottomMargin = px(14); heading(p, "Scegli lo sfondo");
        for (int r = 0; r < (Land.NAMES.length + 1) / 2; r++) { LinearLayout row = new LinearLayout(this); for (int c = 0; c < 2; c++) { final int k = r * 2 + c; if (k >= Land.NAMES.length) { LinearLayout.LayoutParams e = new LinearLayout.LayoutParams(0, -1, 1); e.leftMargin = px(12); row.addView(new View(this), e); continue; }
                FrameLayout t = new FrameLayout(this); t.setClipToOutline(true); t.setElevation(px(1)); LinearLayout col = column(); t.addView(col);
                ImageView im = new ImageView(this); im.setImageResource(THUMBS[k]); im.setScaleType(ImageView.ScaleType.CENTER_CROP); col.addView(im, new LinearLayout.LayoutParams(-1, px(118)));
                TextView n = text(Land.NAMES[k], 17, look.text), d = text(SUB[k], 13, look.muted); n.setTypeface(Typeface.DEFAULT_BOLD); n.setPadding(px(18), px(12), px(12), 0); d.setPadding(px(18), px(2), px(12), px(16)); d.setMinLines(2); col.addView(n); col.addView(d);
                ImageView ok = new ImageView(this); ok.setImageResource(R.drawable.ic_check); ok.setImageTintList(ColorStateList.valueOf(look.onAccent)); ok.setBackground(shape(look.accent, 14, 0)); ok.setPadding(px(6), px(6), px(6), px(6)); FrameLayout.LayoutParams op = new FrameLayout.LayoutParams(px(28), px(28), Gravity.TOP | Gravity.END); op.setMargins(0, px(12), px(12), 0); t.addView(ok, op);
                t.setOnClickListener(v -> { World.setKind(this, k); marks(); refresh(); }); t.setContentDescription(Land.NAMES[k] + ". " + SUB[k]); pick[k] = t;
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1); lp.bottomMargin = px(12); if (c == 1) lp.leftMargin = px(12); row.addView(t, lp); }
            p.addView(row); }
        marks();
    }
    private void marks() {
        int k = World.kind(this); for (int i = 0; i < pick.length; i++) { boolean on = i == k; GradientDrawable g = shape(look.card, look.radius, 0); g.setStroke(px(on ? 3 : 1), on ? look.accent : look.edge); pick[i].setBackground(shape(look.card, look.radius, 0)); pick[i].setForeground(new RippleDrawable(ColorStateList.valueOf(look.sel), outline(on), g)); pick[i].setSelected(on); ((ViewGroup) pick[i]).getChildAt(1).setVisibility(on ? View.VISIBLE : View.GONE); }
    }
    private Drawable outline(boolean on) { GradientDrawable g = new GradientDrawable(); g.setCornerRadius(look.radius * dp); g.setStroke(px(on ? 3 : 1), on ? look.accent : look.edge); return g; }

    private void prova(LinearLayout p) {
        slot[1] = stage(p, 360);
        LinearLayout c = card(p); note(c, "Guarda come cambia. Lo sfondo del telefono resta sempre quello reale.");
        label(c, "Stagione"); seg(c, new String[]{"Oggi", "Primavera", "Estate", "Autunno", "Inverno"}, 3, 0, i -> { world.tryDay = i == 0 ? null : new Integer[]{105, 195, 297, 15}[i - 1]; refresh(); });
        label(c, "Meteo"); seg(c, new String[]{"Reale", "Sereno", "Nuvole", "Pioggia", "Temporale", "Neve", "Nebbia"}, 3, 0, i -> { world.tryCode = i == 0 ? null : new Integer[]{0, 2, 63, 95, 73, 45}[i - 1]; refresh(); });
        label(c, "Ora"); seg(c, new String[]{"Reale", "Giorno", "Tramonto", "Notte"}, 4, 0, i -> { world.tryElev = i == 0 ? null : new Double[]{35., 1.5, -30.}[i - 1]; refresh(); });
        duelCard = card(p); note(duelCard, "Ogni giorno alle 14:00 il drago sfida il re folletto. Vince uno dei due, a caso, e il suo volto resta sugli stendardi per 24 ore. Se alle 14:00 lo schermo è spento, la sfida parte alla prima accensione entro le 15:00."); add(duelCard, button("Guarda una sfida di prova", 1, v -> { preview.scene.tryDuel(); scroll.smoothScrollTo(0, 0); }), 12);
    }

    private void dettagli(LinearLayout p) {
        heading(p, "Luogo e meteo"); LinearLayout l = rows(p); vPlace = row(l, "Città", true); vTime = row(l, "Ultimo aggiornamento", false);
        LinearLayout u = card(p); add(u, button("Cambia città", 1, v -> askCity()), 0); add(u, button("Usa la mia posizione", 2, v -> locate()), 12); label(u, "Aggiornamento del meteo"); int step = 2; for (int i = 0; i < Weather.STEPS.length; i++) if (Weather.STEPS[i] == Weather.minutes(this)) step = i;
        seg(u, new String[]{"Tempo reale", "15 min", "30 min", "1 ora", "3 ore"}, 3, step, i -> { Weather.setMinutes(this, Weather.STEPS[i]); refresh(); });
        note(u, "Tempo reale prende ogni dato appena esce: la stima cambia ogni quarto d'ora, la stazione vicina di solito ogni mezz'ora o ogni ora. Gli altri intervalli usano meno dati e batteria. A schermo spento non si scarica niente."); ((LinearLayout.LayoutParams) u.getChildAt(u.getChildCount() - 1).getLayoutParams()).topMargin = px(12);
        heading(p, "Aspetto"); LinearLayout c = card(p); int cur = Arrays.asList(Look.IDS).indexOf(Look.id(this));
        seg(c, Look.NAMES, 3, cur, i -> { Weather.prefs(this).edit().putString("theme", Look.IDS[i]).commit(); recreate(); });
        note(c, "Automatico segue il tema di Android. Amoled usa il nero puro. " + (Build.VERSION.SDK_INT >= DynamicColors.MIN_SDK ? "Dinamico prende i colori dallo sfondo del telefono." : "Dinamico richiede Android 12: su questo telefono è uguale ad Automatico.")); ((LinearLayout.LayoutParams) c.getChildAt(c.getChildCount() - 1).getLayoutParams()).topMargin = px(12);
        heading(p, "Lo sfondo"); LinearLayout s = card(p); label(s, "Fotogrammi al secondo"); ((LinearLayout.LayoutParams) s.getChildAt(0).getLayoutParams()).topMargin = 0;
        seg(s, new String[]{"30", "60", "120"}, 3, World.fps(this) / 60, i -> { World.setFps(this, new int[]{30, 60, 120}[i]); screenRate(); preview.invalidate(); });
        note(s, "Più sono, più il movimento è fluido e più lo sfondo usa batteria. 120 funziona solo se lo schermo arriva a 120 Hz ed è attivo nelle impostazioni del telefono."); ((LinearLayout.LayoutParams) s.getChildAt(s.getChildCount() - 1).getLayoutParams()).topMargin = px(12);
        toggle(s, "Ignora il risparmio energetico", World.keepFps(this), k -> World.setKeepFps(this, k));
        note(s, "Se è spento, con il risparmio energetico attivo lo sfondo scende a 10 fotogrammi. Se è acceso tiene quelli scelti sopra e usa più batteria.");
        aod(p); LinearLayout r;
        updates.card(p);
        heading(p, "Informazioni"); r = rows(p); row(r, "Dati meteo", false).setText("Open-Meteo.com, CC BY 4.0");  row(r, "Stazioni", false).setText("aviationweather.gov"); row(r, "Luci notturne", false).setText("NASA Earth Observatory");
        LinearLayout q = card(p); note(q, "Il luogo resta sul telefono. A Open-Meteo arrivano solo le coordinate, arrotondate a circa dieci chilometri, e il nome della città quando la cerchi. Ad aviationweather.gov, che dice se piove davvero alla stazione vicina, arriva solo la zona. A GitHub si chiede soltanto qual è l'ultima versione, senza inviare dati tuoi.");
        sostieni(p);
    }

    private LinearLayout aodAsk; private TextView aodWhy;
    /** L'Always on di Skyly: la scelta, il permesso che serve e una prova. */
    private void aod(LinearLayout p) {
        heading(p, "Always on di Skyly"); LinearLayout a = card(p); label(a, "Sfondo animato a telefono bloccato"); ((LinearLayout.LayoutParams) a.getChildAt(0).getLayoutParams()).topMargin = 0;
        seg(a, new String[]{"Spento", "In carica", "Sempre"}, 3, Aod.mode(this), i -> { Aod.setMode(this, i); aodState(); if (i != Aod.OFF && !Aod.allowed(this)) askOverlay(); });
        note(a, "Quando lo schermo si spegne si apre una schermata scura con lo sfondo animato, l'ora e la data. Vale per tutti gli sfondi. Un tocco riporta alla schermata di blocco, il tasto di accensione la spegne. \"Sempre\" usa molta più batteria: si ferma sotto il 15% e con il risparmio energetico."); ((LinearLayout.LayoutParams) a.getChildAt(a.getChildCount() - 1).getLayoutParams()).topMargin = px(12);
        aodAsk = column(); add(a, aodAsk, 12); aodWhy = text("", 13, look.text); aodWhy.setLineSpacing(0, 1.25f); add(aodAsk, aodWhy, 0); add(aodAsk, button("Dai il permesso", 1, v -> askOverlay()), 12);
        add(a, button("Guarda com'è", 2, v -> startActivity(new Intent(this, Aod.class).putExtra("prova", true))), 12); aodState();
    }
    private void aodState() {
        if (aodAsk == null) return; boolean on = Aod.mode(this) != Aod.OFF, ok = Aod.allowed(this), xiaomi = "xiaomi".equalsIgnoreCase(Build.MANUFACTURER); aodAsk.setVisibility(on && (!ok || xiaomi) ? View.VISIBLE : View.GONE); aodAsk.getChildAt(1).setVisibility(ok ? View.GONE : View.VISIBLE);
        aodWhy.setText((ok ? "" : "Manca il permesso \"Mostra sopra altre app\": senza, Android non lascia aprire la schermata a telefono bloccato. ") + (xiaomi ? "Su Xiaomi servono anche \"Mostra sulla schermata di blocco\" e \"Apri nuove finestre in background\", fra le altre autorizzazioni dell'app." : ""));
    }
    private void askOverlay() {
        try { startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:" + getPackageName()))); }
        catch (ActivityNotFoundException e) { toast("Apri le impostazioni del telefono, poi App, Skyly, Mostra sopra altre app."); }
    }

    private void sostieni(LinearLayout p) { // come in Voltly: ultima scheda di Dettagli, due pulsanti affiancati
        LinearLayout s = card(p); ((LinearLayout.LayoutParams) s.getLayoutParams()).topMargin = px(12);
        ImageView h = new ImageView(this); h.setImageResource(R.drawable.ic_cuore); h.setImageTintList(ColorStateList.valueOf(look.accent)); h.setScaleType(ImageView.ScaleType.CENTER); h.setBackground(shape(look.accent & 0xffffff | 0x26000000, 27, 0));
        LinearLayout.LayoutParams c = new LinearLayout.LayoutParams(px(54), px(54)); c.gravity = Gravity.CENTER_HORIZONTAL; s.addView(h, c);
        TextView t = text("Sostieni il progetto", 18, look.text); t.setTypeface(Typeface.DEFAULT_BOLD); t.setGravity(Gravity.CENTER); add(s, t, 12);
        TextView d = text("Skyly è gratuita, senza pubblicità e senza tracciamento. Se ti piace, puoi sostenere lo sviluppo con una piccola donazione.", 14, look.muted); d.setGravity(Gravity.CENTER); d.setLineSpacing(0, 1.25f); add(s, d, 8);
        LinearLayout r = new LinearLayout(this); add(s, r, 16); String[] names = {"PayPal", "Ko-fi"}, urls = {SupportLinks.PAYPAL, SupportLinks.KOFI};
        for (int i = 0; i < names.length; i++) { final String url = urls[i]; LinearLayout.LayoutParams b = new LinearLayout.LayoutParams(0, px(52), 1); if (i > 0) b.leftMargin = px(12); r.addView(button(names[i], 1, v -> open(url)), b); }
    }
    void open(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)); }
        catch (ActivityNotFoundException e) { toast("Nessun browser per aprire il link."); }
    }

    private void refresh() {
        if (isDestroyed()) return;
        World w = tab == 1 ? world : new World(); // le prove valgono solo nella loro scheda
        w.apply(this, preview.scene); preview.invalidate(); duelCard.setVisibility(World.kind(this) == Land.DRAGHI ? View.VISIBLE : View.GONE);
        Weather.Place p = Weather.place(this); long at = Weather.checkedAt(this);
        vPlace.setText(p == null ? "in cerca…" : p.name); vTime.setText(at == 0 ? "in attesa…" : android.text.format.DateUtils.isToday(at) ? DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(at)) : DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(new Date(at)));
        boolean home = active(WallpaperManager.FLAG_SYSTEM), on = home || active(WallpaperManager.FLAG_LOCK); apply.setText(applyText(home, on)); apply.setTextColor(on ? look.ok : look.onAccent); apply.setBackground(ripple(on ? look.okSoft : look.accent, 26));
        Weather.refreshIfNeeded(this, () -> runOnUiThread(this::refresh));
    }
    /** Skyly è lo sfondo della Home o della schermata di blocco. Prima di Android 14 si può sapere solo della Home. */
    private boolean active(int which) {
        WallpaperManager m = (WallpaperManager) getSystemService(WALLPAPER_SERVICE); WallpaperInfo i = null;
        if (which == WallpaperManager.FLAG_SYSTEM && Build.VERSION.SDK_INT < 34 && StagioniService.active() > 0) return true;
        try { i = which == WallpaperManager.FLAG_SYSTEM ? m.getWallpaperInfo() : Build.VERSION.SDK_INT >= 34 ? m.getWallpaperInfo(which) : null; } catch (RuntimeException e) { /* alcuni telefoni lo negano: resta il pulsante normale */ }
        return i != null && getPackageName().equals(i.getPackageName());
    }
    static String applyText(boolean home, boolean on) { return home ? "Sfondo attivo" : on ? "Attivo nella schermata di blocco" : "Imposta come sfondo"; }
    private void choose(Weather.Place p) { Weather.setPlace(this, p); refresh(); }

    // --- finestre
    Dialog dialog(String title, LinearLayout body) {
        Dialog d = new Dialog(this, look.light ? android.R.style.Theme_DeviceDefault_Light_Dialog_NoActionBar : android.R.style.Theme_DeviceDefault_Dialog_NoActionBar); d.setContentView(frame(title, body)); Window w = d.getWindow(); w.setBackgroundDrawable(new ColorDrawable(0)); w.setLayout(Math.min(px(420), getResources().getDisplayMetrics().widthPixels - px(40)), -2); return d;
    }
    LinearLayout frame(String title, LinearLayout body) {
        LinearLayout c = column(); c.setPadding(px(22), px(22), px(22), px(22)); c.setBackground(shape(look.card, look.radius, look.edge));
        TextView t = text(title, 18, look.text); t.setTypeface(Typeface.DEFAULT_BOLD); t.setPadding(0, 0, 0, px(10)); c.addView(t); c.addView(body); return c;
    }
    private void askCity() {
        LinearLayout b = column(); EditText e = new EditText(this); e.setHint("Nome della città"); e.setTextColor(look.text); e.setHintTextColor(look.muted); e.setSingleLine(); e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS); e.setImeOptions(EditorInfo.IME_ACTION_SEARCH); e.setBackground(shape(look.track, 20, 0)); e.setPadding(px(18), px(14), px(18), px(14)); b.addView(e);
        Dialog d = dialog("Cambia città", b); Runnable go = () -> { d.dismiss(); search(e.getText().toString().trim()); };
        LinearLayout r = new LinearLayout(this); r.addView(button("Cerca", 1, v -> go.run()), new LinearLayout.LayoutParams(0, px(48), 1)); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, px(48), 1); lp.leftMargin = px(10); r.addView(button("Annulla", 2, v -> d.dismiss()), lp); add(b, r, 16);
        e.setOnEditorActionListener((v, a, ev) -> { go.run(); return true; }); d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE); d.show(); e.requestFocus();
    }
    private void search(String q) {
        if (q.length() < 2) return;
        Weather.async(() -> {
            List<Weather.Place> l = null; try { l = Weather.search(q, 6); } catch (Exception ex) { android.util.Log.w("Stagioni", "ricerca: " + ex); }
            final List<Weather.Place> found = l;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                if (found == null) { toast("Ricerca non riuscita. Controlla la connessione e riprova."); return; }
                if (found.isEmpty()) { toast("Nessuna città trovata per “" + q + "”."); return; }
                LinearLayout b = column(); Dialog d = dialog("Scegli la città", b);
                for (Weather.Place p : found) { TextView t = text(p.name, 15, look.label); t.setGravity(Gravity.CENTER_VERTICAL); t.setMinHeight(px(50)); t.setPadding(px(8), px(8), px(8), px(8)); t.setBackground(ripple(0, 14)); t.setOnClickListener(v -> { d.dismiss(); choose(p); }); b.addView(t); }
                d.show();
            });
        });
    }

    private void locate() {
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) { requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, 1); return; }
        LocationManager m = (LocationManager) getSystemService(LOCATION_SERVICE); Location best = null;
        for (String p : m.getProviders(true)) try { Location l = m.getLastKnownLocation(p); if (l != null && (best == null || l.getTime() > best.getTime())) best = l; } catch (SecurityException ignored) { /* provider che richiede la posizione precisa */ }
        if (best != null && System.currentTimeMillis() - best.getTime() < 6 * 3600_000L) { located(best); return; }
        if (!m.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) { toast("Posizione disattivata. Attivala oppure scegli la città a mano."); return; }
        toast("Cerco la posizione…"); final boolean[] got = {false};
        LocationListener ls = new LocationListener() {
            @Override public void onLocationChanged(Location l) { got[0] = true; m.removeUpdates(this); if (!isDestroyed()) located(l); }
            @Override public void onStatusChanged(String p, int s, Bundle b) { } @Override public void onProviderEnabled(String p) { } @Override public void onProviderDisabled(String p) { }
        };
        m.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 0, 0, ls, Looper.getMainLooper());
        preview.postDelayed(() -> { if (!got[0]) { m.removeUpdates(ls); if (!isDestroyed()) toast("Posizione non trovata. Scegli la città a mano."); } }, 20000);
    }
    private void located(Location l) {
        Weather.async(() -> {
            String n = "La mia posizione";
            try { List<Address> a = new Geocoder(this, Locale.getDefault()).getFromLocation(l.getLatitude(), l.getLongitude(), 1); if (a != null && !a.isEmpty() && a.get(0).getLocality() != null) n = a.get(0).getLocality(); } catch (Exception e) { android.util.Log.w("Stagioni", "nome del luogo: " + e); }
            final String name = n; runOnUiThread(() -> { if (!isDestroyed()) choose(new Weather.Place(name, l.getLatitude(), l.getLongitude())); });
        });
    }
    @Override public void onRequestPermissionsResult(int q, String[] p, int[] g) { if (q == UpdateUi.ASK) { updates.paint(); return; } if (g.length > 0 && g[0] == PackageManager.PERMISSION_GRANTED) locate(); else toast("Va bene: scegli la città a mano."); }

    private static final int SET = 71;
    /** Tornando dalla schermata di Android lo sfondo può partire un attimo dopo: si ricontrolla più volte. */
    private void applied() {
        for (int ms : new int[]{400, 1500, 4000}) preview.postDelayed(() -> { if (isDestroyed()) return; refresh(); }, ms);
    }
    @Override protected void onActivityResult(int q, int result, Intent d) { super.onActivityResult(q, result, d); if (q == SET) applied(); }
    private void setWallpaper() {
        try { startActivityForResult(new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, new ComponentName(this, StagioniService.class)), SET); }
        catch (ActivityNotFoundException e) { try { startActivity(new Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)); } catch (ActivityNotFoundException e2) { toast("Questo telefono non permette gli sfondi animati."); } }
    }

    // --- mattoni dell'interfaccia
    interface Pick { void at(int i); }
    int px(float v) { return Math.round(v * dp); }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
    LinearLayout column() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    TextView text(String s, float sp, int col) { TextView t = new TextView(this); t.setText(s); t.setTextSize(sp); t.setTextColor(col); return t; }
    GradientDrawable shape(int col, float r, int edge) { GradientDrawable g = new GradientDrawable(); g.setColor(col); g.setCornerRadius(r * dp); if (edge != 0) g.setStroke(Math.max(1, px(1)), edge); return g; }
    Drawable ripple(int col, float r) { return new RippleDrawable(ColorStateList.valueOf(look.sel), shape(col, r, 0), shape(0xffffffff, r, 0)); }
    void add(LinearLayout into, View v, int top) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, v instanceof Button ? px(52) : -2); p.topMargin = px(top); into.addView(v, p); }
    void heading(LinearLayout into, String s) { TextView t = text(s, 14, look.muted); t.setTypeface(Typeface.DEFAULT_BOLD); t.setPadding(px(22), px(8), px(22), px(9)); into.addView(t); }
    void label(LinearLayout into, String s) { TextView t = text(s, 15, look.label); add(into, t, 18); ((LinearLayout.LayoutParams) t.getLayoutParams()).bottomMargin = px(10); }
    private void toggle(LinearLayout into, String s, boolean on, java.util.function.Consumer<Boolean> set) {
        Switch t = new Switch(this); t.setText(s); t.setTextSize(15); t.setTextColor(look.label); t.setMinHeight(px(48)); t.setSwitchPadding(px(12)); t.setChecked(on);
        int[][] st = {{android.R.attr.state_checked}, {}}; t.setThumbTintList(new ColorStateList(st, new int[]{look.accent, look.muted})); t.setTrackTintList(new ColorStateList(st, new int[]{look.accent, look.muted}));
        t.setOnCheckedChangeListener((v, k) -> set.accept(k)); add(into, t, 12);
    }
    void note(LinearLayout into, String s) { TextView t = text(s, 13, look.muted); t.setLineSpacing(0, 1.25f); add(into, t, 0); }
    private LinearLayout box(LinearLayout into, int pad) { LinearLayout c = column(); c.setBackground(shape(look.card, look.radius, look.edge)); c.setElevation(px(1)); c.setPadding(px(22), px(pad), px(22), px(pad)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.bottomMargin = px(14); into.addView(c, p); return c; }
    LinearLayout card(LinearLayout into) { return box(into, 22); }
    private LinearLayout rows(LinearLayout into) { return box(into, 6); }
    private TextView row(LinearLayout into, String name, boolean wrap) {
        if (into.getChildCount() > 0) { View l = new View(this); l.setBackgroundColor(look.line); into.addView(l, new LinearLayout.LayoutParams(-1, Math.max(1, px(1)))); }
        LinearLayout r = new LinearLayout(this); r.setPadding(0, px(16), 0, px(16)); r.setGravity(Gravity.CENTER_VERTICAL); r.addView(text(name, 15, look.label)); TextView b = text("", 15, look.accent); b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); b.setGravity(Gravity.END); b.setMaxLines(wrap ? 3 : 2); b.setEllipsize(TextUtils.TruncateAt.END); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1); p.leftMargin = px(14); r.addView(b, p); into.addView(r); return b;
    }
    Button button(String s, int kind, View.OnClickListener l) { // 1 pieno, 2 secondario
        Button b = new Button(this); b.setText(s); b.setAllCaps(false); b.setTextSize(16); b.setTypeface(Typeface.DEFAULT_BOLD); paintButton(b, kind); b.setStateListAnimator(null); b.setPadding(px(8), 0, px(8), 0); b.setOnClickListener(l); return b;
    }
    void paintButton(Button b, int kind) { b.setTextColor(kind == 1 ? look.onAccent : look.text); b.setBackground(ripple(kind == 1 ? look.accent : look.track, 26)); }
    void seg(LinearLayout into, String[] names, int per, int sel, Pick on) { // selettore a pillola; va a capo quando le voci sono tante
        LinearLayout box = column(); box.setBackground(shape(look.track, 22, 0)); box.setPadding(px(3), px(3), px(3), px(3)); TextView[] all = new TextView[names.length]; LinearLayout r = null;
        for (int i = 0; i < names.length; i++) { final int k = i; if (i % per == 0) { r = new LinearLayout(this); box.addView(r); }
            TextView t = text(names[i], 13, look.muted); t.setTypeface(Typeface.DEFAULT_BOLD); t.setGravity(Gravity.CENTER); t.setSingleLine(); t.setMinHeight(px(42)); t.setClickable(true); all[i] = t;
            t.setOnClickListener(v -> { segMark(all, k); on.at(k); }); r.addView(t, new LinearLayout.LayoutParams(0, -2, 1)); }
        segMark(all, sel); add(into, box, 0);
    }
    private void segMark(TextView[] all, int k) { for (int i = 0; i < all.length; i++) { boolean on = i == k; all[i].setSelected(on); all[i].setTextColor(on ? look.text : look.muted); all[i].setBackground(on ? ripple(look.card, 19) : ripple(0, 19)); all[i].setElevation(on ? px(1) : 0); } }
}
