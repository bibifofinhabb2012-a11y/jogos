package br.orfeu.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Pacote de vozes (arquivo .orfeu, um zip): leva vozes para outro aparelho, para outra pessoa ou para a cópia de segurança.
 *   orfeu.json  {formato:"orfeu-vozes", versao:1, completo, vozes:[voz + "arquivo"], dicionario?, padrao?, padraoEn?}
 *   cards/      vozes do Phonon (.safetensors: as clonadas pela Gradium e os cards recebidos)
 *   amostras/   a amostra das vozes clonadas pelo Pocket e pelo ZipVoice (o motor clona na hora de falar)
 *   misturas/   o "jeito" das vozes desenhadas (Kokoro e Supertonic), que fica dentro do arquivo de vozes do motor
 * As vozes prontas dos motores vão só com o nome e os ajustes. As chaves (Hugging Face, Gradium) nunca vão.
 * Ao abrir, o pacote é aberto numa pasta do cache e a pessoa escolhe quais vozes trazer.
 */
final class Pacote {
    private Pacote() {}

    static final String MANIFESTO = "orfeu.json";
    private static final long MAX = 400L << 20;

    static boolean parece(byte[] b) { return b != null && b.length >= 4 && b[0] == 'P' && b[1] == 'K' && b[2] == 3 && b[3] == 4; }

    private static File pastaRecebido(Context c) { return new File(c.getCacheDir(), "pacote-recebido"); }

    private static String limpo(String s) {
        String r = s.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", " ").trim();
        return r.isEmpty() ? "Vozes do Orfeu" : r.length() > 60 ? r.substring(0, 60).trim() : r;
    }

