package br.lancador.app;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * WebSocket mínimo (1.6), sem bibliotecas, para a conversa ao vivo com o Gemini: só wss, texto e binário (os dois
 * entregues como texto), ping e pong, fechar. Uma linha lê (ler), qualquer linha escreve (mandar, sincronizado).
 */
final class Soquete {
    interface Ouvinte { void mensagem(String t); void fechou(int codigo, String motivo); }

    private final SSLSocket s;
    private final OutputStream out;
    private final DataInputStream in;
    private final SecureRandom rnd = new SecureRandom();
    private volatile boolean aberto = true;

    Soquete(String endereco) throws IOException {
        URI u = URI.create(endereco);
        String host = u.getHost();
        SSLSocket t = (SSLSocket) SSLSocketFactory.getDefault().createSocket(host, u.getPort() > 0 ? u.getPort() : 443);
        t.setSoTimeout(0);
        t.startHandshake();
        if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(host, t.getSession())) { t.close(); throw new IOException("certificado não confere"); }
        s = t;
        out = s.getOutputStream();
        in = new DataInputStream(new java.io.BufferedInputStream(s.getInputStream(), 65536));
        byte[] k = new byte[16];
        rnd.nextBytes(k);
        String caminho = u.getRawPath() + (u.getRawQuery() == null ? "" : "?" + u.getRawQuery());
        String pedido = "GET " + caminho + " HTTP/1.1\r\nHost: " + host + "\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
                + "Sec-WebSocket-Key: " + Base64.getEncoder().encodeToString(k) + "\r\nSec-WebSocket-Version: 13\r\n\r\n";
        out.write(pedido.getBytes(StandardCharsets.US_ASCII));
        out.flush();
        String primeira = linha();
        if (primeira == null || !primeira.contains(" 101")) {
            StringBuilder resto = new StringBuilder();
            String l;
            while ((l = linha()) != null && !l.isEmpty()) resto.append(l).append('\n');
            fechar();
            throw new IOException("o servidor não aceitou a conversa (" + primeira + ")");
        }
        String l;
        while ((l = linha()) != null && !l.isEmpty()) { /* cabeçalhos */ }
    }

    private String linha() throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) != -1) {
            if (c == '\n') break;
            if (c != '\r') b.write(c);
        }
        if (c == -1 && b.size() == 0) return null;
        return b.toString("UTF-8");
    }

    boolean aberto() { return aberto; }

    synchronized void mandar(String t) throws IOException { quadro(1, t.getBytes(StandardCharsets.UTF_8)); }

    private synchronized void quadro(int op, byte[] p) throws IOException {
        if (!aberto) throw new IOException("fechado");
        ByteArrayOutputStream f = new ByteArrayOutputStream(p.length + 14);
        f.write(0x80 | op);
        if (p.length < 126) f.write(0x80 | p.length);
        else if (p.length < 65536) { f.write(0x80 | 126); f.write(p.length >> 8); f.write(p.length); }
        else { f.write(0x80 | 127); for (int k = 7; k >= 0; k--) f.write((int) ((long) p.length >> (8 * k))); }
        byte[] m = new byte[4];
        rnd.nextBytes(m);
        f.write(m);
        byte[] x = new byte[p.length];
        for (int k = 0; k < p.length; k++) x[k] = (byte) (p[k] ^ m[k & 3]);
        f.write(x);
        out.write(f.toByteArray());
        out.flush();
    }

    /** Lê até fechar (chamar numa linha própria). */
    void ler(Ouvinte o) {
        ByteArrayOutputStream junta = new ByteArrayOutputStream();
        try {
            while (aberto) {
                int b0 = in.readUnsignedByte(), b1 = in.readUnsignedByte();
                int op = b0 & 0x0f;
                boolean fim = (b0 & 0x80) != 0;
                long n = b1 & 0x7f;
                if (n == 126) n = in.readUnsignedShort();
                else if (n == 127) n = in.readLong();
                byte[] mask = null;
                if ((b1 & 0x80) != 0) { mask = new byte[4]; in.readFully(mask); }
                if (n > 64L * 1024 * 1024) throw new IOException("mensagem grande demais");
                byte[] p = new byte[(int) n];
                in.readFully(p);
                if (mask != null) for (int k = 0; k < p.length; k++) p[k] ^= mask[k & 3];
                if (op == 8) {
                    int cod = p.length >= 2 ? ((p[0] & 0xff) << 8) | (p[1] & 0xff) : 1005;
                    String motivo = p.length > 2 ? new String(p, 2, p.length - 2, StandardCharsets.UTF_8) : "";
                    try { quadro(8, new byte[0]); } catch (Exception e) { /* nada */ }
                    aberto = false;
                    o.fechou(cod, motivo);
                    fecharSocket();
                    return;
                }
                if (op == 9) { quadro(10, p); continue; }
                if (op == 10) continue;
                junta.write(p);
                if (fim) {
                    o.mensagem(junta.toString("UTF-8"));
                    junta.reset();
                }
            }
        } catch (Exception e) {
            if (aberto) { aberto = false; o.fechou(1006, e.getMessage() == null ? "a conexão caiu" : e.getMessage()); }
        }
        fecharSocket();
    }

    void fechar() {
        if (aberto) try { quadro(8, new byte[]{0x03, (byte) 0xe8}); } catch (Exception e) { /* nada */ }
        aberto = false;
        fecharSocket();
    }

    private void fecharSocket() { try { s.close(); } catch (Exception e) { /* nada */ } }
}
