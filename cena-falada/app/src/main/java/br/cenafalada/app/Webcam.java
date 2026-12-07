package br.cenafalada.app;

import android.content.Context;
import android.graphics.ImageFormat;
import android.graphics.Rect;
import android.graphics.YuvImage;
import android.net.wifi.WifiManager;
import android.os.Build;

import androidx.camera.core.ImageProxy;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

/**
 * Celular como webcam do computador. O programa Cena Falada PC procura o celular na rede
 * (UDP 47821, "CENA-BUSCA" → "CENA-AQUI 1 porta nome"), conecta por TCP (47820) e recebe quadros JPEG.
 * Conversa: o PC manda "CENA-WEBCAM 1 nome-do-pc\n", o celular responde "CENA-OK 1 nome-do-celular\n".
 * Cada quadro: 'C' 'F', giro (0 a 3, vezes 90° no sentido do relógio para ficar de pé), opções (bit 0: preencher
 * cortando as bordas; sem ele, imagem inteira com faixas), tamanho do JPEG (4 bytes, big-endian) e o JPEG.
 * A câmera é a do Gravador: ele chama quadro() com cada imagem da análise (YUV).
 */
final class Webcam {
    static final int PORTA = 47820, PORTA_BUSCA = 47821;
    private final MainActivity tela;
    private volatile boolean ligada;
    private ServerSocket servidor;
    private DatagramSocket busca;
    private volatile Socket cliente;
    private volatile String nomePc = "";
    private WifiManager.MulticastLock trava;
    private WifiManager.WifiLock travaWifi;
    private int porta = PORTA;

    // quadro esperando para ir (só o mais novo: se a rede atrasar, os velhos são descartados)
    private final Object vez = new Object();
    private byte[] pendente;
    private int pendenteTam, pendenteGiro;
    private boolean enviando;
    private final Saida jpg = new Saida();
    private byte[] nv21, planoU, planoV;
    volatile int qualidade = 75;
    volatile boolean preencher = true;
    private volatile int enviados, descartados;
    private volatile long bytes;

    Webcam(MainActivity tela) { this.tela = tela; }

    boolean ligada() { return ligada; }
    boolean conectada() { return cliente != null; }

    /** Abre o servidor e a resposta à busca. Avisa a página por window.webcamEstado(json). */
    synchronized void ligar() {
        if (ligada) { estado(); return; }
        ligada = true;
        try {
            WifiManager w = (WifiManager) tela.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (w != null) {
                trava = w.createMulticastLock("cena-webcam"); trava.setReferenceCounted(false); trava.acquire();
                travaWifi = w.createWifiLock(Build.VERSION.SDK_INT >= 29 ? WifiManager.WIFI_MODE_FULL_LOW_LATENCY : WifiManager.WIFI_MODE_FULL_HIGH_PERF, "cena-webcam");
                travaWifi.setReferenceCounted(false); travaWifi.acquire();
            }
        } catch (Exception e) { /* sem trava, a busca pode falhar com a tela apagada */ }
        new Thread(this::aceitar, "webcam-servidor").start();
        new Thread(this::responderBusca, "webcam-busca").start();
        new Thread(this::enviar, "webcam-envio").start();
        new Thread(this::medir, "webcam-medida").start();
    }

    synchronized void desligar() {
        if (!ligada) return;
        ligada = false;
        fechar(cliente); cliente = null;
        try { if (servidor != null) servidor.close(); } catch (Exception e) { /* nada */ }
        try { if (busca != null) busca.close(); } catch (Exception e) { /* nada */ }
        servidor = null; busca = null;
        try { if (trava != null) trava.release(); } catch (Exception e) { /* nada */ }
        try { if (travaWifi != null) travaWifi.release(); } catch (Exception e) { /* nada */ }
        trava = null; travaWifi = null;
        synchronized (vez) { pendente = null; vez.notifyAll(); }
    }

    private void aceitar() {
        try {
            servidor = new ServerSocket();
            servidor.setReuseAddress(true);
            try { servidor.bind(new InetSocketAddress(PORTA)); porta = PORTA; }
            catch (Exception e) { servidor.bind(new InetSocketAddress(0)); porta = servidor.getLocalPort(); }
            estado();
            while (ligada) {
                Socket s = servidor.accept();
                new Thread(() -> conversar(s), "webcam-conversa").start();
            }
        } catch (Exception e) {
            if (ligada) erro("Não consegui abrir a conexão para o computador: " + e.getMessage());
        }
    }

