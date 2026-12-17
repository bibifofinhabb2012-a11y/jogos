package br.brinca.app;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Baixa o vídeo de menor qualidade de uma página (para depois tirar só o som). Sem login, os sites entregam:
 * um mp4 direto (XVideos), listas HLS em pedaços .ts (Pornhub) ou em pedaços fMP4 com modelo de endereço (xHamster).
 * Classe sem nada do Android, para poder ser testada no computador.
 */
class Hls {
    interface Ouvinte {
        void estagio(String t);
        void progresso(int pct);
        boolean cancelado();
    }

    static final String UA = "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36";

    /** O endereço de mídia que o player e o download usam. tipo: "mp4" (arquivo direto) ou "hls" (lista de pedaços). */
    static class Fonte { String url, tipo; }

    /**
     * Procura na página o endereço do vídeo. menor=true pega a menor qualidade (só áudio, ou download);
     * false pega uma qualidade média, boa para ver na tela do celular.
     */
    static Fonte achar(String pagina, String cookie, boolean menor, Ouvinte o, String padraoBaixa, String padraoAlta) throws Exception {
        if (o != null) o.estagio("Lendo a página do vídeo");
        String html = new String(get(pagina, cookie, pagina, 8_000_000), "UTF-8");
        String norm = html.replace("\\/", "/").replace("&amp;", "&").replace("\\u0026", "&").replace("\\u002F", "/");
        Fonte f = new Fonte();
        // padrões do mp4 direto (vêm do site.json; o padrão é o do XVideos): o primeiro grupo é o endereço
        Matcher alta = menor ? null : Pattern.compile(padraoAlta != null && !padraoAlta.isEmpty() ? padraoAlta : "setVideoUrlHigh\\('([^']+)'").matcher(norm);
        Matcher baixa = Pattern.compile(padraoBaixa != null && !padraoBaixa.isEmpty() ? padraoBaixa : "setVideoUrlLow\\('([^']+)'").matcher(norm);
        if (alta != null && alta.find()) { f.url = alta.group(1); f.tipo = "mp4"; return f; }
        if (baixa.find()) { f.url = baixa.group(1); f.tipo = "mp4"; return f; }
        Set<String> candidatos = new LinkedHashSet<>();
        Matcher h = Pattern.compile("https?://[^\"'\\s<>\\\\]+?\\.m3u8[^\"'\\s<>\\\\]*").matcher(norm);
        while (h.find() && candidatos.size() < 8) candidatos.add(h.group());
        if (candidatos.isEmpty())
            throw new Exception("Não achei o endereço do vídeo na página. O site pode ter mudado, ou este vídeo exige login.");
        String lista = escolher(candidatos, cookie, pagina, menor);
        if (lista == null) throw new Exception("As listas de vídeo da página não abriram (podem ter expirado).");
        f.url = lista; f.tipo = "hls";
        return f;
    }

    /** Baixa a menor qualidade para `saida` e devolve "mp4" (arquivo direto ou fMP4) ou "ts". */
    static String baixar(String pagina, String cookie, File saida, Ouvinte o, String padraoBaixa, String padraoAlta) throws Exception {
        Fonte f = achar(pagina, cookie, true, o, padraoBaixa, padraoAlta);
        if (f.tipo.equals("mp4")) {
            o.estagio("Baixando o arquivo");
            direto(f.url, cookie, pagina, saida, o);
            return "mp4";
        }
        o.estagio("Baixando os pedaços");
        return pedacos(f.url, cookie, pagina, saida, o);
    }

    // ------------------------------------------------------------ escolher a menor qualidade
    /** Preenche o modelo de endereço (xHamster): alvo 0 = menor altura; senão, a altura mais perto do alvo. */
    static String modelo(String c, int alvo) {
        if (!c.contains("_TPL_")) return c;
        Matcher m = Pattern.compile("multi=([^/]+)/").matcher(c);
        if (!m.find()) return c;
        String melhor = null; int dist = Integer.MAX_VALUE;
        for (String t : m.group(1).split(",")) {
            Matcher q = Pattern.compile("\\d+x(\\d+):([^:]+):").matcher(t);
            if (!q.find()) continue;
            int alt = Integer.parseInt(q.group(1));
            int d = alvo == 0 ? alt : Math.abs(alt - alvo);
            if (d < dist) { dist = d; melhor = q.group(2); }
        }
        return melhor == null ? c : c.replace("_TPL_", melhor);
    }

