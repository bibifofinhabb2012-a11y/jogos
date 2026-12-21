package br.cenafalada.app;

import android.app.ActivityManager;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.net.Uri;
import android.os.Build;
import android.os.StatFs;

import org.json.JSONObject;

import androidx.media3.common.PlaybackException;

/** Texto de diagnóstico para o relatório que a pessoa cola na conversa (4.3). Só lê, não muda nada. */
final class Diagnostico {
    private Diagnostico() {}

    /** Aparelho, memória, espaço e decodificadores de vídeo e áudio. */
    static String aparelho(MainActivity tela) {
        StringBuilder s = new StringBuilder();
        s.append("Aparelho: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(", Android ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        try {
            ActivityManager am = (ActivityManager) tela.getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            s.append("Memória livre: ").append(mi.availMem / 1048576).append(" MB de ").append(mi.totalMem / 1048576).append(" MB")
                    .append(mi.lowMemory ? " (pouca memória)" : "").append("; limite do app: ").append(am.getMemoryClass()).append(" MB\n");
        } catch (Throwable e) { s.append("Memória: não consegui ler\n"); }
        try {
            StatFs fs = new StatFs(tela.getFilesDir().getAbsolutePath());
            s.append("Espaço livre para o app: ").append(fs.getAvailableBytes() / 1048576).append(" MB\n");
        } catch (Throwable e) { s.append("Espaço livre: não consegui ler\n"); }
        s.append("Decodificadores H.264:").append(decodificadores("video/avc")).append('\n');
        s.append("Decodificadores H.265:").append(decodificadores("video/hevc")).append('\n');
        s.append("Decodificadores AAC:").append(decodificadores("audio/mp4a-latm")).append('\n');
        return s.toString();
    }

    private static String decodificadores(String tipo) {
        StringBuilder s = new StringBuilder();
        try {
            for (MediaCodecInfo ci : new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) {
                if (ci.isEncoder()) continue;
                for (String t : ci.getSupportedTypes()) {
                    if (!t.equalsIgnoreCase(tipo)) continue;
                    MediaCodecInfo.CodecCapabilities cap = ci.getCapabilitiesForType(t);
                    s.append("\n  ").append(ci.getName());
                    MediaCodecInfo.VideoCapabilities v = cap.getVideoCapabilities();
                    if (v != null) s.append(", até ").append(v.getSupportedWidths().getUpper()).append('x').append(v.getSupportedHeights().getUpper());
                    if (Build.VERSION.SDK_INT >= 23) s.append(", instâncias ao mesmo tempo: ").append(cap.getMaxSupportedInstances());
                }
            }
        } catch (Throwable e) { s.append(" erro ao listar: ").append(e.getClass().getSimpleName()); }
        return s.length() == 0 ? " nenhum" : s.toString();
    }

    /** Uma linha sobre um arquivo do projeto: se abre, tamanho, duração e formato. */
    static String arquivo(MainActivity tela, String uri) {
        if (uri == null || uri.isEmpty()) return "sem endereço";
        try {
            Uri u = Midia.uri(uri);
            long tam = -1;
            try (AssetFileDescriptor fd = tela.getContentResolver().openAssetFileDescriptor(u, "r")) {
                if (fd == null) return "não abre (sem acesso ao arquivo)";
                tam = fd.getLength();
            }
            JSONObject i = Midia.info(tela, u);
            return "abre, " + (tam >= 0 ? (tam / 1024) + " KB, " : "") + i.optLong("duracao") + " ms, "
                    + (i.optBoolean("temVideo") ? i.optInt("largura") + "x" + i.optInt("altura") : "sem imagem")
                    + (i.optBoolean("temAudio") ? ", com áudio" : ", sem áudio");
        } catch (Throwable e) { return "falhou: " + e.getClass().getSimpleName() + ": " + e.getMessage(); }
    }

    /** Erro do player com o nome do código e as causas, para a página explicar em palavras e guardar o detalhe. */
    static String erro(Throwable e) {
        StringBuilder s = new StringBuilder();
        if (e instanceof PlaybackException) {
            PlaybackException p = (PlaybackException) e;
            s.append(p.getErrorCodeName()).append(" (").append(p.errorCode).append(')');
        }
        Throwable c = e;
        for (int n = 0; c != null && n < 6; n++) {
            s.append(" | ").append(c.getClass().getSimpleName()).append(": ").append(c.getMessage());
            c = c.getCause() == c ? null : c.getCause();
        }
        return s.toString();
    }
}