    private void conversar(Socket s) {
        try {
            s.setTcpNoDelay(true);
            s.setSoTimeout(5000);
            s.setSendBufferSize(512 * 1024);
            BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            String linha = r.readLine();
            if (linha == null || !linha.startsWith("CENA-WEBCAM ")) { fechar(s); return; }
            String[] p = linha.split(" ", 3);
            String nome = p.length > 2 ? p[2].trim() : "computador";
            OutputStream o = s.getOutputStream();
            o.write(("CENA-OK 1 " + nomeDoCelular() + "\n").getBytes(StandardCharsets.UTF_8));
            o.flush();
            // um computador por vez: o novo toma o lugar
            Socket antigo = cliente;
            cliente = s; nomePc = nome;
            if (antigo != null) fechar(antigo);
            enviados = 0; descartados = 0; bytes = 0;
            estado();
            s.setSoTimeout(0);
            // o PC só fala para manter a conexão; fim da leitura = desconectou
            while (r.readLine() != null) { /* nada */ }
        } catch (Exception e) {
            // caiu
        }
        boolean eraEste = cliente == s;
        fechar(s);
        if (eraEste) { cliente = null; estado(); }
    }

    private void responderBusca() {
        try {
            busca = new DatagramSocket(null);
            busca.setReuseAddress(true);
            busca.setBroadcast(true);
            busca.bind(new InetSocketAddress(PORTA_BUSCA));
            byte[] b = new byte[512];
            while (ligada) {
                DatagramPacket d = new DatagramPacket(b, b.length);
                busca.receive(d);
                String m = new String(d.getData(), 0, d.getLength(), StandardCharsets.UTF_8);
                if (!m.startsWith("CENA-BUSCA")) continue;
                byte[] r = ("CENA-AQUI 1 " + porta + " " + nomeDoCelular()).getBytes(StandardCharsets.UTF_8);
                busca.send(new DatagramPacket(r, r.length, d.getAddress(), d.getPort()));
            }
        } catch (Exception e) {
            if (ligada) erro("O computador não vai conseguir achar o celular sozinho (" + e.getMessage() + "). Digite o endereço no programa do computador.");
        }
    }

    /** Chamado pelo Gravador, na fila da análise, com cada imagem da câmera. Não fecha a imagem. */
    void quadro(ImageProxy img) {
        if (cliente == null) return;
        synchronized (vez) {
            if (enviando) { descartados++; return; } // ainda mandando o anterior: a rede não deu conta, pula este
        }
        try {
            if (img.getFormat() != ImageFormat.YUV_420_888) return;
            int w = img.getWidth() & ~1, h = img.getHeight() & ~1;
            byte[] d = paraNv21(img, w, h);
            jpg.reset();
            new YuvImage(d, ImageFormat.NV21, w, h, null).compressToJpeg(new Rect(0, 0, w, h), qualidade, jpg);
            int giro = ((img.getImageInfo().getRotationDegrees() % 360) + 360) % 360 / 90;
            synchronized (vez) {
                if (pendente == null || pendente.length < jpg.size()) pendente = new byte[jpg.size() + 32 * 1024];
                System.arraycopy(jpg.dados(), 0, pendente, 0, jpg.size());
                pendenteTam = jpg.size(); pendenteGiro = giro;
                vez.notifyAll();
            }
        } catch (Exception e) { /* quadro ruim: o próximo vem */ }
    }

    private byte[] paraNv21(ImageProxy img, int w, int h) {
        int tam = w * h + w * h / 2;
        if (nv21 == null || nv21.length != tam) nv21 = new byte[tam];
        ImageProxy.PlaneProxy[] pl = img.getPlanes();
        // Y
        ByteBuffer y = pl[0].getBuffer(); int ys = pl[0].getRowStride();
        y.rewind();
        if (ys == w) y.get(nv21, 0, w * h);
        else for (int l = 0; l < h; l++) { y.position(l * ys); y.get(nv21, l * w, w); }
        // V e U intercalados (NV21: V primeiro)
        ByteBuffer u = pl[1].getBuffer(), v = pl[2].getBuffer();
        int us = pl[1].getRowStride(), up = pl[1].getPixelStride(), vs = pl[2].getRowStride(), vp = pl[2].getPixelStride();
        u.rewind(); v.rewind();
        if (planoU == null || planoU.length < u.remaining()) planoU = new byte[u.remaining()];
        if (planoV == null || planoV.length < v.remaining()) planoV = new byte[v.remaining()];
        int nu = u.remaining(), nvv = v.remaining();
        u.get(planoU, 0, nu); v.get(planoV, 0, nvv);
        int o = w * h, cw = w / 2, ch = h / 2;
        for (int l = 0; l < ch; l++) {
            int bu = l * us, bv = l * vs;
            for (int c = 0; c < cw; c++) {
                int iv = bv + c * vp, iu = bu + c * up;
                nv21[o++] = iv < nvv ? planoV[iv] : (byte) 128;
                nv21[o++] = iu < nu ? planoU[iu] : (byte) 128;
            }
        }
        // o guia lê a mesma imagem depois (toBitmap): devolve os planos ao começo
        y.rewind(); u.rewind(); v.rewind();
        return nv21;
    }

