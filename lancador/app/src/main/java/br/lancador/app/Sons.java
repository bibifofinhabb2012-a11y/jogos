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
 *  - "Freesound": gravações reais (Creative Commons) em assets/sons-agata/. Seguem o caráter/avatar:
 *    tenta assets/sons-agata/&lt;caráter&gt;/&lt;evento&gt;.ogg (gato, cachorro, coruja, passaro, sino), depois
 *    assets/sons-agata/&lt;evento&gt;.ogg (geral); se faltar (p.ex. caráter "voz"), cai nos gerados.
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

    static final String[] NOMES_PACOTE = {"Sons gerados pelo app", "Gravações reais do Freesound (seguem o avatar)"};

    static final String[] NOMES_VOLUME = {"Baixo", "Médio", "Alto", "Bem alto"};
    static final int[] VALS_VOLUME = {35, 60, 80, 100};

    // 2.17: o "caráter" dos sons gerados — a vozinha/bichinho que a Ágata faz. "auto" segue o avatar.
    static final String[] CARACTERES = {"auto", "voz", "gato", "cachorro", "coruja", "passaro", "suave", "sino"};
    static final String[] CARACTER_NOMES = {
            "Automático (combina com o avatar)", "Vozinha (iéé)", "Gatinho (miados)", "Cachorrinho",
            "Coruja", "Passarinho", "Toninhos suaves", "Sininhos"
    };
    static final String[] CARACTER_DESC = {
            "segue o avatar: gato mia, coruja pia, pessoa faz vozinha",
            "vozinhas curtas e alegres, no espírito de desenho",
            "miados e ronronado", "latidos e ganidos fofos", "pios macios",
            "trinados agudos", "tons limpos e suaves (como era antes)", "badaladas de sino"
    };

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("sons-agata", 0); }

    static boolean ligado(Context c) { return prefs(c).getBoolean("ligado", true); }
    static int pacote(Context c) { return prefs(c).getInt("pacote", 0); }
    static int volume(Context c) { return prefs(c).getInt("volume", 60); }

    /** O caráter escolhido; se "auto", deduz do avatar da Ágata. */
    static String caracter(Context c) {
        String s = prefs(c).getString("caracter", "auto");
        if (!"auto".equals(s)) return s;
        return doAvatar(c);
    }
    static int idxCaracter(Context c) {
        String s = prefs(c).getString("caracter", "auto");
        for (int k = 0; k < CARACTERES.length; k++) if (CARACTERES[k].equals(s)) return k;
        return 0;
    }
    /** Nome amigável do caráter que está tocando agora (resolve o "auto"). */
    static String caracterNomeAtual(Context c) {
        String s = caracter(c);
        for (int k = 1; k < CARACTERES.length; k++) if (CARACTERES[k].equals(s)) return CARACTER_NOMES[k];
        return CARACTER_NOMES[1];
    }
    private static String doAvatar(Context c) {
        try {
            if (Avatar.temFoto(c)) return "voz";
            int t = Avatar.tipo(c);
            if (t == 1) return "gato";              // garota-gato
            if (t == 2) return Avatar.somDoBicho(c); // bichinho: depende do animal
            return "voz";                            // pessoa
        } catch (Throwable e) { return "voz"; }
    }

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

    private static boolean existeAsset(Context c, String caminho) {
        try { AssetFileDescriptor a = c.getAssets().openFd(caminho); a.close(); return true; }
        catch (Exception e) { return false; }
    }

    /** Caminho do .ogg do pacote Freesound para este evento, seguindo o caráter (e o avatar),
     *  com reserva no conjunto geral; null quando não há gravação real (cai nos gerados). */
    private static String assetDe(Context c, String ev) {
        String car = caracter(c);
        String porCar = "sons-agata/" + car + "/" + ev + ".ogg";
        if (existeAsset(c, porCar)) return porCar;
        String geral = "sons-agata/" + ev + ".ogg";
        if (existeAsset(c, geral)) return geral;
        return null;
    }

    private static boolean temAsset(Context c, String ev) { return assetDe(c, ev) != null; }

    /** Créditos dos sons reais do pacote Freesound (autor e licença), lidos do asset. */
    static String creditos(Context c) {
        try {
            InputStream in = c.getAssets().open("sons-agata/CREDITOS.txt");
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[4096]; int n;
            while ((n = in.read(b)) > 0) bo.write(b, 0, n);
            in.close();
            return new String(bo.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) { return "Sons do Freesound (freesound.org), em licença Creative Commons."; }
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
        String car = caracter(c);
        if (pacote(c) == 1 && temAsset(c, ev)) { tocarAsset(c, ev, volF); return; }
        tocarPcm(ev + "@" + car + "@" + vol, gerar(car, ev, 0.9 * volF));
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
        } catch (Exception e) { String car = caracter(c); tocarPcm(ev + "@" + car + "@g" + (int) (vol * 100), gerar(car, ev, 0.9 * vol)); }
    }

    private static void tocarAsset(Context c, String ev, float vol) {
        try {
            String caminho = assetDe(c, ev);
            if (caminho == null) { String car = caracter(c); tocarPcm(ev + "@" + car + "@g" + (int) (vol * 100), gerar(car, ev, 0.9 * vol)); return; }
            AssetFileDescriptor afd = c.getAssets().openFd(caminho);
            MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(ATTR);
            mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            afd.close();
            mp.setVolume(vol, vol);
            mp.setOnCompletionListener(MediaPlayer::release);
            mp.setOnErrorListener((m, a, b) -> { m.release(); return true; });
            mp.prepare();
            mp.start();
        } catch (Exception e) { String car = caracter(c); tocarPcm(ev + "@" + car + "@g" + (int) (vol * 100), gerar(car, ev, 0.9 * vol)); }
    }

    // ---------------------------------------------------------------- Sons gerados pelo app

    private static final int TAXA = 22050;

    /** Escolhe o gerador pelo caráter (voz, gato, cachorro, coruja, passarinho, suave, sino). */
    private static short[] gerar(String car, String ev, double v) {
        switch (car) {
            case "voz":       return voz(ev, v);
            case "gato":      return gato(ev, v);
            case "cachorro":  return cachorro(ev, v);
            case "coruja":    return coruja(ev, v);
            case "passaro":   return passaro(ev, v);
            case "sino":      return sino(ev, v);
            case "suave": default: return suave(ev, v);
        }
    }

    // ================================================================ Motor de síntese

    // Vogais: formantes F1,F2,F3 (Hz) de uma voz clara e aguda (combina com a Ágata)
    private static final double[] VI = {350, 2500, 3100};  // "i"
    private static final double[] VE = {480, 2000, 2700};  // "é"
    private static final double[] VA = {850, 1350, 2800};  // "a"
    private static final double[] VO = {480, 950, 2600};   // "ó"
    private static final double[] VU = {360, 720, 2500};   // "u"
    private static final double[] VM = {300, 1200, 2400};  // nasal "m/n"

    private static double[] mix(double[] a, double[] b, double p) {
        return new double[]{a[0] + (b[0] - a[0]) * p, a[1] + (b[1] - a[1]) * p, a[2] + (b[2] - a[2]) * p};
    }
    private static double reson(double f, double F, double h) { return (h * h) / ((f - F) * (f - F) + h * h); }

    private static double[] buf(double dur) { return new double[(int) (TAXA * (dur + 0.04)) + 1]; }
    private static short[] fecha(double[] buf) {
        short[] p = new short[buf.length];
        for (int k = 0; k < buf.length; k++) {
            double x = buf[k];
            if (x > 1) x = 1;
            if (x < -1) x = -1;
            p[k] = (short) (x * 30000);
        }
        return p;
    }

    /** Um pedaço de voz "cantada": f0 desliza f0a→f0b, a vogal va→vb, com vibrato leve e envelope macio. */
    private static void seg(double[] buf, double v, double ini, double dur,
                            double f0a, double f0b, double[] va, double[] vb, double amp) {
        int s = (int) (ini * TAXA), len = (int) (dur * TAXA);
        double atk = TAXA * 0.018, rel = TAXA * 0.05;
        for (int k = 0; k < len && s + k >= 0 && s + k < buf.length; k++) {
            double p = k / (double) len;
            double f0 = (f0a + (f0b - f0a) * p) * (1 + 0.012 * Math.sin(2 * Math.PI * 5.5 * k / TAXA));
            double[] F = mix(va, vb, p);
            double env = Math.min(1, Math.min(k / atk, (len - k) / rel));
            double sample = 0, norm = 0;
            int nh = Math.min(48, (int) (TAXA / 2.2 / f0));
            for (int n = 1; n <= nh; n++) {
                double fh = n * f0;
                double g = 1.0 / n;
                double a = g * (reson(fh, F[0], 90) + 0.8 * reson(fh, F[1], 120) + 0.5 * reson(fh, F[2], 150));
                sample += a * Math.sin(2 * Math.PI * fh * k / TAXA);
                norm += g;
            }
            buf[s + k] += (sample / Math.max(0.001, norm)) * amp * env * v * 2.2;
        }
    }

    /** Um apito/trinado: f0 desliza (glissando exponencial), com um harmônico de brilho. Para passarinhos. */
    private static void apito(double[] buf, double v, double ini, double dur, double fa, double fb, double amp) {
        int s = (int) (ini * TAXA), len = (int) (dur * TAXA);
        double atk = TAXA * 0.006, rel = TAXA * 0.02, ph = 0;
        for (int k = 0; k < len && s + k < buf.length; k++) {
            double p = k / (double) len;
            double f = fa * Math.pow(fb / fa, p);
            ph += 2 * Math.PI * f / TAXA;
            double env = Math.min(1, Math.min(k / atk, (len - k) / rel));
            buf[s + k] += (Math.sin(ph) + 0.25 * Math.sin(2 * ph)) * amp * env * v;
        }
    }

    /** Um sopro de ruído filtrado (consoante do latido, respiração da coruja). cf 0..1 = quão grave. */
    private static void sopro(double[] buf, double v, double ini, double dur, double amp, double cf) {
        int s = (int) (ini * TAXA), len = (int) (dur * TAXA);
        Random rnd = new Random(7);
        double lp = 0;
        for (int k = 0; k < len && s + k < buf.length; k++) {
            double env = Math.exp(-k / (TAXA * dur * 0.4));
            double r = rnd.nextDouble() * 2 - 1;
            lp += (r - lp) * cf;
            buf[s + k] += lp * amp * env * v;
        }
    }

    /** Uma badalada de sino: decaimento exponencial com parciais inarmônicas. */
    private static void badalo(double[] buf, double v, double ini, double freq, double dur, double amp) {
        int s = (int) (ini * TAXA), len = (int) (dur * TAXA);
        double[] mult = {1.0, 2.76, 5.40, 8.93}, pes = {1.0, 0.6, 0.35, 0.2};
        for (int k = 0; k < len && s + k < buf.length; k++) {
            double env = Math.exp(-k / (TAXA * dur * 0.28)) * Math.min(1, k / (TAXA * 0.003));
            double x = 0;
            for (int m = 0; m < mult.length; m++) x += pes[m] * Math.sin(2 * Math.PI * freq * mult[m] * k / TAXA);
            buf[s + k] += x / 2.15 * amp * env * v;
        }
    }

    // ---- "miado": mi (nasal→i, subindo) + au (a→u, descendo). Serve de base aos sons do gato.
    private static void miado(double[] buf, double v, double ini, double f0, double dur, double amp) {
        double d1 = dur * 0.32, d2 = dur - d1;
        seg(buf, v, ini, d1, f0 * 0.9, f0 * 1.25, VM, VI, amp);
        seg(buf, v, ini + d1, d2, f0 * 1.25, f0 * 0.68, VA, VU, amp);
    }

    // ================================================================ Caráter: vozinha (iéé)
    private static short[] voz(String ev, double v) {
        switch (ev) {
            case "abrir": { double[] b = buf(0.26); seg(b, v, 0, 0.26, 440, 600, VO, VI, 0.9); return fecha(b); } // "oi!"
            case "ouvir_inicio": { double[] b = buf(0.14); seg(b, v, 0, 0.14, 420, 560, VM, VA, 0.8); return fecha(b); }
            case "ouvir_fim": { double[] b = buf(0.15); seg(b, v, 0, 0.15, 560, 360, VA, VM, 0.7); return fecha(b); }
            case "pensando": { double[] b = buf(0.32); seg(b, v, 0, 0.32, 300, 285, VM, VM, 0.6); return fecha(b); } // "hmm"
            case "resposta": { double[] b = buf(0.26); seg(b, v, 0, 0.10, 520, 560, VI, VI, 0.75); seg(b, v, 0.10, 0.16, 560, 680, VA, VA, 0.9); return fecha(b); } // "a-há!"
            case "resumo": { double[] b = buf(0.34); seg(b, v, 0, 0.12, 540, 540, VE, VE, 0.8); seg(b, v, 0.17, 0.16, 640, 640, VA, VA, 0.8); return fecha(b); }
            case "sucesso": { double[] b = buf(0.4); seg(b, v, 0, 0.12, 520, 680, VI, VE, 0.85); seg(b, v, 0.12, 0.24, 720, 920, VE, VA, 0.95); return fecha(b); } // "iéé!" subindo
            case "erro": { double[] b = buf(0.34); seg(b, v, 0, 0.34, 460, 300, VO, VO, 0.8); return fecha(b); } // "ôh" caindo
            case "aviso": { double[] b = buf(0.16); seg(b, v, 0, 0.16, 560, 640, VE, VI, 0.85); return fecha(b); } // "ei"
            case "urgente": { double[] b = buf(0.3); seg(b, v, 0, 0.09, 640, 720, VE, VI, 0.95); seg(b, v, 0.15, 0.12, 640, 760, VE, VI, 1.0); return fecha(b); } // "ei! ei!"
            default: { double[] b = buf(0.16); seg(b, v, 0, 0.16, 520, 560, VA, VA, 0.8); return fecha(b); }
        }
    }

    // ================================================================ Caráter: gatinho (miados)
    private static short[] gato(String ev, double v) {
        switch (ev) {
            case "abrir": { double[] b = buf(0.5); miado(b, v, 0, 560, 0.46, 0.85); return fecha(b); }
            case "ouvir_inicio": { double[] b = buf(0.16); seg(b, v, 0, 0.16, 520, 700, VM, VI, 0.7); return fecha(b); } // "mrp?"
            case "ouvir_fim": { double[] b = buf(0.16); seg(b, v, 0, 0.16, 680, 460, VI, VM, 0.65); return fecha(b); }
            case "pensando": { // ronronar: grave modulado
                double[] b = buf(0.5);
                for (int k = 0; k < b.length; k++) {
                    double t = k / (double) TAXA;
                    double am = 0.5 + 0.5 * Math.sin(2 * Math.PI * 26 * t);
                    double env = Math.min(1, Math.min(t / 0.05, (0.5 - t) / 0.1));
                    if (env < 0) env = 0;
                    b[k] += (Math.sin(2 * Math.PI * 55 * t) + 0.5 * Math.sin(2 * Math.PI * 110 * t)) * 0.22 * am * env * v;
                }
                return fecha(b);
            }
            case "resposta": { double[] b = buf(0.4); miado(b, v, 0, 620, 0.36, 0.82); return fecha(b); }
            case "resumo": { double[] b = buf(0.6); miado(b, v, 0, 560, 0.26, 0.78); miado(b, v, 0.30, 640, 0.26, 0.78); return fecha(b); }
            case "sucesso": { double[] b = buf(0.34); seg(b, v, 0, 0.10, 520, 760, VM, VI, 0.8); seg(b, v, 0.10, 0.18, 760, 980, VI, VE, 0.85); return fecha(b); } // trinado subindo
            case "erro": { double[] b = buf(0.42); seg(b, v, 0, 0.10, 480, 520, VM, VO, 0.8); seg(b, v, 0.10, 0.30, 520, 300, VO, VU, 0.85); return fecha(b); } // "mrow" grave
            case "aviso": { double[] b = buf(0.4); miado(b, v, 0, 720, 0.34, 0.9); return fecha(b); }
            case "urgente": { double[] b = buf(0.5); miado(b, v, 0, 820, 0.22, 0.95); miado(b, v, 0.26, 860, 0.22, 1.0); return fecha(b); }
            default: { double[] b = buf(0.4); miado(b, v, 0, 600, 0.36, 0.8); return fecha(b); }
        }
    }

    // ================================================================ Caráter: cachorrinho
    private static void latido(double[] b, double v, double ini, double f0, double amp) {
        sopro(b, v, ini, 0.03, amp * 0.5, 0.5);                        // "w"
        seg(b, v, ini + 0.015, 0.12, f0 * 1.15, f0 * 0.6, VU, VO, amp); // "uf" descendo
    }
    private static short[] cachorro(String ev, double v) {
        switch (ev) {
            case "abrir": { double[] b = buf(0.22); latido(b, v, 0, 420, 0.9); return fecha(b); }
            case "ouvir_inicio": { double[] b = buf(0.14); seg(b, v, 0, 0.12, 500, 640, VM, VU, 0.6); return fecha(b); }
            case "ouvir_fim": { double[] b = buf(0.14); seg(b, v, 0, 0.12, 620, 420, VU, VM, 0.55); return fecha(b); }
            case "pensando": { double[] b = buf(0.3); sopro(b, v, 0, 0.3, 0.5, 0.25); return fecha(b); } // rosnado baixinho
            case "resposta": { double[] b = buf(0.32); latido(b, v, 0, 480, 0.85); seg(b, v, 0.16, 0.12, 520, 620, VU, VO, 0.6); return fecha(b); }
            case "resumo": { double[] b = buf(0.4); latido(b, v, 0, 440, 0.85); latido(b, v, 0.2, 470, 0.85); return fecha(b); }
            case "sucesso": { double[] b = buf(0.4); latido(b, v, 0, 480, 0.9); latido(b, v, 0.17, 600, 0.95); return fecha(b); } // dois ganidos subindo
            case "erro": { double[] b = buf(0.5); seg(b, v, 0, 0.5, 760, 420, VI, VU, 0.7); return fecha(b); } // choramingo descendo
            case "aviso": { double[] b = buf(0.26); latido(b, v, 0, 520, 0.95); return fecha(b); }
            case "urgente": { double[] b = buf(0.6); latido(b, v, 0, 560, 1.0); latido(b, v, 0.2, 560, 1.0); latido(b, v, 0.4, 600, 1.0); return fecha(b); }
            default: { double[] b = buf(0.22); latido(b, v, 0, 460, 0.85); return fecha(b); }
        }
    }

    // ================================================================ Caráter: coruja
    private static void pio(double[] b, double v, double ini, double f0, double dur, double amp) {
        sopro(b, v, ini, dur, amp * 0.18, 0.2);          // sopro de fundo
        seg(b, v, ini, dur, f0 * 1.05, f0 * 0.95, VU, VU, amp); // "huu"
    }
    private static short[] coruja(String ev, double v) {
        switch (ev) {
            case "abrir": { double[] b = buf(0.5); pio(b, v, 0, 430, 0.18, 0.8); pio(b, v, 0.26, 400, 0.22, 0.8); return fecha(b); }
            case "ouvir_inicio": { double[] b = buf(0.18); pio(b, v, 0, 470, 0.16, 0.7); return fecha(b); }
            case "ouvir_fim": { double[] b = buf(0.2); pio(b, v, 0, 410, 0.18, 0.65); return fecha(b); }
            case "pensando": { double[] b = buf(0.34); pio(b, v, 0, 360, 0.32, 0.5); return fecha(b); }
            case "resposta": { double[] b = buf(0.34); pio(b, v, 0, 460, 0.16, 0.75); pio(b, v, 0.18, 520, 0.14, 0.75); return fecha(b); }
            case "resumo": { double[] b = buf(0.56); pio(b, v, 0, 430, 0.18, 0.75); pio(b, v, 0.3, 430, 0.22, 0.75); return fecha(b); }
            case "sucesso": { double[] b = buf(0.56); pio(b, v, 0, 420, 0.15, 0.8); pio(b, v, 0.18, 520, 0.15, 0.85); pio(b, v, 0.36, 620, 0.18, 0.9); return fecha(b); }
            case "erro": { double[] b = buf(0.5); pio(b, v, 0, 320, 0.46, 0.7); return fecha(b); }
            case "aviso": { double[] b = buf(0.26); pio(b, v, 0, 520, 0.22, 0.85); return fecha(b); }
            case "urgente": { double[] b = buf(0.5); pio(b, v, 0, 560, 0.16, 0.9); pio(b, v, 0.2, 560, 0.16, 0.95); return fecha(b); }
            default: { double[] b = buf(0.3); pio(b, v, 0, 420, 0.2, 0.75); return fecha(b); }
        }
    }

    // ================================================================ Caráter: passarinho
    private static short[] passaro(String ev, double v) {
        switch (ev) {
            case "abrir": { double[] b = buf(0.2); apito(b, v, 0, 2600, 3800, 0.06, 0.5); apito(b, v, 0.09, 2800, 4200, 0.06, 0.5); return fecha(b); }
            case "ouvir_inicio": { double[] b = buf(0.1); apito(b, v, 0, 2800, 3600, 0.07, 0.45); return fecha(b); }
            case "ouvir_fim": { double[] b = buf(0.1); apito(b, v, 0, 3600, 2600, 0.07, 0.4); return fecha(b); }
            case "pensando": { double[] b = buf(0.22); apito(b, v, 0, 2400, 2500, 0.18, 0.3); return fecha(b); }
            case "resposta": { double[] b = buf(0.2); apito(b, v, 0, 3000, 4000, 0.05, 0.5); apito(b, v, 0.07, 3200, 4400, 0.05, 0.5); return fecha(b); }
            case "resumo": { double[] b = buf(0.3); apito(b, v, 0, 2800, 3400, 0.06, 0.45); apito(b, v, 0.12, 3000, 3600, 0.06, 0.45); return fecha(b); }
            case "sucesso": { double[] b = buf(0.34); for (int i = 0; i < 4; i++) apito(b, v, i * 0.065, 2600 + i * 350, 3100 + i * 400, 0.055, 0.5); return fecha(b); } // trinado subindo
            case "erro": { double[] b = buf(0.3); apito(b, v, 0, 3200, 1700, 0.26, 0.5); return fecha(b); } // descendo
            case "aviso": { double[] b = buf(0.22); apito(b, v, 0, 3400, 4000, 0.05, 0.55); apito(b, v, 0.08, 3400, 4000, 0.05, 0.55); return fecha(b); }
            case "urgente": { double[] b = buf(0.34); for (int i = 0; i < 4; i++) apito(b, v, i * 0.07, 3800, 4400, 0.045, 0.6); return fecha(b); }
            default: { double[] b = buf(0.14); apito(b, v, 0, 2800, 3600, 0.08, 0.5); return fecha(b); }
        }
    }

    // ================================================================ Caráter: sininhos
    private static short[] sino(String ev, double v) {
        switch (ev) {
            case "abrir": { double[] b = buf(0.6); badalo(b, v, 0, 659.25, 0.55, 0.85); return fecha(b); }
            case "ouvir_inicio": { double[] b = buf(0.4); badalo(b, v, 0, 880, 0.35, 0.7); return fecha(b); }
            case "ouvir_fim": { double[] b = buf(0.4); badalo(b, v, 0, 660, 0.35, 0.7); return fecha(b); }
            case "pensando": { double[] b = buf(0.5); badalo(b, v, 0, 440, 0.45, 0.5); return fecha(b); }
            case "resposta": { double[] b = buf(0.6); badalo(b, v, 0, 783.99, 0.55, 0.8); return fecha(b); }
            case "resumo": { double[] b = buf(0.7); badalo(b, v, 0, 880, 0.3, 0.8); badalo(b, v, 0.14, 1174.7, 0.5, 0.6); return fecha(b); }
            case "sucesso": { double[] b = buf(0.9); badalo(b, v, 0, 523.25, 0.25, 0.8); badalo(b, v, 0.12, 659.25, 0.25, 0.8); badalo(b, v, 0.24, 783.99, 0.55, 0.85); return fecha(b); }
            case "erro": { double[] b = buf(0.7); badalo(b, v, 0, 261.63, 0.65, 0.85); return fecha(b); }
            case "aviso": { double[] b = buf(0.5); badalo(b, v, 0, 987.77, 0.45, 0.85); return fecha(b); }
            case "urgente": { double[] b = buf(0.7); badalo(b, v, 0, 1046.5, 0.25, 0.9); badalo(b, v, 0.18, 1046.5, 0.45, 0.9); return fecha(b); }
            default: { double[] b = buf(0.5); badalo(b, v, 0, 660, 0.45, 0.8); return fecha(b); }
        }
    }

    // ================================================================ Caráter: toninhos suaves (como antes)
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
        return fecha(buf);
    }

    private static short[] suave(String ev, double v) {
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
