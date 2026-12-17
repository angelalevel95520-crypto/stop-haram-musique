package app.stopharammusique;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioPlaybackCaptureConfiguration;
import android.media.AudioRecord;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/** Écoute le son du téléphone (dans le téléphone seulement), détecte la musique et coupe le son. */
public class ProtectService extends Service {
    static final String CH_RUN = "run";
    static final String CH_ALERT = "alert";
    static final int ID_RUN = 1;
    static final int ID_ALERT = 2;

    static volatile boolean running = false;
    static volatile boolean muted = false;
    static volatile float lastMusic = 0f;
    static volatile float lastSpeech = 0f;
    static volatile String error = "";

    private MediaProjection proj;
    private AudioRecord rec;
    private Thread worker;
    private volatile boolean stop = false;
    private MusicDetector det;
    private AudioManager am;
    private boolean weMuted = false;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    static void makeChannels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel run = new NotificationChannel(CH_RUN, "Protection active", NotificationManager.IMPORTANCE_LOW);
        run.setShowBadge(false);
        nm.createNotificationChannel(run);
        NotificationChannel al = new NotificationChannel(CH_ALERT, "Protection arrêtée", NotificationManager.IMPORTANCE_HIGH);
        nm.createNotificationChannel(al);
    }

    private PendingIntent openApp() {
        Intent i = new Intent(this, MainActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        makeChannels(this);
        Notification n = new Notification.Builder(this, CH_RUN)
                .setSmallIcon(android.R.drawable.ic_lock_silent_mode)
                .setContentTitle("Stop Haram Musique")
                .setContentText("Protection active : la musique est coupée.")
                .setContentIntent(openApp())
                .setOngoing(true)
                .build();
        startForeground(ID_RUN, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);

        if (intent == null || !intent.hasExtra("rc")) {
            // Redémarrage sans autorisation : on ne peut pas écouter.
            stopSelf();
            return START_NOT_STICKY;
        }
        if (running) return START_NOT_STICKY;

        try {
            int rc = intent.getIntExtra("rc", 0);
            @SuppressWarnings("deprecation")
            Intent data = intent.getParcelableExtra("data");
            MediaProjectionManager mpm = getSystemService(MediaProjectionManager.class);
            proj = mpm.getMediaProjection(rc, data);
            proj.registerCallback(new MediaProjection.Callback() {
                @Override
                public void onStop() {
                    stopSelf();
                }
            }, new Handler(Looper.getMainLooper()));
            am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            det = new MusicDetector(this);

            AudioPlaybackCaptureConfiguration cfg = new AudioPlaybackCaptureConfiguration.Builder(proj)
                    .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                    .addMatchingUsage(AudioAttributes.USAGE_GAME)
                    .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                    .build();
            int rate = 48000;
            AudioFormat fmt = new AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(rate)
                    .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                    .build();
            int min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            rec = new AudioRecord.Builder()
                    .setAudioFormat(fmt)
                    .setBufferSizeInBytes(Math.max(min, rate * 2))
                    .setAudioPlaybackCaptureConfig(cfg)
                    .build();
            if (rec.getState() != AudioRecord.STATE_INITIALIZED) {
                throw new IllegalStateException("Le téléphone refuse l'écoute du son.");
            }
            rec.startRecording();
            error = "";
            running = true;
            stop = false;
            worker = new Thread(this::loop, "shm-audio");
            worker.start();
        } catch (Throwable t) {
            error = "Erreur : " + t.getClass().getSimpleName() + " " + String.valueOf(t.getMessage());
            running = false;
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private void setMute(boolean on) {
        try {
            if (on) {
                if (!am.isStreamMute(AudioManager.STREAM_MUSIC)) {
                    am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0);
                }
                weMuted = true;
            } else if (weMuted) {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0);
                weMuted = false;
            }
        } catch (Throwable ignored) {
        }
        muted = on;
    }

    private void loop() {
        final int win = MusicDetector.WIN;
        final float[] ring = new float[win];
        final float[] ordered = new float[win];
        int pos = 0, filled = 0, since = 0, acc = 0, cnt = 0;
        short[] buf = new short[2400];
        int musicHits = 0, calmHits = 0, silentHits = 0;
        boolean musicState = false;

        while (!stop) {
            int n = rec.read(buf, 0, buf.length);
            if (n <= 0) {
                try { Thread.sleep(50); } catch (InterruptedException e) { break; }
                continue;
            }
            for (int i = 0; i < n; i++) {
                acc += buf[i];
                if (++cnt == 3) {
                    ring[pos] = acc / (3f * 32768f);
                    pos = (pos + 1) % win;
                    if (filled < win) filled++;
                    since++;
                    acc = 0;
                    cnt = 0;
                }
            }
            if (since < 2000 || filled < win) continue;
            since = 0;

            double sq = 0;
            for (int i = 0; i < win; i++) {
                float v = ring[(pos + i) % win];
                ordered[i] = v;
                sq += v * v;
            }
            double rms = Math.sqrt(sq / win);

            Context c = this;
            int sens = Store.sensitivity(c);
            float[] thrs = {0.5f, 0.35f, 0.25f, 0.15f, 0.10f};
            float thr = thrs[Math.max(1, Math.min(5, sens)) - 1];
            int mode = Store.mode(c);

            float music = 0f, speech = 0f;
            boolean silent = rms < 0.0015;
            if (!silent) {
                try {
                    det.run(ordered);
                    music = det.music;
                    speech = det.speech;
                } catch (Throwable t) {
                    error = "Erreur du détecteur : " + t.getClass().getSimpleName();
                }
            }
            lastMusic = music;
            lastSpeech = speech;

            if (silent) {
                silentHits++;
                musicHits = 0;
                if (musicState && silentHits >= 12) {
                    musicState = false;
                    setMute(false);
                }
                continue;
            }
            silentHits = 0;

            boolean isMusic = music > thr && (mode == 0 || speech < 0.5f);
            if (!musicState) {
                if (isMusic) {
                    musicHits++;
                    if (musicHits >= 1) {
                        musicState = true;
                        calmHits = 0;
                        setMute(true);
                    }
                } else {
                    musicHits = 0;
                }
            } else {
                boolean calm = !(music > thr * 0.5f && (mode == 0 || speech < 0.5f));
                if (calm) {
                    calmHits++;
                    if (calmHits >= 12) {
                        musicState = false;
                        musicHits = 0;
                        setMute(false);
                    }
                } else {
                    calmHits = 0;
                    // Si quelqu'un remet le son avec les touches de volume, on recoupe.
                    try {
                        if (!am.isStreamMute(AudioManager.STREAM_MUSIC)) setMute(true);
                    } catch (Throwable ignored) { }
                }
            }
        }
    }

    @Override
    public void onDestroy() {
        stop = true;
        try { if (worker != null) worker.join(1500); } catch (InterruptedException ignored) { }
        try { if (rec != null) { rec.stop(); rec.release(); } } catch (Throwable ignored) { }
        setMute(false);
        try { if (proj != null) proj.stop(); } catch (Throwable ignored) { }
        if (det != null) det.close();
        boolean was = running;
        running = false;
        muted = false;
        if (was && Store.wantOn(this)) {
            notifyStopped(this);
        }
        super.onDestroy();
    }

    /** « La protection s'est arrêtée, touche pour la réactiver ». */
    static void notifyStopped(Context c) {
        makeChannels(c);
        Intent i = new Intent(c, MainActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, 1, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = new Notification.Builder(c, CH_ALERT)
                .setSmallIcon(android.R.drawable.ic_lock_silent_mode)
                .setContentTitle("La protection est arrêtée")
                .setContentText("Touche ici pour la remettre en marche.")
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build();
        c.getSystemService(NotificationManager.class).notify(ID_ALERT, n);
    }
}