    private void enviar() {
        byte[] meu = new byte[0];
        byte[] cab = new byte[8];
        while (ligada) {
            int tam, giro;
            synchronized (vez) {
                while (ligada && (pendente == null || pendenteTam == 0)) {
                    enviando = false;
                    try { vez.wait(500); } catch (InterruptedException e) { return; }
                }
                if (!ligada) return;
                if (meu.length < pendenteTam) meu = new byte[pendente.length];
                System.arraycopy(pendente, 0, meu, 0, pendenteTam);
                tam = pendenteTam; giro = pendenteGiro;
                pendenteTam = 0;
                enviando = true;
            }
            Socket s = cliente;
            if (s == null) continue;
            try {
                cab[0] = 'C'; cab[1] = 'F'; cab[2] = (byte) giro; cab[3] = (byte) (preencher ? 1 : 0);
                cab[4] = (byte) (tam >>> 24); cab[5] = (byte) (tam >>> 16); cab[6] = (byte) (tam >>> 8); cab[7] = (byte) tam;
                OutputStream o = s.getOutputStream();
                o.write(cab); o.write(meu, 0, tam); o.flush();
                enviados++; bytes += tam + 8;
            } catch (Exception e) {
                if (cliente == s) { cliente = null; fechar(s); estado(); }
            }
        }
    }

    /** A cada 2 s: quadros por segundo e taxa, para a página contar quando perguntarem. */
    private void medir() {
        while (ligada) {
            try { Thread.sleep(2000); } catch (InterruptedException e) { return; }
            if (cliente == null) continue;
            int q = enviados, pul = descartados; long by = bytes;
            enviados = 0; descartados = 0; bytes = 0;
            try {
                JSONObject j = new JSONObject().put("qps", q / 2.0).put("pulados", pul / 2.0).put("mbps", by * 8 / 2.0 / 1e6);
                tela.js("window.webcamMedida && window.webcamMedida(" + j + ")");
            } catch (Exception e) { /* nada */ }
        }
    }

    private void estado() {
        try {
            JSONObject j = new JSONObject().put("ligada", ligada).put("conectada", cliente != null).put("pc", nomePc)
                    .put("enderecos", enderecos()).put("porta", porta).put("nome", nomeDoCelular());
            tela.js("window.webcamEstado && window.webcamEstado(" + j + ")");
        } catch (Exception e) { /* nada */ }
    }

    private void erro(String t) {
        tela.js("window.webcamErro && window.webcamErro(" + JSONObject.quote(t) + ")");
    }

    /** Endereços IPv4 deste celular na rede (Wi-Fi ou roteador do próprio celular). */
    static JSONArray enderecos() {
        JSONArray a = new JSONArray();
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!n.isUp() || n.isLoopback()) continue;
                String nome = n.getName();
                if (nome.startsWith("rmnet") || nome.startsWith("ccmni") || nome.startsWith("dummy") || nome.startsWith("tun")) continue;
                for (InetAddress e : Collections.list(n.getInetAddresses()))
                    if (e instanceof Inet4Address && !e.isLoopbackAddress()) a.put(e.getHostAddress());
            }
        } catch (Exception e) { /* nada */ }
        return a;
    }

    static String nomeDoCelular() {
        String m = Build.MODEL == null ? "celular" : Build.MODEL.trim();
        return m.replace('\n', ' ');
    }

    /** ByteArrayOutputStream que deixa ler o próprio vetor, sem copiar. */
    private static final class Saida extends ByteArrayOutputStream {
        Saida() { super(256 * 1024); }
        byte[] dados() { return buf; }
    }

    private static void fechar(Socket s) {
        if (s == null) return;
        try { s.close(); } catch (Exception e) { /* nada */ }
    }
}
