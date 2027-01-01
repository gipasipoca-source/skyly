package it.stagioni.wallpaper;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

/**
 * Regole e stato degli aggiornamenti, le stesse di Voltly (lì in UpdateFlow).
 * Controllo automatico: all'apertura dell'app e in secondo piano (UpdateJob), al massimo uno all'ora; dopo un errore si riprova da 15 minuti in poi.
 * Finestra: mostrarla equivale a "Più tardi", per quella versione non torna per 24 ore; una versione ancora più recente la fa ricomparire subito.
 * Promemoria in alto: resta finché la versione già annunciata non è installata; la × lo nasconde fino alla prossima apertura.
 * Notifica di Android: una sola volta per versione, solo ad app chiusa.
 */
final class Updates {
    static final long HOUR = 3600_000L, RETRY = 15 * 60_000L, POSTPONE = 24 * HOUR, SLACK = 5 * 60_000L;
    private static boolean checking, error, hidden; private static String why = "";
    private Updates() { }

    static SharedPreferences prefs(Context c) { return c.getApplicationContext().getSharedPreferences("updates", Context.MODE_PRIVATE); }
    private static PackageInfo self(Context c) { try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0); } catch (PackageManager.NameNotFoundException e) { throw new IllegalStateException(e); } } // è questa app: c'è sempre
    static String version(Context c) { return self(c).versionName; }
    static long code(Context c) { return Installer.code(self(c)); }

    // --- regole, provabili da sole
    /** Un orologio spostato indietro (ultimo tentativo nel futuro) non blocca per sempre. In secondo piano 5 minuti di tolleranza: Android non è puntuale. */
    static boolean due(long now, long attempt, boolean failed, boolean background) { return attempt <= 0 || now < attempt || now - attempt >= (failed ? RETRY : background ? HOUR - SLACK : HOUR); }
    static boolean noticeDue(String latest, String postVer, long postAt, long now) { return postVer.isEmpty() || UpdateRules.isNewer(latest, postVer) || now < postAt || now - postAt >= POSTPONE; }
    static boolean notifyDue(String latest, String installed, String postVer, long postAt, String notified, long now) {
        return UpdateRules.isNewer(latest, installed) && (notified.isEmpty() || UpdateRules.isNewer(latest, notified)) && noticeDue(latest, postVer, postAt, now);
    }

    // --- controllo
    static boolean auto(Context c) { return prefs(c).getBoolean("auto", true); }
    static void setAuto(Context c, boolean on) { prefs(c).edit().putBoolean("auto", on).apply(); }
    static synchronized boolean begin(Context c, boolean manual, boolean background, long now) {
        SharedPreferences p = prefs(c); if (checking || !manual && (!auto(c) || !due(now, p.getLong("attempt", 0), p.getBoolean("failed", false), background))) return false;
        p.edit().putLong("attempt", now).apply(); checking = true; if (manual) error = false; return true;
    }
    /** Esito; r nullo = fallito: l'automatico non mostra niente, quello chiesto a mano mostra l'errore. */
    static synchronized void finish(Context c, ReleaseInfo r, boolean manual, long now, String reason) {
        checking = false; SharedPreferences.Editor e = prefs(c).edit().putBoolean("failed", r == null);
        if (r == null) { if (manual) { error = true; why = reason == null ? "" : reason; } e.apply(); return; }
        error = false; why = "";
        e.putLong("checked", now).putString("latest", r.version).putString("target", r.target).putString("page", r.page).putString("notes", r.notes).putLong("size", r.size);
        if (manual && UpdateRules.isNewer(r.version, version(c))) e.putString("postVer", r.version).putLong("postAt", now); // chi cerca a mano lo vede già
        e.apply();
    }
    static synchronized boolean checking() { return checking; }
    static synchronized String failure() { return error ? why : null; }
    static long checked(Context c) { return prefs(c).getLong("checked", 0); }

    // --- versione trovata
    static String latest(Context c) { return prefs(c).getString("latest", ""); }
    static boolean available(Context c) { return UpdateRules.isNewer(latest(c), version(c)); }
    static String notes(Context c) { return ReleaseNotes.forLanguage(prefs(c).getString("notes", ""), "it"); }
    static long size(Context c) { return prefs(c).getLong("size", 0); }
    /** L'APK da scaricare: sempre un file di questo repository, altrimenti stringa vuota. */
    static String apk(Context c) { String t = prefs(c).getString("target", ""); return UpdateRules.isApkDownload(t) ? t : ""; }
    static String page(Context c) { String p = prefs(c).getString("page", ""); return UpdateRules.isReleasePage(p) ? p : UpdateRules.RELEASES_PAGE; }

    // --- finestra, promemoria e notifica
    static boolean noticeDue(Context c, long now) { SharedPreferences p = prefs(c); return available(c) && noticeDue(latest(c), p.getString("postVer", ""), p.getLong("postAt", 0), now); }
    static void noticeShown(Context c, long now) { prefs(c).edit().putString("postVer", latest(c)).putLong("postAt", now).apply(); }
    static boolean reminder(Context c) { String v = prefs(c).getString("postVer", ""); return !hidden && available(c) && !v.isEmpty() && !UpdateRules.isNewer(latest(c), v); }
    static void hide(boolean on) { hidden = on; }
    static boolean notifyOn(Context c) { return prefs(c).getBoolean("notify", true); }
    static void setNotify(Context c, boolean on) { prefs(c).edit().putBoolean("notify", on).apply(); }
    static boolean notificationDue(Context c, long now) { SharedPreferences p = prefs(c); return notifyDue(latest(c), version(c), p.getString("postVer", ""), p.getLong("postAt", 0), p.getString("notified", ""), now); }
    static void notified(Context c) { prefs(c).edit().putString("notified", latest(c)).apply(); }

    // --- novità: una finestra sola dopo l'aggiornamento, mai alla prima installazione
    static final String[] NEWS = {
        "Draghi: il drago è tutto nuovo, viola, con scaglie, ali a membrana, luci e ombre. Vola attorno al castello passandoci anche dietro, e ogni tanto atterra e va a raccogliere le gemme nel prato. Di rado appare una sfera verde e oro, e un folletto prova a rubarla.",
        "Draghi: il castello è nuovo, tondo e coi tetti a scaglie, con due striscioni del re folletto. Il portale ha un arco in pietra chiara e blu, e dentro si vede il cielo azzurro di un altro mondo.",
        "In Dettagli puoi scegliere anche 120 fotogrammi al secondo."};
    static boolean newsDue(Context c) { PackageInfo i = self(c); return i.firstInstallTime != i.lastUpdateTime && prefs(c).getLong("news", 0) < code(c); }
    static void newsShown(Context c) { prefs(c).edit().putLong("news", code(c)).apply(); }
}
