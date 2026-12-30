package it.stagioni.wallpaper;

import android.Manifest;
import android.app.Dialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Build;
import android.view.*;
import android.widget.*;
import java.text.DateFormat;
import java.util.Date;

/** Aggiornamenti nell'interfaccia, come in Voltly: scheda in Dettagli, promemoria in alto, finestra con scaricamento e installazione, novità. */
final class UpdateUi implements Installer.Listener {
    static final int ASK = 7;
    private final MainActivity a; private final Look look; private boolean resumed, tapped, alive = true;
    private LinearLayout remind; private TextView version, status, last, blocked; private Button get, check, allow;
    private Dialog window, news; private ProgressBar bar; private TextView percent; private String shown = "", later = ""; // later: stato rimandato a mano, non si riapre da solo

    UpdateUi(MainActivity a, Look look) { this.a = a; this.look = look; Installer.cleanup(a); Installer.setListener(this); }

    // --- ciclo di vita, chiamato da MainActivity
    void intent(Intent i) { if (i != null && UpdateNotifier.UPDATE.equals(i.getStringExtra(UpdateNotifier.EXTRA))) { i.removeExtra(UpdateNotifier.EXTRA); tapped = true; UpdateNotifier.cancel(a); if (resumed) windows(); } }
    void resume() { resumed = true; UpdateNotifier.visible = true; UpdateNotifier.cancel(a); UpdateNotifier.sync(a); Installer.onResume(a); paint(); windows(); check(false); }
    void pause() { resumed = false; UpdateNotifier.visible = false; }
    void stop() { if (!a.isChangingConfigurations()) { Updates.hide(false); tapped = false; } }
    void destroy() { alive = false; Installer.clearListener(this); if (window != null) window.dismiss(); if (news != null) news.dismiss(); }

    private void check(boolean manual) {
        if (!Updates.begin(a, manual, false, System.currentTimeMillis())) return;
        paint(); final android.content.Context app = a.getApplicationContext();
        new Thread(() -> {
            ReleaseInfo r = null; String why = null; try { r = UpdateChecker.fetch(); } catch (Exception e) { why = UpdateChecker.reason(e); }
            Updates.finish(app, r, manual, System.currentTimeMillis(), why); a.runOnUiThread(() -> { if (alive) { paint(); windows(); } });
        }, "aggiornamenti").start();
    }

