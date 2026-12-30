package it.stagioni.wallpaper;

import android.app.*;
import android.app.job.*;
import android.content.*;

/** Notifica di Android per una nuova versione. Il controllo in secondo piano si programma solo se controllo automatico e notifica sono accesi. */
final class UpdateNotifier {
    static final String CHANNEL = "updates", EXTRA = "open", UPDATE = "update"; static final int ID = 3;
    /** L'app è in primo piano: lì c'è già la finestra. */
    static volatile boolean visible;
    private UpdateNotifier() { }

    static void sync(Context c) {
        try {
            JobScheduler s = c.getSystemService(JobScheduler.class); boolean on = Updates.auto(c) && Updates.notifyOn(c);
            if (!on) { s.cancel(ID); cancel(c); }
            else if (s.getPendingJob(ID) == null) s.schedule(new JobInfo.Builder(ID, new ComponentName(c, UpdateJob.class)).setPeriodic(Updates.HOUR).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build());
        } catch (RuntimeException e) { android.util.Log.w("Stagioni", "controllo non programmato: " + e); } // resta quello all'apertura dell'app
    }
    static boolean allowed(Context c) { return c.getSystemService(NotificationManager.class).areNotificationsEnabled(); }
    static synchronized boolean maybe(Context c) {
        if (!Updates.notifyOn(c) || !Updates.auto(c) || visible || !allowed(c) || !Updates.notificationDue(c, System.currentTimeMillis())) return false;
        NotificationManager m = c.getSystemService(NotificationManager.class); NotificationChannel h = new NotificationChannel(CHANNEL, "Aggiornamenti", NotificationManager.IMPORTANCE_LOW); h.setShowBadge(false); m.createNotificationChannel(h);
        Intent i = new Intent(c, MainActivity.class).putExtra(EXTRA, UPDATE).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        m.notify(ID, new Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_sfondi).setContentTitle("Aggiornamento disponibile").setContentText("È disponibile Skyly " + Updates.latest(c) + ". Tocca per aggiornare.")
            .setContentIntent(PendingIntent.getActivity(c, 5, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).setAutoCancel(true).setOnlyAlertOnce(true).build());
        Updates.notified(c); return true;
    }
    static void cancel(Context c) { c.getSystemService(NotificationManager.class).cancel(ID); }
}
