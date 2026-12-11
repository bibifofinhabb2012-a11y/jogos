package br.lancador.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.MediaPlayer;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * 2.13: sons curtos que a assistente (Ágata) faz em certos momentos — abrir o painel, começar e parar de ouvir,
 * resposta pronta, chegou um resumo, deu certo, deu errado, aviso, urgente.
 *
 * Três fontes, escolhidas pela pessoa:
 *  - "gerados pelo app": sintetizados aqui mesmo (tons suaves e estalos, no espírito do baralho do Ânima). Funciona
 *    sem internet e sem baixar nada.
 *  - "Freesound": toca de assets/sons-agata/&lt;evento&gt;.ogg, quando houver; se faltar, cai nos gerados.
 *  - importar um som: a pessoa escolhe um arquivo de áudio do celular para um evento (vale para qualquer fonte).
 *
 * Tudo é acessível: cada evento liga/desliga por conta própria, dá para ouvir (testar) e trocar. Os sons usam
 * USAGE_ASSISTANCE_SONIFICATION, então o Android os abaixa de leve junto do leitor de tela.
 */
public class Sons {

    static final String[] EVENTOS = {
            "abrir", "ouvir_inicio", "ouvir_fim", "pensando", "resposta", "resumo", "sucesso", "erro", "aviso", "urgente"
    };
    static final String[] NOMES = {
            "Abrir a assistente", "Começar a ouvir você", "Parar de ouvir", "Pensando",
            "Resposta pronta", "Chegou um resumo", "Deu certo", "Deu errado", "Aviso", "Urgente"
    };
    static final String[] DESC = {
            "quando o painel dela abre", "quando ela começa a escutar", "quando ela para de escutar",
            "enquanto ela pensa na resposta", "quando a resposta fica pronta", "quando ela tem um resumo do que chegou",
            "quando uma ação dá certo", "quando algo dá errado", "num aviso comum", "em algo urgente, como um golpe"
    };
    // quais já vêm ligados (os discretos e úteis; "pensando" e "aviso" ficam desligados para não cansar)
    private static final boolean[] PADRAO = {true, true, true, false, true, true, true, true, false, true};

    static final String[] NOMES_PACOTE = {"Sons gerados pelo app", "Sons do Freesound (quando houver)"};

