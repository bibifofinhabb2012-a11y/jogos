package br.lancador.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Region;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Build;
import android.view.Display;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 2.5: Bloco de notas braille. Aqui ficam a tabela do braille em português (grau 1, Grafia Braille para a Língua Portuguesa),
 * as notas, os atalhos de texto, os sons de cada ponto e o pedido ao Ajudante para o toque passar direto (com o TalkBack ligado).
 * Tudo fica nas preferências "braille", que vão junto na cópia de segurança.
 */
final class Braille {
    private Braille() {}

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("braille", Context.MODE_PRIVATE); }

    // ---------------------------------------------------------------- Tabela (pontos como bits: ponto 1 = 1, ponto 2 = 2, ponto 3 = 4, 4 = 8, 5 = 16, 6 = 32)

    static int pontos(String s) { int m = 0; for (char ch : s.toCharArray()) m |= 1 << (ch - '1'); return m; }

    static final int MAIUSCULA = pontos("46"), NUMERO = pontos("3456");
    private static final Map<Integer, Character> LETRAS = new HashMap<>();
    private static final Map<Integer, Character> SINAIS = new HashMap<>();
    static {
        String[][] l = {
                {"a", "1"}, {"b", "12"}, {"c", "14"}, {"d", "145"}, {"e", "15"}, {"f", "124"}, {"g", "1245"}, {"h", "125"}, {"i", "24"}, {"j", "245"},
                {"k", "13"}, {"l", "123"}, {"m", "134"}, {"n", "1345"}, {"o", "135"}, {"p", "1234"}, {"q", "12345"}, {"r", "1235"}, {"s", "234"}, {"t", "2345"},
                {"u", "136"}, {"v", "1236"}, {"w", "2456"}, {"x", "1346"}, {"y", "13456"}, {"z", "1356"},
                {"ç", "12346"}, {"é", "123456"}, {"á", "12356"}, {"è", "2346"}, {"ú", "23456"}, {"â", "16"}, {"ê", "126"}, {"ô", "1456"}, {"à", "1246"},
                {"ï", "12456"}, {"ü", "1256"}, {"õ", "246"}, {"í", "34"}, {"ã", "345"}, {"ó", "346"}};
        for (String[] x : l) LETRAS.put(pontos(x[1]), x[0].charAt(0));
        String[][] s = {{",", "2"}, {";", "23"}, {":", "25"}, {".", "3"}, {"?", "26"}, {"!", "235"}, {"-", "36"}, {"\"", "236"}, {"@", "156"}};
        for (String[] x : s) SINAIS.put(pontos(x[1]), x[0].charAt(0));
    }

    /** Letra ou sinal de uma combinação; 0 se não houver. Com o sinal de número, a até j viram 1 a 0. */
    static char traduzir(int m, boolean numero) {
        Character ch = LETRAS.get(m);
        if (numero && ch != null && ch >= 'a' && ch <= 'j') return ch == 'j' ? '0' : (char) ('1' + (ch - 'a'));
        if (ch != null) return ch;
        Character s = SINAIS.get(m);
        return s == null ? 0 : s;
    }

    static String nomeDosPontos(int m) {
        StringBuilder b = new StringBuilder("pontos");
        for (int k = 0; k < 6; k++) if ((m & (1 << k)) != 0) b.append(' ').append(k + 1);
        return b.toString();
    }

    /** Como falar um caractere sozinho (o leitor às vezes cala a pontuação). */
    static String falado(char ch) {
        switch (ch) {
            case ' ': return "espaço";
            case '\n': return "nova linha";
            case ',': return "vírgula";
            case ';': return "ponto e vírgula";
            case ':': return "dois pontos";
            case '.': return "ponto";
            case '?': return "interrogação";
            case '!': return "exclamação";
            case '-': return "hífen";
            case '"': return "aspas";
            case '@': return "arroba";
            default:
                if (Character.isUpperCase(ch)) return "maiúscula " + Character.toLowerCase(ch);
                return String.valueOf(ch);
        }
    }

    // ---------------------------------------------------------------- Ajustes

    /** 0: celular virado, com a tela para longe (como no teclado do TalkBack); 1: celular deitado na mesa, tela para cima. */
    static int jeito(Context c) { return prefs(c).getInt("jeito", 0); }
    static final String[] NOMES_JEITO = {"Tela virada para longe, segurando com as duas mãos", "Celular deitado na mesa, tela para cima"};
    static boolean sons(Context c) { return prefs(c).getBoolean("sons", true); }
    static boolean falarLetra(Context c) { return prefs(c).getBoolean("falarLetra", true); }
    static boolean falarPalavra(Context c) { return prefs(c).getBoolean("falarPalavra", true); }
    static boolean deitar(Context c) { return prefs(c).getBoolean("deitar", true); }

    /** Onde fica cada ponto (x e y de 0 a 1, nesta ordem: ponto 1 a 6). Sem calibrar, uma fila de seis, na ordem do jeito escolhido. */
    static float[] posicoes(Context c) {
        String s = prefs(c).getString("calib" + jeito(c), "");
        float[] p = new float[12];
        if (!s.isEmpty()) {
            String[] x = s.split(",");
            if (x.length == 12) { try { for (int k = 0; k < 12; k++) p[k] = Float.parseFloat(x[k]); return p; } catch (Exception e) { /* refaz */ } }
        }
        int[] ordem = jeito(c) == 0 ? new int[]{6, 5, 4, 1, 2, 3} : new int[]{3, 2, 1, 4, 5, 6};
        for (int k = 0; k < 6; k++) { int ponto = ordem[k]; p[(ponto - 1) * 2] = (2 * k + 1) / 12f; p[(ponto - 1) * 2 + 1] = 0.5f; }
        return p;
    }

    /** Seis dedos na tela: ordena da esquerda para a direita e dá o número de cada ponto pelo jeito escolhido. */
    static void calibrar(Context c, float[][] dedos) {
        java.util.Arrays.sort(dedos, (a, b) -> Float.compare(a[0], b[0]));
        int[] ordem = jeito(c) == 0 ? new int[]{6, 5, 4, 1, 2, 3} : new int[]{3, 2, 1, 4, 5, 6};
        float[] p = new float[12];
        for (int k = 0; k < 6; k++) { int ponto = ordem[k]; p[(ponto - 1) * 2] = dedos[k][0]; p[(ponto - 1) * 2 + 1] = dedos[k][1]; }
        StringBuilder b = new StringBuilder();
        for (int k = 0; k < 12; k++) b.append(k > 0 ? "," : "").append(String.format(Locale.ROOT, "%.4f", p[k]));
        prefs(c).edit().putString("calib" + jeito(c), b.toString()).apply();
    }

    static void desfazerCalibragem(Context c) { prefs(c).edit().remove("calib" + jeito(c)).apply(); }
    static boolean calibrado(Context c) { return !prefs(c).getString("calib" + jeito(c), "").isEmpty(); }

    // ---------------------------------------------------------------- Toque direto (com o TalkBack ligado)

    /** Pede ao Ajudante que os toques nessa área vão direto para o app, sem o TalkBack no meio. Devolve se conseguiu. */
    static boolean liberarToque(View v, boolean liberar) {
        Ajudante a = Ajudante.ativo;
        if (a == null || Build.VERSION.SDK_INT < 30) return false;
        Region r = new Region();
        if (liberar && v != null && v.isAttachedToWindow()) {
            int[] o = new int[2];
            v.getLocationOnScreen(o);
            r.set(o[0], o[1], o[0] + v.getWidth(), o[1] + v.getHeight());
        }
        try {
            a.setTouchExplorationPassthroughRegion(Display.DEFAULT_DISPLAY, r);
            a.setGestureDetectionPassthroughRegion(Display.DEFAULT_DISPLAY, r);
            return true;
        } catch (Exception e) { return false; }
    }

    // ---------------------------------------------------------------- Sons

    private static final Map<Integer, AudioTrack> SONS = new HashMap<>();

    /** Um som curto: frequência em Hz e duração em ms. */
    static void bip(Context c, int hz, int ms) {
        if (!sons(c)) return;
        try {
            int chave = hz * 1000 + ms;
            AudioTrack t;
            synchronized (SONS) {
                t = SONS.get(chave);
                if (t == null) {
                    int taxa = 22050, n = taxa * ms / 1000;
                    short[] pcm = new short[n];
                    for (int k = 0; k < n; k++) {
                        double env = Math.min(1.0, Math.min(k, n - k) / (taxa * 0.004));
                        pcm[k] = (short) (Math.sin(2 * Math.PI * hz * k / taxa) * 9000 * env);
                    }
                    t = new AudioTrack.Builder()
                            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                            .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(taxa)
                                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(n * 2).build();
                    t.write(pcm, 0, n);
                    SONS.put(chave, t);
                }
            }
            if (t.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) t.stop();
            t.reloadStaticData();
            t.play();
        } catch (Exception e) { /* sem som */ }
    }

    static final int[] TOM_PONTO = {523, 587, 659, 698, 784, 880};
    static void somPonto(Context c, int ponto) { bip(c, TOM_PONTO[Math.max(0, Math.min(5, ponto - 1))], 35); }
    static void somLetra(Context c) { bip(c, 1320, 25); }
    static void somErro(Context c) { bip(c, 196, 160); }
    static void somEspaco(Context c) { bip(c, 392, 40); }
    static void somApagar(Context c) { bip(c, 330, 60); }

    // ---------------------------------------------------------------- Notas

    static List<JSONObject> notas(Context c) {
        List<JSONObject> l = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("notas", "[]"));
            for (int k = 0; k < a.length(); k++) l.add(a.getJSONObject(k));
        } catch (Exception e) { /* vazio */ }
        l.sort((x, y) -> Long.compare(y.optLong("mudada"), x.optLong("mudada")));
        return l;
    }

    private static void gravar(Context c, List<JSONObject> l) {
        JSONArray a = new JSONArray();
        for (JSONObject o : l) a.put(o);
        prefs(c).edit().putString("notas", a.toString()).apply();
    }

    static JSONObject nota(Context c, String id) {
        if (id == null) return null;
        for (JSONObject o : notas(c)) if (id.equals(o.optString("id"))) return o;
        return null;
    }

    /** Guarda o texto na nota (cria se id for nulo). Devolve o id; texto vazio apaga a nota. */
    static String guardar(Context c, String id, String texto) {
        List<JSONObject> l = notas(c);
        long agora = System.currentTimeMillis();
        JSONObject achou = null;
        if (id != null) for (JSONObject o : l) if (id.equals(o.optString("id"))) achou = o;
        if (texto == null || texto.trim().isEmpty()) {
            if (achou != null) { l.remove(achou); gravar(c, l); }
            return null;
        }
        try {
            if (achou == null) {
                achou = new JSONObject();
                achou.put("id", Long.toString(agora, 36));
                achou.put("criada", agora);
                l.add(achou);
            } else if (texto.equals(achou.optString("texto"))) return achou.optString("id");
            achou.put("texto", texto);
            achou.put("mudada", agora);
        } catch (Exception e) { return id; }
        gravar(c, l);
        return achou.optString("id");
    }

    static void apagar(Context c, String id) { guardar(c, id, ""); }

    /** Título: a primeira linha, curta. */
    static String titulo(JSONObject o) {
        String t = o.optString("texto").trim();
        int n = t.indexOf('\n');
        if (n >= 0) t = t.substring(0, n).trim();
        return t.length() > 60 ? t.substring(0, 57).trim() + "…" : t;
    }

    static String quando(Context c, JSONObject o) {
        return android.text.format.DateUtils.formatDateTime(c, o.optLong("mudada"),
                android.text.format.DateUtils.FORMAT_SHOW_DATE | android.text.format.DateUtils.FORMAT_SHOW_TIME | android.text.format.DateUtils.FORMAT_ABBREV_MONTH);
    }

    /** A nota que mais combina com as palavras (ou a última, sem palavras). */
    static JSONObject procurar(Context c, String palavras) {
        List<JSONObject> l = notas(c);
        if (l.isEmpty()) return null;
        String p = sem(palavras == null ? "" : palavras).trim();
        if (p.isEmpty()) return l.get(0);
        JSONObject melhor = null;
        int pontos = 0;
        for (JSONObject o : l) {
            String t = sem(o.optString("texto"));
            int n = 0;
            for (String w : p.split("\\s+")) if (w.length() > 1 && t.contains(w)) n++;
            if (n > pontos) { pontos = n; melhor = o; }
        }
        return melhor;
    }

    static String sem(String s) {
        return java.text.Normalizer.normalize(s.toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    // ---------------------------------------------------------------- Atalhos de texto ("obg" vira "Obrigado, até amanhã!")

    static Map<String, String> atalhos(Context c) {
        Map<String, String> m = new java.util.TreeMap<>();
        try {
            JSONObject o = new JSONObject(prefs(c).getString("atalhos", "{}"));
            Iterator<String> it = o.keys();
            while (it.hasNext()) { String k = it.next(); m.put(k, o.optString(k)); }
        } catch (Exception e) { /* vazio */ }
        return m;
    }

    static void guardarAtalho(Context c, String abrev, String texto) {
        try {
            JSONObject o = new JSONObject(prefs(c).getString("atalhos", "{}"));
            if (texto == null || texto.isEmpty()) o.remove(abrev); else o.put(abrev, texto);
            prefs(c).edit().putString("atalhos", o.toString()).apply();
        } catch (Exception e) { /* nada */ }
    }

    static String normalizarAbrev(String s) { return s.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", ""); }

    /**
     * Se a palavra antes de "fim" (posição logo depois dela) for um atalho, troca pela frase. Devolve quanto o texto cresceu, ou 0.
     * Vale para qualquer teclado: a nota chama ao digitar espaço, pontuação ou nova linha.
     */
    static int expandir(Context c, android.text.Editable e, int fim) {
        int ini = fim;
        while (ini > 0 && Character.isLetterOrDigit(e.charAt(ini - 1))) ini--;
        if (ini == fim) return 0;
        String palavra = e.subSequence(ini, fim).toString().toLowerCase(Locale.ROOT);
        String frase = atalhos(c).get(palavra);
        if (frase == null) return 0;
        e.replace(ini, fim, frase);
        return frase.length() - (fim - ini);
    }
}
