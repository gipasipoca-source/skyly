package it.stagioni.wallpaper;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.content.Context;

/** Controllo degli aggiornamenti in secondo piano, circa ogni ora e solo con la rete: come UpdateWorker di Voltly, ma con lo strumento di Android, senza librerie. */
public class UpdateJob extends JobService {
    @Override public boolean onStartJob(JobParameters q) {
        new Thread(() -> { try { run(getApplicationContext()); } finally { jobFinished(q, false); } }, "aggiornamenti").start(); return true;
    }
    @Override public boolean onStopJob(JobParameters q) { return false; }
    static void run(Context c) {
        if (!Updates.notifyOn(c)) return;
        if (Updates.begin(c, false, true, System.currentTimeMillis())) {
            ReleaseInfo r = null; try { r = UpdateChecker.fetch(); } catch (Exception e) { android.util.Log.w("Stagioni", "aggiornamenti: " + e); }
            Updates.finish(c, r, false, System.currentTimeMillis(), null);
        }
        UpdateNotifier.maybe(c);
    }
}