    static final String[] NOMES_VOLUME = {"Baixo", "Médio", "Alto", "Bem alto"};
    static final int[] VALS_VOLUME = {35, 60, 80, 100};

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("sons-agata", 0); }

    static boolean ligado(Context c) { return prefs(c).getBoolean("ligado", true); }
    static int pacote(Context c) { return prefs(c).getInt("pacote", 0); }
    static int volume(Context c) { return prefs(c).getInt("volume", 60); }

    static int idxVolume(Context c) {
        int v = volume(c), melhor = 0, dist = Integer.MAX_VALUE;
        for (int k = 0; k < VALS_VOLUME.length; k++) { int d = Math.abs(VALS_VOLUME[k] - v); if (d < dist) { dist = d; melhor = k; } }
        return melhor;
    }

    static int indice(String ev) {
        for (int k = 0; k < EVENTOS.length; k++) if (EVENTOS[k].equals(ev)) return k;
        return -1;
    }
    static String nomeDe(String ev) { int k = indice(ev); return k < 0 ? ev : NOMES[k]; }

    static boolean evOn(Context c, String ev) {
        int k = indice(ev);
        return prefs(c).getBoolean("ev_" + ev, k >= 0 && PADRAO[k]);
    }
    static void evLigar(Context c, String ev, boolean v) { prefs(c).edit().putBoolean("ev_" + ev, v).apply(); }

    // ---------------------------------------------------------------- Importar um som

    private static File arquivoDe(Context c, String ev) {
        File dir = new File(c.getFilesDir(), "sons-agata");
        return new File(dir, ev + ".snd");
    }
    static boolean temImport(Context c, String ev) { File f = arquivoDe(c, ev); return f.exists() && f.length() > 0; }

    static boolean importar(Context c, String ev, Uri u) {
        try {
            File f = arquivoDe(c, ev);
            if (f.getParentFile() != null) f.getParentFile().mkdirs();
            InputStream in = c.getContentResolver().openInputStream(u);
            OutputStream out = new FileOutputStream(f);
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) out.write(b, 0, n);
            in.close();
            out.close();
            return true;
        } catch (Exception e) { return false; }
    }
    static void limparImport(Context c, String ev) { File f = arquivoDe(c, ev); if (f.exists()) f.delete(); }

    private static boolean temAsset(Context c, String ev) {
        try { AssetFileDescriptor a = c.getAssets().openFd("sons-agata/" + ev + ".ogg"); a.close(); return true; }
        catch (Exception e) { return false; }
    }

    // ---------------------------------------------------------------- Tocar

    /** Dispara o som do evento, respeitando o liga/desliga geral e o do evento. */
    static void tocar(Context c, String ev) {
        if (c == null || !ligado(c) || !evOn(c, ev)) return;
        play(c, ev);
    }

    /** Toca o som mesmo que o evento esteja desligado (para o botão "Ouvir" nos ajustes). */
    static void preview(Context c, String ev) { if (c != null) play(c, ev); }

    private static void play(Context c, String ev) {
        int vol = volume(c);
        if (vol <= 0) return;
        float volF = vol / 100f;
        if (temImport(c, ev)) { tocarArquivo(c, ev, volF); return; }
        if (pacote(c) == 1 && temAsset(c, ev)) { tocarAsset(c, ev, volF); return; }
        tocarPcm(ev + "@" + vol, gerar(ev, 0.9 * volF));
    }

    private static final AudioAttributes ATTR = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();

    private static final Map<String, AudioTrack> CACHE = new HashMap<>();

    private static void tocarPcm(String chave, short[] pcm) {
        if (pcm == null || pcm.length == 0) return;
        try {
            AudioTrack t;
            synchronized (CACHE) {
                t = CACHE.get(chave);
                if (t == null) {
                    t = new AudioTrack.Builder()
                            .setAudioAttributes(ATTR)
                            .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                    .setSampleRate(TAXA).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.length * 2).build();
                    t.write(pcm, 0, pcm.length);
                    CACHE.put(chave, t);
                }
            }
            if (t.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) t.stop();
            t.reloadStaticData();
            t.play();
        } catch (Exception e) { /* sem som */ }
    }

    private static void tocarArquivo(Context c, String ev, float vol) {
        try {
            MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(ATTR);
            mp.setDataSource(arquivoDe(c, ev).getAbsolutePath());
            mp.setVolume(vol, vol);
            mp.setOnCompletionListener(MediaPlayer::release);
            mp.setOnErrorListener((m, a, b) -> { m.release(); return true; });
            mp.prepare();
            mp.start();
        } catch (Exception e) { tocarPcm(ev + "@g" + (int) (vol * 100), gerar(ev, 0.9 * vol)); }
    }

    private static void tocarAsset(Context c, String ev, float vol) {
        try {
            AssetFileDescriptor afd = c.getAssets().openFd("sons-agata/" + ev + ".ogg");
            MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(ATTR);
            mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            afd.close();
            mp.setVolume(vol, vol);
            mp.setOnCompletionListener(MediaPlayer::release);
            mp.setOnErrorListener((m, a, b) -> { m.release(); return true; });
            mp.prepare();
            mp.start();
        } catch (Exception e) { tocarPcm(ev + "@g" + (int) (vol * 100), gerar(ev, 0.9 * vol)); }
    }

    // ---------------------------------------------------------------- Sons gerados pelo app

    private static final int TAXA = 22050;

    // uma "nota": tipo 0 = tom (seno), tipo 1 = estalo (ruído curtinho, como as cartas do Ânima)
    private static double[] nota(int tipo, double ini, double freq, double dur, double amp) { return new double[]{tipo, ini, freq, dur, amp}; }
    private static double[] tom(double ini, double freq, double dur, double amp) { return nota(0, ini, freq, dur, amp); }
    private static double[] estalo(double ini, double dur, double amp) { return nota(1, ini, 0, dur, amp); }

    private static short[] render(double volF, double[]... ns) {
        double fim = 0;
        for (double[] n : ns) fim = Math.max(fim, n[1] + n[3]);
        int total = (int) (TAXA * (fim + 0.03)) + 1;
        double[] buf = new double[total];
        Random rnd = new Random(20250211L);
        for (double[] n : ns) {
            int s = (int) (n[1] * TAXA), len = (int) (n[3] * TAXA);
            double a = n[4] * volF;
            if ((int) n[0] == 0) {
                double atk = TAXA * 0.004;
                for (int k = 0; k < len && s + k < total; k++) {
                    double env = Math.min(1.0, Math.min(k, len - k) / atk);
                    buf[s + k] += Math.sin(2 * Math.PI * n[2] * k / TAXA) * a * env;
                }
            } else {
                double prev = 0;
                for (int k = 0; k < len && s + k < total; k++) {
                    double env = Math.exp(-k / (TAXA * 0.006));
                    double r = rnd.nextDouble() * 2 - 1;
                    double hp = r - prev; prev = r; // realça os agudos: vira um estalo seco
                    buf[s + k] += hp * a * env;
                }
            }
        }
        short[] pcm = new short[total];
        for (int k = 0; k < total; k++) {
            double x = buf[k];
            if (x > 1) x = 1;
            if (x < -1) x = -1;
            pcm[k] = (short) (x * 30000);
        }
        return pcm;
    }

    private static short[] gerar(String ev, double v) {
        switch (ev) {
            case "abrir":
                return render(v, tom(0, 523.25, 0.13, 0.24), tom(0.09, 783.99, 0.17, 0.24));
            case "ouvir_inicio":
                return render(v, tom(0, 620, 0.05, 0.24), tom(0.05, 740, 0.08, 0.24));
            case "ouvir_fim":
                return render(v, tom(0, 740, 0.05, 0.22), tom(0.05, 600, 0.09, 0.22));
            case "pensando":
                return render(v, tom(0, 330, 0.05, 0.16), tom(0.13, 330, 0.05, 0.16));
            case "resposta":
                return render(v, tom(0, 659.25, 0.07, 0.24), tom(0.07, 880, 0.12, 0.24));
            case "resumo":
                return render(v, tom(0, 880, 0.10, 0.24), tom(0, 1318.5, 0.22, 0.10));
            case "sucesso":
                return render(v, tom(0, 523.25, 0.07, 0.22), tom(0.07, 659.25, 0.07, 0.22),
                        tom(0.14, 783.99, 0.07, 0.22), tom(0.21, 1046.5, 0.17, 0.22));
            case "erro":
                return render(v, tom(0, 208, 0.09, 0.26), tom(0.10, 174.6, 0.17, 0.26));
            case "aviso":
                return render(v, estalo(0, 0.035, 0.9), estalo(0.075, 0.035, 0.9));
            case "urgente":
                return render(v, tom(0, 1046.5, 0.08, 0.26), tom(0.10, 1318.5, 0.08, 0.26),
                        tom(0.24, 1046.5, 0.08, 0.26), tom(0.34, 1318.5, 0.13, 0.26));
            default:
                return render(v, tom(0, 660, 0.08, 0.24));
        }
    }
}