    // --- scheda in Dettagli
    void card(LinearLayout p) {
        a.heading(p, "Aggiornamenti"); LinearLayout c = a.card(p);
        version = a.text("Versione attuale " + Updates.version(a), 15, look.label); c.addView(version);
        status = a.text("", 15, look.accent); status.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); a.add(c, status, 10);
        last = a.text("", 13, look.muted); a.add(c, last, 4);
        get = a.button("Installa", 1, v -> open()); a.add(c, get, 16);
        check = a.button("Cerca aggiornamenti", 1, v -> check(true)); a.add(c, check, 16);
        a.add(c, a.button("Novità di questa versione", 2, v -> news()), 12);
        a.label(c, "Controllo automatico"); a.seg(c, new String[]{"Attivo", "Spento"}, 2, Updates.auto(a) ? 0 : 1, i -> { Updates.setAuto(a, i == 0); UpdateNotifier.sync(a); paint(); if (i == 0) check(false); });
        a.note(c, "Controlla GitHub circa ogni ora. Nessun tracciamento."); top(c, 12);
        a.label(c, "Notifica degli aggiornamenti"); a.seg(c, new String[]{"Attiva", "Spenta"}, 2, Updates.notifyOn(a) ? 0 : 1, i -> { Updates.setNotify(a, i == 0); UpdateNotifier.sync(a); paint(); });
        a.note(c, "Ti avvisa una sola volta per ogni nuova versione, anche con l'app chiusa. Segue il controllo automatico."); top(c, 12);
        blocked = a.text("Android sta bloccando le notifiche di Skyly.", 13, look.text); a.add(c, blocked, 14); allow = a.button("Consenti le notifiche", 2, v -> allow()); a.add(c, allow, 10);
    }
    private void top(LinearLayout c, int dp) { ((LinearLayout.LayoutParams) c.getChildAt(c.getChildCount() - 1).getLayoutParams()).topMargin = a.px(dp); }
    private void allow() {
        if (Build.VERSION.SDK_INT >= 33 && !Updates.prefs(a).getBoolean("asked", false)) { Updates.prefs(a).edit().putBoolean("asked", true).apply(); a.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, ASK); }
        else a.startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, a.getPackageName()));
    }

    void paint() {
        boolean on = Updates.available(a), busy = Updates.checking(); String bad = Updates.failure(); long at = Updates.checked(a);
        status.setText(busy ? "Controllo in corso…" : bad != null ? "Impossibile controllare gli aggiornamenti" + (bad.isEmpty() ? "" : " (" + bad + ")") : on ? "Aggiornamento disponibile: " + Updates.latest(a) : at > 0 ? "L'app è aggiornata" : "");
        status.setTextColor(busy || bad != null ? look.text : on ? look.accent : look.ok); status.setVisibility(status.length() > 0 ? View.VISIBLE : View.GONE);
        last.setText("Ultimo controllo: " + (at == 0 ? "mai" : (android.text.format.DateUtils.isToday(at) ? DateFormat.getTimeInstance(DateFormat.SHORT) : DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)).format(new Date(at))));
        get.setVisibility(on ? View.VISIBLE : View.GONE); a.paintButton(check, on ? 2 : 1); check.setEnabled(!busy); check.setText(busy ? "Controllo in corso…" : "Cerca aggiornamenti");
        boolean no = Updates.auto(a) && Updates.notifyOn(a) && !UpdateNotifier.allowed(a); blocked.setVisibility(no ? View.VISIBLE : View.GONE); allow.setVisibility(no ? View.VISIBLE : View.GONE);
        if (remind != null) { remind.setVisibility(Updates.reminder(a) && window == null ? View.VISIBLE : View.GONE); ((TextView) remind.getChildAt(0)).setText("Aggiornamento " + Updates.latest(a) + " disponibile"); }
    }

    /** Promemoria sopra il contenuto di ogni scheda. */
    View reminder() {
        LinearLayout r = remind = new LinearLayout(a); r.setGravity(Gravity.CENTER_VERTICAL); r.setBackground(a.shape(look.card, 24, look.edge)); r.setElevation(a.px(1)); r.setPadding(a.px(18), a.px(6), a.px(6), a.px(6)); r.setMinimumHeight(a.px(60)); r.setVisibility(View.GONE);
        TextView t = a.text("", 14, look.text); t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        Button b = a.button("Installa", 1, v -> open()); b.setTextSize(14); b.setPadding(a.px(16), 0, a.px(16), 0); r.addView(b, new LinearLayout.LayoutParams(-2, a.px(44)));
        TextView x = a.text("×", 22, look.muted); x.setGravity(Gravity.CENTER); x.setContentDescription("Nascondi promemoria"); x.setBackground(a.ripple(0, 22)); x.setOnClickListener(v -> { Updates.hide(true); paint(); }); r.addView(x, new LinearLayout.LayoutParams(a.px(44), a.px(44))); return r;
    }

    // --- finestre
    /** Apre da sola la finestra giusta: lo scaricamento in corso, le novità una volta sola, l'avviso di una nuova versione. */
    private void windows() {
        if (!resumed || !alive) return;
        if (!Installer.state().equals("idle")) { if (window == null && !Installer.state().equals(later)) open(); return; } later = "";
        if (tapped && Updates.available(a)) { tapped = false; if (news != null) news.dismiss(); open(); return; }
        if (window != null || news != null) return;
        if (Updates.newsDue(a)) news(); else if (Updates.noticeDue(a, System.currentTimeMillis())) open();
    }
    private void news() {
        if (news != null) return; Updates.newsShown(a); LinearLayout b = a.column(); StringBuilder s = new StringBuilder(); for (String n : Updates.NEWS) s.append(s.length() > 0 ? "\n\n" : "").append("• ").append(n);
        TextView t = a.text(s.toString(), 14, look.label); t.setLineSpacing(0, 1.25f); b.addView(scroll(t)); news = a.dialog("Novità della versione " + Updates.version(a), b);
        a.add(b, a.button("Ho capito", 1, v -> news.dismiss()), 18); news.setOnDismissListener(d -> { news = null; if (alive) windows(); }); news.show();
    }
    private void open() {
        if (window != null || !alive) return; Updates.noticeShown(a, System.currentTimeMillis());
        window = a.dialog("", a.column()); window.setCanceledOnTouchOutside(false); window.setOnCancelListener(d -> second()); window.setOnDismissListener(d -> { window = null; shown = ""; if (alive) paint(); });
        render(); window.show(); paint();
    }
    /** Il pulsante secondario, che è anche il tasto Indietro: annulla ciò che è in corso, oppure rimanda. */
    private void second() { String s = Installer.state(); if (s.equals("downloading") || s.equals("perm") || s.equals("error")) Installer.cancel(a); else later = s; }
    private void render() {
        String s = Installer.state(); if (window == null) return; if (s.equals(shown) && s.equals("downloading")) { progress(); return; }
        shown = s; bar = null; percent = null; LinearLayout b = a.column(); String title = "Aggiornamento disponibile", main = null, no = "Più tardi"; View.OnClickListener go = null; boolean page = false;
        String found = "È disponibile la versione " + Updates.latest(a) + "."; int fails = Installer.failures();
        switch (s) {
            case "downloading": line(b, found, look.label); no = "Annulla"; bar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal); bar.setMax(100); bar.setProgressTintList(ColorStateList.valueOf(look.accent)); bar.setProgressBackgroundTintList(ColorStateList.valueOf(look.muted)); a.add(b, bar, 14); percent = line(b, "", look.muted); progress(); break;
            case "ready": line(b, found, look.label); line(b, "Download completato. Tocca Installa per continuare.", look.muted); main = "Installa"; go = v -> Installer.install(a); break;
            case "perm": title = "Autorizzazione necessaria"; line(b, "Per installare l'aggiornamento dall'app, Android richiede di autorizzare Skyly a installare app.", look.label); main = "Apri impostazioni"; go = v -> Installer.openSettings(a); no = "Annulla"; break;
            case "error": title = "Download non riuscito"; line(b, reason(Installer.error()), look.label); main = "Riprova"; go = v -> start(); no = "Chiudi"; page = fails >= 2 || Installer.error().equals("missing"); break;
            default: line(b, found, look.label); String n = Updates.notes(a);
                if (Updates.apk(a).isEmpty()) { line(b, reason("missing"), look.muted); page = true; }
                else { if (!n.isEmpty()) { TextView t = a.text(n, 14, look.muted); t.setLineSpacing(0, 1.25f); a.add(b, scroll(t), 10); } main = "Scarica e installa"; go = v -> start(); }
        }
        if (main != null) a.add(b, a.button(main, 1, go), 18);
        a.add(b, a.button(no, 2, v -> { second(); if (window != null) window.dismiss(); }), main != null ? 10 : 18);
        if (page) { TextView t = a.text("Apri la pagina della Release", 14, look.accent); t.setGravity(Gravity.CENTER); t.setPadding(0, a.px(14), 0, a.px(4)); t.setOnClickListener(v -> a.open(Updates.page(a))); b.addView(t); }
        window.setContentView(a.frame(title, b));
    }
    private void progress() { if (bar != null) { bar.setProgress(Installer.percent()); percent.setText("Download in corso… " + Installer.percent() + "%"); } }
    private TextView line(LinearLayout b, String s, int col) { TextView t = a.text(s, 14, col); t.setLineSpacing(0, 1.25f); a.add(b, t, b.getChildCount() > 0 ? 10 : 0); return t; }
    private void start() { Installer.start(a, Updates.latest(a), Updates.apk(a), Updates.size(a)); }
    /** Testi lunghi: scorrono, senza spingere i pulsanti fuori dallo schermo. */
    private View scroll(View v) {
        ScrollView s = new ScrollView(a) { @Override protected void onMeasure(int w, int h) { super.onMeasure(w, MeasureSpec.makeMeasureSpec(a.getResources().getDisplayMetrics().heightPixels * 2 / 5, MeasureSpec.AT_MOST)); } }; s.addView(v); return s;
    }
    private static String reason(String k) {
        switch (k) {
            case "network": return "Connessione assente o interrotta.";
            case "space": return "Spazio insufficiente sul telefono.";
            case "rate": return "GitHub ha limitato le richieste. Riprova tra un po'.";
            case "missing": return "In questa Release non c'è un APK da scaricare nell'app.";
            case "corrupt": return "Il file scaricato non è valido.";
            case "old": return "Il file scaricato non è più recente della versione installata.";
            case "signature": return "La firma dell'aggiornamento non corrisponde a quella dell'app installata.";
            default: return "Qualcosa è andato storto.";
        }
    }

    // --- dallo scaricamento, da qualsiasi thread
    @Override public void changed(boolean full) { a.runOnUiThread(() -> { if (!alive) return; if (Installer.state().equals("idle")) { if (window != null) window.dismiss(); } else if (window != null) render(); else windows(); }); }
    @Override public void launch() { a.runOnUiThread(() -> { if (resumed && alive) Installer.install(a); }); }
}