    /** Escolhe a lista de mídia: a de menor banda, ou (menor=false) a de maior banda até 2,5 Mbps. */
    static String escolher(Set<String> candidatos, String cookie, String ref, boolean menor) {
        String melhor = null; long bwMelhor = menor ? Long.MAX_VALUE : -1;
        String menorUrl = null; long menorBw = Long.MAX_VALUE;
        for (String c0 : candidatos) {
            String c = modelo(c0, menor ? 0 : 480);
            String txt;
            try { txt = new String(get(c, cookie, ref, 2_000_000), "UTF-8"); } catch (Exception e) { continue; }
            if (txt.contains("#EXT-X-STREAM-INF")) {
                String[] ls = txt.split("\\r?\\n");
                for (int i = 0; i < ls.length - 1; i++) {
                    if (!ls[i].startsWith("#EXT-X-STREAM-INF")) continue;
                    long bw = Long.MAX_VALUE - 1;
                    Matcher b = Pattern.compile("BANDWIDTH=(\\d+)").matcher(ls[i]);
                    if (b.find()) bw = Long.parseLong(b.group(1));
                    int j = i + 1; while (j < ls.length && (ls[j].isEmpty() || ls[j].startsWith("#"))) j++;
                    if (j >= ls.length) continue;
                    String u = resolver(c, ls[j].trim());
                    if (bw < menorBw) { menorBw = bw; menorUrl = u; }
                    if (menor ? bw < bwMelhor : (bw <= 2_500_000L && bw > bwMelhor)) { bwMelhor = bw; melhor = u; }
                }
            } else if (txt.contains("#EXTINF") && melhor == null) { melhor = c; if (menorUrl == null) menorUrl = c; }
        }
        return melhor != null ? melhor : menorUrl;
    }

    // ------------------------------------------------------------ baixar os pedaços
    private static String atributo(String linha, String nome) {
        Matcher m = Pattern.compile("(?:^|[:,])" + nome + "=(\"([^\"]*)\"|[^,]*)").matcher(linha);
        if (!m.find()) return null;
        return m.group(2) != null ? m.group(2) : m.group(1);
    }