    /** Monta o pacote com as vozes escolhidas. completo: leva também o dicionário e qual é a voz principal (cópia de segurança). */
    static File montar(Context c, List<String> ids, boolean completo, String nome) throws Exception {
        if (ids.isEmpty()) throw new Exception("escolha pelo menos uma voz");
        JSONArray vozes = new JSONArray();
        File pasta = new File(c.getCacheDir(), "compartilhar");
        pasta.mkdirs();
        File saida = new File(pasta, limpo(nome) + ".orfeu");
        StringBuilder faltou = new StringBuilder();
        try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(saida))) {
            for (String id : ids) {
                JSONObject v = Vozes.achar(c, id);
                if (v == null) continue;
                JSONObject e = new JSONObject(v.toString());
                e.remove("amostra");
                Catalogo.Modelo m = Catalogo.achar(v.optString("modelo"));
                String falante = v.optString("falante", "");
                File card = new File(Modelos.vozesPhonon(c), falante + ".safetensors");
                try {
                    if (m != null && m.motor.equals("phonon") && !falante.equals("default") && card.isFile()) {
                        e.put("arquivo", "cards/" + card.getName());
                        colocar(z, e.getString("arquivo"), Files.readAllBytes(card.toPath()));
                    } else if (!v.optString("amostra", "").isEmpty()) {
                        File a = new File(v.getString("amostra"));
                        if (!a.isFile()) throw new Exception("a amostra sumiu");
                        e.put("arquivo", "amostras/" + id + ".wav");
                        colocar(z, e.getString("arquivo"), Files.readAllBytes(a.toPath()));
                    } else if (v.optBoolean("mistura") && m != null) {
                        e.put("arquivo", "misturas/" + id + ".bin");
                        colocar(z, e.getString("arquivo"), Mistura.extrair(c, m, Integer.parseInt(falante)));
                    }
                } catch (Exception x) {
                    faltou.append(faltou.length() > 0 ? ", " : "").append(v.optString("nome"));
                    continue;
                }
                vozes.put(e);
            }
            if (vozes.length() == 0) throw new Exception("nenhuma voz pôde ir no pacote (" + faltou + ")");
            JSONObject man = new JSONObject().put("formato", "orfeu-vozes").put("versao", 1).put("completo", completo)
                    .put("criado", System.currentTimeMillis()).put("vozes", vozes);
            if (completo) {
                man.put("dicionario", Dicionario.lista(c));
                man.put("padrao", Vozes.padrao(c));
                man.put("padraoEn", c.getSharedPreferences("orfeu", 0).getString("padrao_en", ""));
            }
            colocar(z, MANIFESTO, man.toString(1).getBytes(StandardCharsets.UTF_8));
        }
        if (faltou.length() > 0) android.util.Log.w("Orfeu", "ficaram de fora do pacote: " + faltou);
        return saida;
    }

    private static void colocar(ZipOutputStream z, String nome, byte[] b) throws Exception {
        z.putNextEntry(new ZipEntry(nome));
        z.write(b);
        z.closeEntry();
    }

    /** Abre o pacote recebido e diz o que tem nele, para a pessoa escolher. */
    static JSONObject abrir(Context c, InputStream in) throws Exception {
        File d = pastaRecebido(c);
        Modelos.apagar(d);
        d.mkdirs();
        String base = d.getCanonicalPath() + File.separator;
        long total = 0;
        try (ZipInputStream z = new ZipInputStream(in)) {
            ZipEntry e;
            byte[] b = new byte[1 << 16];
            while ((e = z.getNextEntry()) != null) {
                if (e.isDirectory()) continue;
                File f = new File(d, e.getName());
                if (!f.getCanonicalPath().startsWith(base)) continue; // nada fora da pasta
                f.getParentFile().mkdirs();
                try (OutputStream o = new FileOutputStream(f)) {
                    int n;
                    while ((n = z.read(b)) > 0) {
                        total += n;
                        if (total > MAX) throw new Exception("o pacote é grande demais");
                        o.write(b, 0, n);
                    }
                }
            }
        }
        JSONObject man = manifesto(c);
        JSONArray vozes = man.getJSONArray("vozes"), lista = new JSONArray();
        for (int i = 0; i < vozes.length(); i++) {
            JSONObject v = vozes.getJSONObject(i);
            Catalogo.Modelo m = Catalogo.achar(v.optString("modelo"));
            lista.put(new JSONObject().put("i", i).put("nome", v.optString("nome")).put("motor", m == null ? "?" : m.nome)
                    .put("tipo", tipo(v)).put("jaTem", Vozes.achar(c, v.optString("id")) != null)
                    .put("motorBaixado", m != null && Modelos.baixado(c, m)));
        }
        return new JSONObject().put("vozes", lista).put("completo", man.optBoolean("completo"))
                .put("dicionario", man.has("dicionario") ? man.getJSONArray("dicionario").length() : 0);
    }

    private static JSONObject manifesto(Context c) throws Exception {
        File f = new File(pastaRecebido(c), MANIFESTO);
        if (!f.isFile()) throw new Exception("este arquivo não é um pacote de vozes do Orfeu");
        JSONObject man = new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
        if (!"orfeu-vozes".equals(man.optString("formato"))) throw new Exception("este arquivo não é um pacote de vozes do Orfeu");
        if (man.optInt("versao") > 1) throw new Exception("o pacote é de uma versão mais nova do Orfeu: atualize o app");
        return man;
    }

    static String tipo(JSONObject v) {
        String a = v.optString("arquivo", "");
        if (a.startsWith("cards/")) return "card do Phonon";
        if (a.startsWith("amostras/")) return "clonada";
        if (a.startsWith("misturas/")) return "desenhada";
        return "pronta";
    }

    /** Traz as vozes escolhidas (posições no pacote). */
    static JSONObject trazer(Context c, JSONArray escolhidas, boolean dicionario) throws Exception {
        File d = pastaRecebido(c);
        JSONObject man = manifesto(c);
        JSONArray vozes = man.getJSONArray("vozes");
        int trazidas = 0, jaTinha = 0;
        StringBuilder erros = new StringBuilder();
        boolean phonon = false;
        for (int k = 0; k < escolhidas.length(); k++) {
            int i = escolhidas.getInt(k);
            if (i < 0 || i >= vozes.length()) continue;
            JSONObject v = new JSONObject(vozes.getJSONObject(i).toString());
            if (Vozes.achar(c, v.optString("id")) != null) { jaTinha++; continue; }
            String arq = v.optString("arquivo", "");
            v.remove("arquivo");
            try {
                File f = arq.isEmpty() ? null : new File(d, arq);
                if (f != null && (!f.getCanonicalPath().startsWith(d.getCanonicalPath() + File.separator) || !f.isFile()))
                    throw new Exception("o arquivo da voz não veio no pacote");
                Catalogo.Modelo m = Catalogo.achar(v.optString("modelo"));
                if (m == null) throw new Exception("motor desconhecido");
                if (arq.startsWith("cards/")) {
                    String falante = v.optString("falante").replaceAll("[^A-Za-z0-9_-]", "_");
                    File destino = new File(Modelos.vozesPhonon(c), falante + ".safetensors");
                    if (destino.isFile() && destino.length() != f.length()) {
                        falante = falante + "_" + Long.toString(System.currentTimeMillis() % 1_000_000, 36);
                        destino = new File(Modelos.vozesPhonon(c), falante + ".safetensors");
                    }
                    if (!destino.isFile()) copiar(f, destino);
                    v.put("falante", falante);
                    if (!Modelos.baixado(c, m)) v.put("modelo", VozPhonon.modeloPara(c));
                    phonon = true;
                } else if (arq.startsWith("amostras/")) {
                    File pasta = new File(c.getFilesDir(), "clones");
                    pasta.mkdirs();
                    File destino = new File(pasta, v.getString("id") + ".wav");
                    copiar(f, destino);
                    v.put("amostra", destino.getAbsolutePath());
                } else if (arq.startsWith("misturas/")) {
                    v.put("falante", String.valueOf(Mistura.inserir(c, m, Files.readAllBytes(f.toPath()))));
                }
                Vozes.por(c, v);
                trazidas++;
            } catch (Exception x) {
                erros.append(erros.length() > 0 ? "; " : "").append(v.optString("nome")).append(": ").append(x.getMessage());
            }
        }
        if (phonon) Motores.soltar(); // o Phonon recarrega com as vozes novas
        int palavras = 0;
        if (dicionario && man.has("dicionario")) {
            JSONArray meu = Dicionario.lista(c), dele = man.getJSONArray("dicionario");
            java.util.Set<String> tem = new java.util.HashSet<>();
            for (int i = 0; i < meu.length(); i++) tem.add(meu.optJSONObject(i).optString("de").toLowerCase(java.util.Locale.ROOT));
            for (int i = 0; i < dele.length(); i++) {
                JSONObject e = dele.optJSONObject(i);
                if (e == null || tem.contains(e.optString("de").toLowerCase(java.util.Locale.ROOT))) continue;
                meu.put(e); palavras++;
            }
            Dicionario.salvar(c, meu);
        }
        if (man.optBoolean("completo")) {
            String p = man.optString("padrao", ""), en = man.optString("padraoEn", "");
            if (!p.isEmpty() && Vozes.achar(c, p) != null && c.getSharedPreferences("orfeu", 0).getString("padrao", "").isEmpty()) Vozes.definirPadrao(c, p);
            if (!en.isEmpty() && Vozes.achar(c, en) != null && c.getSharedPreferences("orfeu", 0).getString("padrao_en", "").isEmpty())
                c.getSharedPreferences("orfeu", 0).edit().putString("padrao_en", en).apply();
        }
        return new JSONObject().put("trazidas", trazidas).put("jaTinha", jaTinha).put("palavras", palavras).put("erros", erros.toString());
    }

    private static void copiar(File de, File para) throws Exception {
        try (InputStream in = new FileInputStream(de); OutputStream o = new FileOutputStream(para)) {
            byte[] b = new byte[1 << 16]; int n;
            while ((n = in.read(b)) > 0) o.write(b, 0, n);
        }
    }

    /** Uma voz sozinha: card do Phonon vai como .safetensors (abre no app Phonon do iPhone); as outras, num pacote. */
    static File daVoz(Context c, String id) throws Exception {
        JSONObject v = Vozes.achar(c, id);
        if (v == null) throw new Exception("voz não encontrada");
        Catalogo.Modelo m = Catalogo.achar(v.optString("modelo"));
        File card = new File(Modelos.vozesPhonon(c), v.optString("falante") + ".safetensors");
        if (m != null && m.motor.equals("phonon") && card.isFile()) {
            File pasta = new File(c.getCacheDir(), "compartilhar");
            pasta.mkdirs();
            File saida = new File(pasta, limpo(v.optString("nome")) + ".safetensors");
            copiar(card, saida);
            return saida;
        }
        return montar(c, java.util.Collections.singletonList(id), false, v.optString("nome"));
    }
}
