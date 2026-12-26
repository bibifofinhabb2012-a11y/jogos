package br.pocodebolso.app;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Internet: ler texto e baixar arquivo, sempre fora da linha principal e só por https. */
final class Rede {
    private Rede() {}
    interface Progresso { void em(int porCento); }

    private static HttpURLConnection abrir(String url) throws Exception {
        URL u = new URL(url);
        for (int i = 0; i < 6; i++) {
            if (!"https".equals(u.getProtocol())) throw new Exception("só aceito endereço https");
            HttpURLConnection c = (HttpURLConnection) u.openConnection();
            c.setConnectTimeout(15000); c.setReadTimeout(30000); c.setUseCaches(false); c.setInstanceFollowRedirects(false);
            c.setRequestProperty("User-Agent", "poco-de-bolso");
            int r = c.getResponseCode();
            if (r >= 300 && r < 400 && c.getHeaderField("Location") != null) { u = new URL(u, c.getHeaderField("Location")); c.disconnect(); continue; }
            if (r == 403 && url.contains("api.github.com")) throw new Exception("o GitHub pediu para esperar, foram consultas demais nesta hora");
            if (r == 404) throw new Exception("não achei esse endereço");
            if (r != 200) throw new Exception("o site respondeu " + r);
            return c;
        }
        throw new Exception("o endereço ficou dando voltas");
    }

    static String ler(String url) throws Exception {
        HttpURLConnection c = abrir(url);
        try (InputStream in = c.getInputStream()) { return new String(Dados.tudo(in, 4_000_000), StandardCharsets.UTF_8); } finally { c.disconnect(); }
    }

    /** Baixa e devolve o sha256. */
    static String baixar(String url, File f, Progresso p) throws Exception {
        HttpURLConnection c = abrir(url);
        MessageDigest d = MessageDigest.getInstance("SHA-256");
        long total = c.getContentLengthLong(), foi = 0;
        int dito = 0;
        try (InputStream in = c.getInputStream(); FileOutputStream o = new FileOutputStream(f)) {
            byte[] b = new byte[65536]; int n;
            while ((n = in.read(b)) > 0) {
                o.write(b, 0, n); d.update(b, 0, n); foi += n;
                if (foi > 2_000_000_000L) throw new Exception("arquivo grande demais");
                int x = total > 0 ? (int) (foi * 100 / total) : 0;
                if (p != null && x >= dito + 25 && x < 100) { dito = x / 25 * 25; p.em(dito); }
            }
        } finally { c.disconnect(); }
        if (total > 0 && foi != total) throw new Exception("o download parou no meio");
        return hex(d.digest());
    }
    static String hex(byte[] b) { StringBuilder s = new StringBuilder(); for (byte x : b) s.append(String.format("%02x", x)); return s.toString(); }
}
