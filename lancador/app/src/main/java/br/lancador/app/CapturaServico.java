package br.lancador.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.WindowManager;

import java.nio.ByteBuffer;

/**
 * Tira uma foto da tela, uma vez, e para. O Android exige um serviço em primeiro plano do tipo "mediaProjection"
 * para capturar a tela; ele vive só o tempo da foto (cerca de 1 segundo) e some com a notificação.
 */
public class CapturaServico extends Service {
    interface AoCapturar { void pronto(Bitmap img, String erro); }
    static volatile AoCapturar aoCapturar;

    private final Handler h = new Handler(Looper.getMainLooper());
    private MediaProjection projecao;
    private VirtualDisplay vd;
    private ImageReader leitor;
    private boolean feito = false;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel("captura", "Descrever a tela", NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, "captura").setSmallIcon(android.R.drawable.ic_menu_view)
                .setContentTitle("Lendo a tela para a IA").build();
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(9, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            else startForeground(9, n);
        } catch (Exception e) { terminar(null, "O Android não deixou capturar a tela: " + e.getMessage()); return START_NOT_STICKY; }

        Intent dados = i == null ? null : (Build.VERSION.SDK_INT >= 33 ? i.getParcelableExtra("dados", Intent.class) : i.getParcelableExtra("dados"));
        int resultado = i == null ? 0 : i.getIntExtra("resultado", 0);
        if (dados == null) { terminar(null, "Faltou a permissão de capturar a tela."); return START_NOT_STICKY; }
        try {
            MediaProjectionManager mp = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            projecao = mp.getMediaProjection(resultado, dados);
            if (projecao == null) { terminar(null, "Faltou a permissão de capturar a tela."); return START_NOT_STICKY; }
            projecao.registerCallback(new MediaProjection.Callback() {
                @Override public void onStop() { if (!feito) terminar(null, "A captura foi interrompida."); }
            }, h);
            DisplayMetrics dm = new DisplayMetrics();
            ((WindowManager) getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(dm);
            // metade da resolução basta para a IA ler (e gasta menos)
            int w = dm.widthPixels / 2, hh = dm.heightPixels / 2;
            leitor = ImageReader.newInstance(w, hh, PixelFormat.RGBA_8888, 2);
            vd = projecao.createVirtualDisplay("descrever-tela", w, hh, dm.densityDpi / 2,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, leitor.getSurface(), null, h);
            // espera a janela de permissão sumir antes da foto
            h.postDelayed(this::fotografar, 900);
            h.postDelayed(() -> { if (!feito) terminar(null, "A tela não mandou imagem."); }, 6000);
        } catch (Exception e) {
            terminar(null, "Não consegui capturar a tela: " + e.getMessage());
        }
        return START_NOT_STICKY;
    }

    private void fotografar() {
        if (feito) return;
        Image img = null;
        try { img = leitor.acquireLatestImage(); } catch (Exception e) { /* tenta de novo */ }
        if (img == null) { h.postDelayed(this::fotografar, 300); return; }
        try {
            Image.Plane p = img.getPlanes()[0];
            ByteBuffer buf = p.getBuffer();
            int ps = p.getPixelStride(), rs = p.getRowStride(), w = img.getWidth(), hh = img.getHeight();
            Bitmap larga = Bitmap.createBitmap(rs / ps, hh, Bitmap.Config.ARGB_8888);
            larga.copyPixelsFromBuffer(buf);
            Bitmap b = Bitmap.createBitmap(larga, 0, 0, w, hh);
            terminar(b, null);
        } catch (Exception e) {
            terminar(null, "Não consegui ler a imagem da tela: " + e.getMessage());
        } finally {
            img.close();
        }
    }

    private void terminar(Bitmap b, String erro) {
        if (feito) return;
        feito = true;
        try { if (vd != null) vd.release(); } catch (Exception e) { /* nada */ }
        try { if (projecao != null) projecao.stop(); } catch (Exception e) { /* nada */ }
        try { if (leitor != null) leitor.close(); } catch (Exception e) { /* nada */ }
        AoCapturar a = aoCapturar;
        aoCapturar = null;
        if (a != null) a.pronto(b, erro);
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }
}
