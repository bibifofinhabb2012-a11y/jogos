package br.tarotacessivel.app;

import android.content.Context;
import android.net.wifi.WifiManager;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;

/**
 * Celular como baralho do computador (versão 1.23): a parte do Wi-Fi e os arquivos da sincronia.
 * Achar o computador: manda "ANIMA-BUSCA 1" por UDP (porta 47831) para a rede; o Ânima do computador responde
 * "ANIMA-AQUI 1 porta nome". Conectar: TCP, linha "ANIMA 1 hash nome"; o computador responde "ANIMA-OK 1 nome" ou
 * "ANIMA-NAO codigo". Depois, uma mensagem JSON por linha, nos dois sentidos (quem entende é web/remoto.js).
 * Respostas à página: window.remotoAchou(lista), window.remotoEstado(qual, texto), window.remotoChegou(linha).
 * Sincronia: remotoManifesto (baralhos, arquivos com data e tamanho, apagados), remotoInfo, remotoLer, remotoEscrever,
 * remotoApagar, remotoApagados.
 */
class Remoto {
    static final int PORTA = 47830, PORTA_BUSCA = 47831;
    private final MainActivity tela;
    private volatile Socket sock;
    private volatile OutputStream saida;
    private final Object travaSaida = new Object();

    Remoto(MainActivity tela) { this.tela = tela; }

    // ---------- achar o computador ----------

