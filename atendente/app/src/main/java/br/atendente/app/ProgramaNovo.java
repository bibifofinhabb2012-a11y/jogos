package br.atendente.app;

import android.content.Context;
import android.util.Base64;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;

/**
 * Atualização do programa do atendimento sem APK novo. O fluxo atendente-programa.yml publica em downloads/
 * atendente-programa.zip e atendente-programa.json (versao, tamanho, sha256, assinatura, minimoApp).
 * O zip é assinado com a chave que sai da frase VOZ_FRASE (ferramentas/chave_programa.py); o app leva só a parte
 * pública, em assets/programa-chave.pem. Sem assinatura certa, o programa baixado é recusado.
 * Quem chama: o Servico (a cada 12 horas) e o botão Procurar atualização.
 */
final class ProgramaNovo {
    private ProgramaNovo() {}

    private static final String BASE = "https://raw.githubusercontent.com/bibifofinhabb2012-a11y/jogos/main/downloads/";
    private static final long MAXIMO = 80L * 1024 * 1024;

    /** Resposta curta para a tela. */
    static final class Resultado {
        final boolean novo; final String texto;
        Resultado(boolean novo, String texto) { this.novo = novo; this.texto = texto; }
    }

    /** Procura e, se houver programa mais novo, baixa e confere. Bloqueia: chame fora da linha principal. */
    static synchronized Resultado procurar(Context c) {
        try {
            JSONObject j = new JSONObject(new String(ler(BASE + "atendente-programa.json?t=" + System.currentTimeMillis(), 100_000), StandardCharsets.UTF_8));
            String versao = j.optString("versao", "");
            if (Node.numero(versao) <= Node.numero(Node.versaoPrograma(c))) return new Resultado(false, "O programa do atendimento já é o mais novo.");
            if (versao.equals(Node.prefs(c).getString("programaRuim", ""))) return new Resultado(false, "A versão nova do programa deu problema aqui; espero a próxima.");
            if (j.optInt("minimoApp", 0) > Atualizar.versaoInstalada(c)) return new Resultado(false, "O programa novo precisa de um app mais novo. Atualize o app.");
            PublicKey chave = chavePublica(c);
            if (chave == null) return new Resultado(false, "Este app não tem a chave para conferir programas novos. Atualize o app.");
            long tamanho = j.optLong("tamanho", 0);
            if (tamanho <= 0 || tamanho > MAXIMO) throw new Exception("tamanho estranho.");

            File parcial = new File(c.getCacheDir(), "programa-novo.zip");
            baixar(BASE + "atendente-programa.zip?v=" + Node.numero(versao), parcial, tamanho);
            if (!j.optString("sha256").equalsIgnoreCase(sha256(parcial))) { parcial.delete(); throw new Exception("o arquivo veio diferente do esperado."); }
            if (!assinaturaCerta(parcial, j.optString("assinatura"), chave)) { parcial.delete(); throw new Exception("a assinatura não confere. Não usei."); }

            File destino = Node.baixadoZip(c);
            destino.delete();
            if (!parcial.renameTo(destino)) throw new Exception("não consegui guardar o programa.");
            try (OutputStream o = new FileOutputStream(Node.baixadoTxt(c))) { o.write(versao.getBytes(StandardCharsets.UTF_8)); }
            return new Resultado(true, "Programa do atendimento atualizado. O atendimento reinicia em instantes.");
        } catch (Exception e) {
            String m = e.getMessage();
            if (e instanceof java.net.UnknownHostException) m = "sem internet";
            return new Resultado(false, "Não consegui ver o programa novo: " + (m == null ? e.getClass().getSimpleName() : m));
        }
    }

    static PublicKey chavePublica(Context c) {
        try {
            String pem = Node.asset(c, "programa-chave.pem");
            if (pem.isEmpty()) return null;
            String b64 = pem.replaceAll("-----[A-Z ]+-----", "").replaceAll("\\s", "");
            return KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(Base64.decode(b64, Base64.DEFAULT)));
        } catch (Exception e) { return null; }
    }

    static boolean assinaturaCerta(File f, String assinaturaB64, PublicKey chave) {
        try {
            Signature s = Signature.getInstance("SHA256withECDSA");
            s.initVerify(chave);
            try (InputStream in = new FileInputStream(f)) {
                byte[] b = new byte[65536];
                int n;
                while ((n = in.read(b)) > 0) s.update(b, 0, n);
            }
            return s.verify(Base64.decode(assinaturaB64, Base64.DEFAULT));
        } catch (Exception e) { return false; }
    }

    private static HttpURLConnection abrir(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setUseCaches(false);
        c.setRequestProperty("Cache-Control", "no-cache");
        int r = c.getResponseCode();
        if (r == 404) throw new Exception("ainda não há programa publicado");
        if (r != 200) throw new Exception("o site respondeu " + r);
        return c;
    }

    private static byte[] ler(String url, int max) throws Exception {
        HttpURLConnection c = abrir(url);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) { o.write(b, 0, n); if (o.size() > max) throw new Exception("resposta grande demais"); }
            return o.toByteArray();
        } finally { c.disconnect(); }
    }

    private static void baixar(String url, File destino, long esperado) throws Exception {
        HttpURLConnection c = abrir(url);
        long feito = 0;
        try (InputStream in = c.getInputStream(); OutputStream o = new FileOutputStream(destino)) {
            byte[] b = new byte[65536];
            int n;
            while ((n = in.read(b)) > 0) { o.write(b, 0, n); feito += n; if (feito > MAXIMO) throw new Exception("arquivo grande demais"); }
        } finally { c.disconnect(); }
        if (feito != esperado) throw new Exception("o download parou no meio");
    }

    private static String sha256(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(f)) {
            byte[] b = new byte[65536];
            int n;
            while ((n = in.read(b)) > 0) md.update(b, 0, n);
        }
        StringBuilder s = new StringBuilder();
        for (byte x : md.digest()) s.append(String.format("%02x", x));
        return s.toString();
    }
}
