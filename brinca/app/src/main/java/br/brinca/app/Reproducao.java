package br.brinca.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

/**
 * Mantém o som tocando com a tela apagada e dá os controles na tela de bloqueio e na notificação.
 * O som em si vem da página (MainActivity); este serviço só segura o app vivo e repassa os botões.
 */
public class Reproducao extends Service {
    static final String CANAL = "reproducao";
    static final int ID = 7;
    static volatile boolean ativo = false;
    private static boolean tocando = false;
    private static String titulo = "";
    private static long posMs = 0, durMs = 0;
    private static Reproducao ref;

    private MediaSession sessao;
    private PowerManager.WakeLock lock;
    private WifiManager.WifiLock wifi;
    /** Fone saiu ou o Bluetooth desligou: pausa na hora, para o som não sair no alto-falante. */
    private final android.content.BroadcastReceiver aoSairFone = new android.content.BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { Reg.a("fone desconectado: pausando"); MainActivity.comando("pausar"); }
    };

    static void iniciar(Context c) {
        Intent i = new Intent(c, Reproducao.class);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
    }
    static void parar(Context c) { c.stopService(new Intent(c, Reproducao.class)); }
    static void atualizar(boolean toc, String tit, long pos, long dur) {
        tocando = toc; titulo = tit; posMs = pos; durMs = dur;
        if (ref != null) ref.publicar();
    }

    @Override public void onCreate() {
        super.onCreate();
        ref = this; ativo = true;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(new NotificationChannel(CANAL, "Reprodução", NotificationManager.IMPORTANCE_LOW));
        sessao = new MediaSession(this, "Brinca");
        sessao.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { MainActivity.comando("tocar"); }
            @Override public void onPause() { MainActivity.comando("pausar"); }
            @Override public void onSkipToNext() { MainActivity.comando("proximo"); }
            @Override public void onSkipToPrevious() { MainActivity.comando("anterior"); }
            @Override public void onFastForward() { MainActivity.comando("avancar"); }
            @Override public void onRewind() { MainActivity.comando("voltar"); }
            @Override public void onSeekTo(long p) { MainActivity.comandoPos(p / 1000.0); }
            @Override public void onStop() { MainActivity.comando("pausar"); }
        });
        sessao.setActive(true);
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        lock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "brinca:som");
        lock.setReferenceCounted(false);
        lock.acquire(4 * 3600 * 1000L);
        WifiManager wm = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
        wifi = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "brinca:wifi");
        wifi.setReferenceCounted(false);
        wifi.acquire();
        registerReceiver(aoSairFone, new android.content.IntentFilter(android.media.AudioManager.ACTION_AUDIO_BECOMING_NOISY));
        startForeground(ID, montar(), Build.VERSION.SDK_INT >= 29 ? android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK : 0);
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && i.getAction() != null) MainActivity.comando(i.getAction());
        return START_NOT_STICKY;
    }

    private PendingIntent botao(String acao) {
        Intent i = new Intent(this, Reproducao.class).setAction(acao);
        return PendingIntent.getService(this, acao.hashCode(), i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private Notification.Action acao(int icone, String rotulo, String acao) {
        return new Notification.Action.Builder(Icon.createWithResource(this, icone), rotulo, botao(acao)).build();
    }

    private Notification montar() {
        Intent abrir = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        PendingIntent pi = PendingIntent.getActivity(this, 0, abrir, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        boolean neutra = Dados.notifNeutra(this);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CANAL) : new Notification.Builder(this);
        b.setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(neutra || titulo.isEmpty() ? "Brinca" : titulo)
                .setContentText(tocando ? "Tocando" : "Em pausa")
                .setContentIntent(pi)
                .setOngoing(true)
                .setVisibility(neutra ? Notification.VISIBILITY_PRIVATE : Notification.VISIBILITY_PUBLIC)
                .addAction(acao(android.R.drawable.ic_media_previous, "Anterior", "anterior"))
                .addAction(acao(android.R.drawable.ic_media_rew, "Voltar 10 segundos", "voltar"))
                .addAction(acao(tocando ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play, tocando ? "Pausar" : "Tocar", tocando ? "pausar" : "tocar"))
                .addAction(acao(android.R.drawable.ic_media_ff, "Avançar 10 segundos", "avancar"))
                .addAction(acao(android.R.drawable.ic_media_next, "Próximo", "proximo"))
                .setStyle(new Notification.MediaStyle().setMediaSession(sessao.getSessionToken()).setShowActionsInCompactView(1, 2, 3));
        if (neutra) b.setPublicVersion(new Notification.Builder(this, CANAL).setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("Brinca").build());
        return b.build();
    }

    private void publicar() {
        try {
            long acoes = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SKIP_TO_NEXT
                    | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_FAST_FORWARD | PlaybackState.ACTION_REWIND | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_STOP;
            sessao.setPlaybackState(new PlaybackState.Builder().setActions(acoes)
                    .setState(tocando ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, posMs, tocando ? 1f : 0f).build());
            sessao.setMetadata(new android.media.MediaMetadata.Builder()
                    .putString(android.media.MediaMetadata.METADATA_KEY_TITLE, Dados.notifNeutra(this) ? "Brinca" : titulo)
                    .putLong(android.media.MediaMetadata.METADATA_KEY_DURATION, durMs).build());
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(ID, montar());
        } catch (Exception e) { Reg.a("notificação: " + e); }
    }

    @Override public void onDestroy() {
        ativo = false; ref = null;
        try { unregisterReceiver(aoSairFone); } catch (Exception e) { /* nada */ }
        if (sessao != null) { sessao.setActive(false); sessao.release(); }
        if (lock != null && lock.isHeld()) lock.release();
        if (wifi != null && wifi.isHeld()) wifi.release();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
