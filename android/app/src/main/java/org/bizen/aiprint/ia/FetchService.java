package org.bizen.aiprint.ia;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import org.bizen.aiprint.R;
import org.bizen.aiprint.kids.Gallery;
import org.bizen.aiprint.ui.ImagesActivity;
import org.bizen.aiprint.ui.KidsActivity;
import org.bizen.aiprint.ui.Languages;
import org.bizen.aiprint.ui.MainActivity;

/** Va chercher l'image terminée quand l'application est fermée ou occupée ailleurs, puis prévient. */
public final class FetchService extends JobService {
    private static final String CHANNEL = "images";
    /** Mode dont l'écran est visible : il annonce lui-même son image. */
    private static volatile String watched;

    public static void setWatched(String slot, boolean on) {
        if (on) watched = slot;
        else if (slot.equals(watched)) watched = null;
    }

    private static int number(String slot) { return slot.equals(Pending.KIDS) ? 2 : 1; }

    /** Prépare une visite au serveur vers la fin prévue du dessin. Android choisit le moment exact. */
    public static void schedule(Context c, String slot) {
        Pending p = new Pending(c, slot);
        if (p.id() == null) return;
        android.os.PersistableBundle extras = new android.os.PersistableBundle();
        extras.putString("slot", slot);
        c.getSystemService(JobScheduler.class).schedule(new JobInfo.Builder(number(slot), new ComponentName(c, FetchService.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setMinimumLatency(Math.max(15, p.remainingSeconds()) * 1000L)
                .setBackoffCriteria(60000, JobInfo.BACKOFF_POLICY_EXPONENTIAL).setExtras(extras).build());
    }

    public static void cancel(Context c, String slot) { c.getSystemService(JobScheduler.class).cancel(number(slot)); }

    /** L'écran montre déjà l'image : l'annonce ne sert plus. */
    public static void clearNotification(Context c, String slot) {
        c.getSystemService(NotificationManager.class).cancel(number(slot));
    }

    @Override public boolean onStartJob(final JobParameters job) {
        final String slot = job.getExtras().getString("slot", Pending.NORMAL);
        new Thread("image") {
            @Override public void run() {
                Pending p = new Pending(FetchService.this, slot);
                Pending.Result r = p.fetch();
                if (r.error != 0) p.rememberFailure();
                if (!slot.equals(watched) && (r.file != null || r.error != 0)) announce(slot, r.file);
                boolean silent = r.again && r.state == null; // serveur injoignable : attendre de plus en plus
                jobFinished(job, silent);
                if (r.again && !silent) schedule(FetchService.this, slot);
            }
        }.start();
        return true;
    }

    /** Coupée par Android, réseau perdu par exemple : à reprendre plus tard. */
    @Override public boolean onStopJob(JobParameters job) { return true; }

    private void announce(String slot, String file) {
        Context c = Languages.localized(this);
        boolean kids = slot.equals(Pending.KIDS);
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL, c.getString(R.string.notify_channel),
                NotificationManager.IMPORTANCE_DEFAULT));
        Intent home = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Intent screen = new Intent(this, kids ? KidsActivity.class : ImagesActivity.class);
        if (file != null) screen.putExtra(ImagesActivity.IMAGE, file);
        PendingIntent open = PendingIntent.getActivities(this, number(slot), new Intent[]{home, screen},
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = new Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_sparkle)
                .setColor(getColor(R.color.accent)).setAutoCancel(true).setContentIntent(open)
                .setContentTitle(c.getString(file == null ? kids ? R.string.kids_failed_short : R.string.notify_failed
                        : kids ? R.string.kids_ready : R.string.notify_ready))
                .setContentText(c.getString(file == null ? R.string.notify_retry : R.string.notify_open));
        Bitmap picture = file == null ? null : new Gallery(this, kids ? Gallery.KIDS : Gallery.NORMAL).thumbnail(file);
        if (picture != null) b.setLargeIcon(picture).setStyle(new Notification.BigPictureStyle().bigPicture(picture).bigLargeIcon((Bitmap) null));
        manager.notify(number(slot), b.build());
    }
}