    static String pedacos(String lista, String cookie, String ref, File saida, Ouvinte o) throws Exception {
        String[] ls = new String(get(lista, cookie, ref, 4_000_000), "UTF-8").split("\\r?\\n");
        List<String> urls = new ArrayList<>();
        List<byte[]> chaves = new ArrayList<>();
        List<byte[]> ivs = new ArrayList<>();
        List<Boolean> ehInicio = new ArrayList<>();
        byte[] chave = null, iv = null;
        long seq = 0; boolean mapa = false;
        for (int i = 0; i < ls.length; i++) {
            String l = ls[i].trim();
            if (l.startsWith("#EXT-X-MEDIA-SEQUENCE:")) { try { seq = Long.parseLong(l.substring(22).trim()); } catch (Exception e) { seq = 0; } }
            else if (l.startsWith("#EXT-X-KEY:")) {
                String met = atributo(l, "METHOD");
                if (met == null || met.equals("NONE")) { chave = null; iv = null; }
                else if (met.equals("AES-128")) {
                    String ku = atributo(l, "URI");
                    if (ku == null) throw new Exception("Lista com criptografia sem endereço da chave.");
                    chave = get(resolver(lista, ku), cookie, ref, 1000);
                    String ivs0 = atributo(l, "IV");
                    iv = ivs0 == null ? null : hex(ivs0);
                } else throw new Exception("Este vídeo usa criptografia (" + met + ") que o app não sabe abrir.");
            } else if (l.startsWith("#EXT-X-MAP:")) {
                String mu = atributo(l, "URI");
                if (mu != null) { urls.add(resolver(lista, mu)); chaves.add(null); ivs.add(null); ehInicio.add(true); mapa = true; }
            } else if (l.startsWith("#EXTINF")) {
                int j = i + 1; while (j < ls.length && (ls[j].trim().isEmpty() || ls[j].startsWith("#"))) j++;
                if (j >= ls.length) break;
                urls.add(resolver(lista, ls[j].trim()));
                chaves.add(chave);
                byte[] v = iv;
                if (chave != null && v == null) { v = new byte[16]; long n = seq; for (int b = 15; b >= 8; b--) { v[b] = (byte) (n & 0xff); n >>= 8; } }
                ivs.add(v);
                ehInicio.add(false);
                seq++; i = j;
            }
        }
        if (urls.isEmpty()) throw new Exception("A lista de vídeo veio vazia.");
        try (OutputStream out = new FileOutputStream(saida)) {
            for (int i = 0; i < urls.size(); i++) {
                if (o.cancelado()) throw new IOException("Cancelado");
                byte[] dados = null; Exception ultimo = null;
                for (int t = 0; t < 3 && dados == null; t++) {
                    try { dados = get(urls.get(i), cookie, ref, 64_000_000); } catch (Exception e) { ultimo = e; }
                }
                if (dados == null) throw new IOException("Falhou no pedaço " + (i + 1) + " de " + urls.size() + ": " + ultimo.getMessage());
                if (chaves.get(i) != null) {
                    Cipher c = Cipher.getInstance("AES/CBC/PKCS5Padding");
                    c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(chaves.get(i), "AES"), new IvParameterSpec(ivs.get(i)));
                    dados = c.doFinal(dados);
                }
                out.write(dados);
                o.progresso((i + 1) * 100 / urls.size());
            }
        }
        return mapa ? "mp4" : "ts";
    }

    private static byte[] hex(String s) {
        if (s.startsWith("0x") || s.startsWith("0X")) s = s.substring(2);
        while (s.length() < 32) s = "0" + s;
        byte[] r = new byte[16];
        for (int i = 0; i < 16; i++) r[i] = (byte) Integer.parseInt(s.substring(i * 2, i * 2 + 2), 16);
        return r;
    }

    // ------------------------------------------------------------ rede
    static String resolver(String base, String rel) {
        try { return URI.create(base).resolve(rel).toString(); } catch (Exception e) { return rel; }
    }

    private static HttpURLConnection abrir(String url, String cookie, String ref) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000); c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Accept", "*/*");
        c.setRequestProperty("Accept-Language", "pt-BR,pt;q=0.9,en;q=0.5");
        if (ref != null) c.setRequestProperty("Referer", ref);
        if (cookie != null && !cookie.isEmpty() && url.startsWith("https://") && ref != null && sameSite(url, ref)) c.setRequestProperty("Cookie", cookie);
        int cod = c.getResponseCode();
        if (cod != 200) { c.disconnect(); throw new IOException("O servidor respondeu " + cod + " (" + URI.create(url).getHost() + ")"); }
        return c;
    }

    private static boolean sameSite(String a, String b) {
        try { String x = URI.create(a).getHost(), y = URI.create(b).getHost(); return x != null && y != null && x.equals(y); } catch (Exception e) { return false; }
    }

    static byte[] get(String url, String cookie, String ref, int max) throws IOException {
        HttpURLConnection c = abrir(url, cookie, ref);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[32768]; int n;
            while ((n = in.read(buf)) > 0) { b.write(buf, 0, n); if (b.size() > max) throw new IOException("Resposta grande demais"); }
            return b.toByteArray();
        } finally { c.disconnect(); }
    }

    static void direto(String url, String cookie, String ref, File saida, Ouvinte o) throws IOException {
        HttpURLConnection c = abrir(url, cookie, ref);
        long total = c.getContentLengthLong();
        try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(saida)) {
            byte[] buf = new byte[65536]; int n; long lido = 0; int ult = -1;
            while ((n = in.read(buf)) > 0) {
                if (o.cancelado()) throw new IOException("Cancelado");
                out.write(buf, 0, n); lido += n;
                if (total > 0) { int p = (int) (lido * 100 / total); if (p != ult) { ult = p; o.progresso(p); } }
            }
        } finally { c.disconnect(); }
    }
}