    void buscar() {
        new Thread(() -> {
            JSONArray achados = new JSONArray();
            Set<String> vistos = new HashSet<>();
            WifiManager.MulticastLock trava = null;
            try (DatagramSocket ds = new DatagramSocket()) {
                try {
                    WifiManager wm = (WifiManager) tela.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                    if (wm != null) { trava = wm.createMulticastLock("anima-busca"); trava.acquire(); }
                } catch (Exception e) { /* sem trava */ }
                ds.setBroadcast(true);
                ds.setSoTimeout(400);
                byte[] msg = "ANIMA-BUSCA 1".getBytes(StandardCharsets.UTF_8);
                long fim = System.currentTimeMillis() + 2000;
                int vezes = 0;
                while (System.currentTimeMillis() < fim) {
                    if (vezes++ < 3) for (InetAddress a : enderecos()) {
                        try { ds.send(new DatagramPacket(msg, msg.length, a, PORTA_BUSCA)); } catch (Exception e) { /* rede */ }
                    }
                    try {
                        byte[] buf = new byte[512];
                        DatagramPacket p = new DatagramPacket(buf, buf.length);
                        ds.receive(p);
                        String t = new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8).trim();
                        if (!t.startsWith("ANIMA-AQUI 1 ")) continue;
                        String[] partes = t.split(" ", 4);
                        String ip = p.getAddress().getHostAddress();
                        if (!vistos.add(ip)) continue;
                        achados.put(new JSONObject().put("ip", ip).put("porta", Integer.parseInt(partes[2])).put("nome", partes.length > 3 ? partes[3] : "computador"));
                    } catch (java.net.SocketTimeoutException e) { /* espera mais */ }
                }
            } catch (Exception e) { /* sem rede */ }
            finally { try { if (trava != null) trava.release(); } catch (Exception e) { /* nada */ } }
            tela.js("window.remotoAchou && window.remotoAchou(" + JSONObject.quote(achados.toString()) + ")");
        }).start();
    }

    private static Set<InetAddress> enderecos() {
        Set<InetAddress> r = new HashSet<>();
        try { r.add(InetAddress.getByName("255.255.255.255")); } catch (Exception e) { /* nada */ }
        try {
            Enumeration<NetworkInterface> it = NetworkInterface.getNetworkInterfaces();
            while (it != null && it.hasMoreElements()) {
                NetworkInterface n = it.nextElement();
                if (!n.isUp() || n.isLoopback()) continue;
                for (InterfaceAddress ia : n.getInterfaceAddresses()) {
                    if (ia.getAddress() instanceof Inet4Address && ia.getBroadcast() != null) r.add(ia.getBroadcast());
                }
            }
        } catch (Exception e) { /* nada */ }
        return r;
    }

    // ---------- conexão ----------

    void conectar(String ip, int porta, String hash, String nome) {
        desligar();
        new Thread(() -> {
            Socket s = new Socket();
            try {
                s.connect(new InetSocketAddress(ip, porta), 4000);
                s.setTcpNoDelay(true);
                s.setSoTimeout(6000);
                OutputStream out = s.getOutputStream();
                out.write(("ANIMA 1 " + hash.replaceAll("[^a-f0-9]", "") + " " + nome.replaceAll("[\\r\\n]", " ") + "\n").getBytes(StandardCharsets.UTF_8));
                out.flush();
                BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8), 1 << 16);
                String r = in.readLine();
                if (r == null || r.startsWith("ANIMA-NAO")) {
                    s.close();
                    tela.js("window.remotoEstado && window.remotoEstado(" + (r != null && r.contains("codigo") ? "'codigo'" : "'erro'") + ",'')");
                    return;
                }
                if (!r.startsWith("ANIMA-OK")) throw new Exception("resposta estranha");
                s.setSoTimeout(45000); // o computador manda ping a cada 15 s
                sock = s; saida = out;
                tela.js("window.remotoEstado && window.remotoEstado('ligou'," + JSONObject.quote(r.length() > 11 ? r.substring(11) : "") + ")");
                String linha;
                while ((linha = in.readLine()) != null) {
                    if (linha.isEmpty()) continue;
                    tela.js("window.remotoChegou && window.remotoChegou(" + JSONObject.quote(linha) + ")");
                }
                throw new Exception("o computador fechou a conexão");
            } catch (Exception e) {
                boolean estava = sock == s;
                try { s.close(); } catch (Exception x) { /* nada */ }
                if (estava) { sock = null; saida = null; tela.js("window.remotoEstado && window.remotoEstado('caiu'," + JSONObject.quote(String.valueOf(e.getMessage())) + ")"); }
                else tela.js("window.remotoEstado && window.remotoEstado('erro'," + JSONObject.quote(String.valueOf(e.getMessage())) + ")");
            }
        }).start();
    }

    void mandar(String linha) {
        final OutputStream o = saida;
        if (o == null) return;
        Baralhos.envio.execute(() -> {
            synchronized (travaSaida) {
                try { o.write((linha.replace("\n", " ") + "\n").getBytes(StandardCharsets.UTF_8)); o.flush(); }
                catch (Exception e) { try { Socket s = sock; if (s != null) s.close(); } catch (Exception x) { /* nada */ } }
            }
        });
    }

    void desligar() {
        Socket s = sock;
        sock = null; saida = null;
        if (s != null) try { s.close(); } catch (Exception e) { /* nada */ }
    }

    // ---------- arquivos da sincronia ----------

    private File raiz() { return tela.baralhos.raiz; }
    static boolean caminhoValido(String c) { return c != null && c.matches("[a-z0-9-]{1,60}/(baralho\\.json|[a-z0-9-]{1,60}\\.jpg)"); }

    String manifesto() {
        try {
            JSONObject bs = new JSONObject();
            File[] ds = raiz().listFiles();
            if (ds != null) for (File d : ds) {
                if (!d.isDirectory() || !Baralhos.idValido(d.getName()) || d.getName().startsWith("importando")) continue;
                JSONObject arqs = new JSONObject();
                File[] fs = d.listFiles();
                if (fs != null) for (File f : fs) {
                    String n = f.getName();
                    if (!f.isFile() || !caminhoValido(d.getName() + "/" + n)) continue;
                    JSONObject a = new JSONObject().put("m", f.lastModified()).put("s", f.length());
                    if (n.equals("baralho.json")) a.put("h", sha1(f));
                    arqs.put(n, a);
                }
                if (arqs.length() > 0) bs.put(d.getName(), arqs);
            }
            return new JSONObject().put("baralhos", bs).put("apagados", tela.baralhos.apagados()).toString();
        } catch (Exception e) { return "{\"baralhos\":{},\"apagados\":{}}"; }
    }

    static String sha1(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-1");
        try (InputStream in = new FileInputStream(f)) {
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : md.digest()) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    String info(String c) {
        if (!caminhoValido(c)) return "null";
        File f = new File(raiz(), c);
        if (!f.isFile()) return "null";
        try { return new JSONObject().put("m", f.lastModified()).put("s", f.length()).toString(); } catch (Exception e) { return "null"; }
    }

    String ler(String c, long off, int n) {
        if (!caminhoValido(c)) return null;
        return lerDe(new File(raiz(), c), off, n);
    }

    private static String lerDe(File f, long off, int n) {
        if (f == null || n < 0 || n > (1 << 20)) return null;
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            byte[] b = new byte[(int) Math.max(0, Math.min(n, r.length() - off))];
            r.seek(off);
            r.readFully(b);
            return Base64.encodeToString(b, Base64.NO_WRAP);
        } catch (Exception e) { return null; }
    }

    /** Escreve num .parcial; no último pedaço, troca pelo arquivo e põe a data do outro lado. Devolve os bytes escritos (-1 se falhou). */
    int escrever(String c, String b64, boolean primeiro, boolean ultimo, long m) {
        if (!caminhoValido(c)) return -1;
        return escreverEm(new File(raiz(), c), b64, primeiro, ultimo, m);
    }

    private static int escreverEm(File f, String b64, boolean primeiro, boolean ultimo, long m) {
        if (f == null) return -1;
        try {
            File p = new File(f.getParentFile(), f.getName() + ".parcial");
            f.getParentFile().mkdirs();
            byte[] b = b64 == null || b64.isEmpty() ? new byte[0] : Base64.decode(b64, Base64.DEFAULT);
            try (OutputStream out = new FileOutputStream(p, !primeiro)) { out.write(b); }
            if (ultimo) {
                if (f.exists() && !f.delete()) throw new Exception("não consegui trocar o arquivo");
                if (!p.renameTo(f)) throw new Exception("não consegui guardar");
                if (m > 0) f.setLastModified(m);
            }
            return b.length;
        } catch (Exception e) { return -1; }
    }

    /** "ID" apaga o baralho; "ID/arquivo" apaga um arquivo. Sem registrar como apagado: veio do outro lado. */
    boolean apagar(String c) {
        if (c == null) return false;
        if (Baralhos.idValido(c)) { File d = new File(raiz(), c); if (d.exists()) Baralhos.apagarTudo(d); return true; }
        if (!caminhoValido(c)) return false;
        return new File(raiz(), c).delete();
    }

    // ---------- arquivos dos perfis (versão 1.24): "ID/nome.ext" dentro de files/perfis ----------

    String perfilArquivos() {
        JSONObject r = new JSONObject();
        try {
            File[] ds = tela.perfis.raiz.listFiles();
            if (ds != null) for (File d : ds) {
                if (!d.isDirectory() || !Perfis.idValido(d.getName())) continue;
                File[] fs = d.listFiles();
                if (fs != null) for (File f : fs) {
                    if (!f.isFile() || !f.getName().matches(Perfis.NOME_ARQ)) continue;
                    r.put(d.getName() + "/" + f.getName(), new JSONObject().put("m", f.lastModified()).put("s", f.length()));
                }
            }
        } catch (Exception e) { /* o que deu */ }
        return r.toString();
    }

    String perfilInfo(String c) {
        File f = c == null ? null : tela.perfis.arquivo(c);
        if (f == null || !f.isFile()) return "null";
        try { return new JSONObject().put("m", f.lastModified()).put("s", f.length()).toString(); } catch (Exception e) { return "null"; }
    }

    String perfilLer(String c, long off, int n) { return c == null ? null : lerDe(tela.perfis.arquivo(c), off, n); }

    int perfilEscrever(String c, String b64, boolean primeiro, boolean ultimo, long m) {
        File f = c == null ? null : tela.perfis.arquivo(c);
        if (f == null) return -1;
        f.getParentFile().mkdirs();
        return escreverEm(f, b64, primeiro, ultimo, m);
    }
}
