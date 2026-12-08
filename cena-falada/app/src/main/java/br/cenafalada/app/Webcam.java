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
import java.io.File;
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
 *
 * Versão 2 (modo estúdio, Linear Video 3.0): o PC manda "CENA-WEBCAM 2 nome". Aí o computador comanda a câmera:
 * cada linha "R {i, m, a}" chama o método m da Ponte (só os da câmera, em METODOS) com os argumentos a, e a resposta
 * volta num pacote 'J' {i, r}. Os avisos que a câmera mandaria à página (window.cameraPronta, guia, gravacaoTerminou...)
 * vão para o computador em pacotes 'J' {f, s} (s = os argumentos, como estavam no JavaScript) e não para a página.
 * Arquivos gravados: "R {i, m: '_arquivo', a: [caminho]}" → 'A' {i, nome, tamanho}, pedaços 'B', fim 'Z' {i, ok}.
 * Todo pacote tem 8 bytes de cabeçalho: 'C', tipo, dois bytes livres (giro e opções no 'F'), tamanho (4 bytes, big-endian).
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

    // ---------- modo estúdio (versão 2) ----------
    private volatile boolean remoto;
    private final Object escrita = new Object();
    private final java.util.concurrent.ExecutorService chamadas = java.util.concurrent.Executors.newSingleThreadExecutor();
    /** Métodos da Ponte que o computador pode chamar: só os da câmera, do controle e de apagar o que já foi copiado. */
    private static final java.util.Set<String> METODOS = new java.util.HashSet<>(java.util.Arrays.asList(
            "abrirCamera", "fecharCamera", "diagnosticoCamera", "cameraModoNormal", "configurarCamera", "opcoesCamera",
            "ajustarCamera", "luzDaTela", "gravar", "pausarGravacao", "continuarGravacao", "pararGravacao", "tempoGravado",
            "tirarFoto", "imagemCamera", "focarEm", "zoomAgora", "capturarControle", "aprenderBotao", "apagarGravacao",
            "escurecerTela", "vibrar",
            // a live sai do próprio celular (câmera e microfone dele); o computador só comanda e ouve os avisos
            "comecarLive", "pararLive", "estadoLive", "liveAtiva", "microfoneMudo", "trocarCameraLive", "lanternaLive", "filtroLive",
            "lerComentarios", "pararComentarios"));
    /** Avisos da câmera que vão para o computador no modo estúdio. */
    private static final java.util.Set<String> AVISOS = new java.util.HashSet<>(java.util.Arrays.asList(
            "cameraPronta", "cameraAviso", "imagemRecusada", "semGuia", "fotoTirada", "gravacaoComecou", "gravacaoTerminou",
            "guia", "telaApagou", "telaVoltou", "botaoControle", "botaoAprendido",
            "aoVivoTaxa", "aoVivoEvento", "aoVivoTerminou", "comentario", "comentariosEstado", "aoVivoPublico"));
    private static final java.util.regex.Pattern CHAMADA = java.util.regex.Pattern.compile("^window\\.(\\w+) && window\\.\\1\\((.*)\\)$", java.util.regex.Pattern.DOTALL);

    Webcam(MainActivity tela) { this.tela = tela; }

    boolean remoto() { return remoto && cliente != null; }

    /** Chamado pelo MainActivity.js: no modo estúdio, aviso da câmera vai para o computador. true = já foi. */
    boolean encaminhar(String codigo) {
        if (!remoto()) return false;
        java.util.regex.Matcher m = CHAMADA.matcher(codigo.trim());
        if (!m.matches() || !AVISOS.contains(m.group(1))) return false;
        try { pacote('J', new JSONObject().put("f", m.group(1)).put("s", m.group(2)).toString().getBytes(StandardCharsets.UTF_8)); }
        catch (Exception e) { /* conexão caiu: o computador some */ }
        return true;
    }

    /** Manda um pacote inteiro de uma vez (os quadros, as respostas e os arquivos se revezam sem se misturar). */
    private void pacote(char tipo, byte[] dados) throws Exception { pacote(tipo, dados, 0, dados.length, 0, 0); }
    private void pacote(char tipo, byte[] dados, int de, int tam, int b2, int b3) throws Exception {
        Socket s = cliente;
        if (s == null) throw new Exception("sem computador");
        byte[] cab = {'C', (byte) tipo, (byte) b2, (byte) b3, (byte) (tam >>> 24), (byte) (tam >>> 16), (byte) (tam >>> 8), (byte) tam};
        synchronized (escrita) {
            OutputStream o = s.getOutputStream();
            o.write(cab); o.write(dados, de, tam); o.flush();
        }
    }

    /** Uma linha "R {...}" do computador: chama a Ponte e devolve a resposta. */
    private void chamar(String json) {
        chamadas.execute(() -> {
            int id = 0;
            Object r = null;
            try {
                JSONObject o = new JSONObject(json);
                id = o.optInt("i");
                String m = o.optString("m");
                JSONArray a = o.optJSONArray("a");
                if (a == null) a = new JSONArray();
                if ("_arquivo".equals(m)) { mandarArquivo(id, a.optString(0)); return; }
                if ("_receber".equals(m)) { receber(id, a); return; }
                if ("_processar".equals(m)) { processar(id, a.optString(0)); return; }
                if ("_limpar".equals(m)) { apagar(pastaEstudio()); pacote('J', new JSONObject().put("i", id).put("r", true).toString().getBytes(StandardCharsets.UTF_8)); return; }
                if (!METODOS.contains(m)) throw new Exception("método não permitido: " + m);
                java.lang.reflect.Method met = null;
                for (java.lang.reflect.Method x : Ponte.class.getMethods()) if (x.getName().equals(m) && x.getParameterTypes().length == a.length()) met = x;
                if (met == null) throw new Exception("método desconhecido: " + m);
                Class<?>[] tipos = met.getParameterTypes();
                Object[] args = new Object[tipos.length];
                for (int k = 0; k < tipos.length; k++) {
                    Class<?> t = tipos[k];
                    if (t == boolean.class) args[k] = a.optBoolean(k);
                    else if (t == int.class) args[k] = a.optInt(k);
                    else if (t == long.class) args[k] = a.optLong(k);
                    else if (t == float.class) args[k] = (float) a.optDouble(k);
                    else if (t == double.class) args[k] = a.optDouble(k);
                    else args[k] = a.isNull(k) ? "" : a.optString(k);
                }
                // a webcam (modo antigo) não vale no estúdio: a câmera grava de verdade
                if ("configurarCamera".equals(m)) { JSONObject c = new JSONObject(String.valueOf(args[0])); c.put("webcam", false); args[0] = c.toString(); }
                r = met.invoke(tela.ponte, args);
                JSONObject resp = new JSONObject().put("i", id);
                if (r != null) resp.put("r", r);
                pacote('J', resp.toString().getBytes(StandardCharsets.UTF_8));
            } catch (Throwable e) {
                Throwable c = e instanceof java.lang.reflect.InvocationTargetException && e.getCause() != null ? e.getCause() : e;
                try { pacote('J', new JSONObject().put("i", id).put("erro", String.valueOf(c.getMessage())).toString().getBytes(StandardCharsets.UTF_8)); }
                catch (Exception x) { /* caiu */ }
            }
        });
    }

    // ---------- processar pelo celular (computadores mais fracos): recorte da pessoa e máscaras no rosto ----------

    /** Pasta dos arquivos que o computador manda e do que o celular devolve (apagada em "_limpar"). */
    private File pastaEstudio() {
        File base = tela.getExternalFilesDir(null);
        File f = new File(base != null ? base : tela.getFilesDir(), "estudio");
        f.mkdirs();
        return f;
    }

    private static void apagar(File f) {
        File[] filhos = f.listFiles();
        if (filhos != null) for (File x : filhos) apagar(x);
        f.delete();
    }

    /** Um pedaço de arquivo do computador: a = [nome, base64, primeiro, ultimo]. Responde com o caminho no celular. */
    private void receber(int id, JSONArray a) throws Exception {
        String nome = new File(a.optString(0)).getName().replaceAll("[^\\w.\\- ]", "_");
        if (nome.isEmpty() || nome.startsWith(".")) throw new Exception("nome de arquivo estranho");
        File f = new File(pastaEstudio(), nome);
        byte[] b = android.util.Base64.decode(a.optString(1), android.util.Base64.DEFAULT);
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(f, !a.optBoolean(2))) { o.write(b); }
        pacote('J', new JSONObject().put("i", id).put("r", f.getAbsolutePath()).toString().getBytes(StandardCharsets.UTF_8));
    }

    private androidx.media3.transformer.Transformer processando;

    /**
     * Faz um projeto pequeno (um clipe com o fundo e a máscara) com o mesmo Exportador da página e devolve o caminho
     * do vídeo pronto. O progresso vai em avisos "estudioAndar" (0 a 100). Um por vez.
     */
    private void processar(int id, String json) {
        android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        h.post(() -> {
            try {
                if (processando != null) throw new Exception("o celular já está processando outro clipe");
                JSONObject p = new JSONObject(json);
                androidx.media3.transformer.Composition comp = Exportador.montar(tela, p, 0);
                File saida = new File(pastaEstudio(), "pronto-" + id + ".mp4");
                if (saida.exists()) saida.delete();
                final androidx.media3.transformer.Transformer[] t = new androidx.media3.transformer.Transformer[1];
                t[0] = new androidx.media3.transformer.Transformer.Builder(tela)
                        .setVideoMimeType(androidx.media3.common.MimeTypes.VIDEO_H264)
                        .setAudioMimeType(androidx.media3.common.MimeTypes.AUDIO_AAC)
                        .addListener(new androidx.media3.transformer.Transformer.Listener() {
                            @Override public void onCompleted(androidx.media3.transformer.Composition c, androidx.media3.transformer.ExportResult r) {
                                processando = null;
                                responder(id, saida.getAbsolutePath(), null);
                            }
                            @Override public void onError(androidx.media3.transformer.Composition c, androidx.media3.transformer.ExportResult r, androidx.media3.transformer.ExportException e) {
                                processando = null;
                                responder(id, null, e.getMessage() + (e.getCause() != null ? " (" + e.getCause().getMessage() + ")" : ""));
                            }
                        })
                        .build();
                processando = t[0];
                t[0].start(comp, saida.getAbsolutePath());
                androidx.media3.transformer.ProgressHolder ph = new androidx.media3.transformer.ProgressHolder();
                h.postDelayed(new Runnable() {
                    @Override public void run() {
                        if (processando != t[0]) return;
                        if (t[0].getProgress(ph) == androidx.media3.transformer.Transformer.PROGRESS_STATE_AVAILABLE) {
                            try { pacote('J', new JSONObject().put("f", "estudioAndar").put("s", String.valueOf(ph.progress)).toString().getBytes(StandardCharsets.UTF_8)); }
                            catch (Exception e) { /* caiu */ }
                        }
                        h.postDelayed(this, 1000);
                    }
                }, 1000);
            } catch (Exception e) {
                processando = null;
                responder(id, null, String.valueOf(e.getMessage()));
            }
        });
    }

    private void responder(int id, Object r, String erro) {
        new Thread(() -> {
            try {
                JSONObject o = new JSONObject().put("i", id);
                if (erro != null) o.put("erro", erro); else o.put("r", r);
                pacote('J', o.toString().getBytes(StandardCharsets.UTF_8));
            } catch (Exception e) { /* caiu */ }
        }).start();
    }

    /** Manda ao computador um arquivo gravado pelo próprio app (nunca de fora das pastas do app). */
    private void mandarArquivo(int id, String caminho) {
        try {
            File f = new File(caminho).getCanonicalFile();
            File ext = tela.getExternalFilesDir(null), dentro = tela.getFilesDir();
            boolean ok = (ext != null && f.getPath().startsWith(ext.getCanonicalPath())) || f.getPath().startsWith(dentro.getCanonicalPath());
            if (!ok || !f.isFile()) throw new Exception("arquivo fora do app ou sumiu");
            pacote('A', new JSONObject().put("i", id).put("nome", f.getName()).put("tamanho", f.length()).toString().getBytes(StandardCharsets.UTF_8));
            byte[] b = new byte[256 * 1024];
            try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
                int n;
                while ((n = in.read(b)) > 0) pacote('B', b, 0, n, 0, 0);
            }
            pacote('Z', new JSONObject().put("i", id).put("ok", true).toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            try { pacote('Z', new JSONObject().put("i", id).put("ok", false).put("erro", String.valueOf(e.getMessage())).toString().getBytes(StandardCharsets.UTF_8)); }
            catch (Exception x) { /* caiu */ }
        }
    }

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
            boolean v2 = p.length > 1 && p[1].trim().equals("2");
            OutputStream o = s.getOutputStream();
            o.write(("CENA-OK " + (v2 ? 2 : 1) + " " + nomeDoCelular() + "\n").getBytes(StandardCharsets.UTF_8));
            o.flush();
            // um computador por vez: o novo toma o lugar
            Socket antigo = cliente;
            boolean eraRemoto = remoto;
            cliente = s; nomePc = nome; remoto = v2;
            if (antigo != null) fechar(antigo);
            if (eraRemoto && !v2) tela.gravador.fechar();
            enviados = 0; descartados = 0; bytes = 0;
            estado();
            s.setSoTimeout(0);
            // v1: o PC só fala para manter a conexão. v2: também manda os comandos ("R {...}"). Fim da leitura = desconectou.
            String l;
            while ((l = r.readLine()) != null) { if (v2 && l.startsWith("R ")) chamar(l.substring(2)); }
        } catch (Exception e) {
            // caiu
        }
        boolean eraEste = cliente == s;
        fechar(s);
        if (eraEste) {
            boolean eraRemoto = remoto;
            cliente = null; remoto = false;
            // o computador saiu no meio: para a gravação (o arquivo fica no celular) e devolve a câmera à página
            if (eraRemoto) tela.gravador.fechar();
            estado();
        }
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
            if (img.getFormat() != ImageFormat.YUV_420_888) {
                // estúdio com a análise em RGBA (câmera de gravar no modo normal): passa por Bitmap, até 960 px
                android.graphics.Bitmap b = img.toBitmap();
                float esc = Math.min(1f, 960f / Math.max(b.getWidth(), b.getHeight()));
                if (esc < 1f) b = android.graphics.Bitmap.createScaledBitmap(b, Math.round(b.getWidth() * esc), Math.round(b.getHeight() * esc), true);
                jpg.reset();
                b.compress(android.graphics.Bitmap.CompressFormat.JPEG, qualidade, jpg);
            } else {
            int w = img.getWidth() & ~1, h = img.getHeight() & ~1;
            byte[] d = paraNv21(img, w, h);
            jpg.reset();
            new YuvImage(d, ImageFormat.NV21, w, h, null).compressToJpeg(new Rect(0, 0, w, h), qualidade, jpg);
            }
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
                pacote('F', meu, 0, tam, giro, remoto ? 0 : (preencher ? 1 : 0));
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
            JSONObject j = new JSONObject().put("ligada", ligada).put("conectada", cliente != null).put("pc", nomePc).put("remoto", remoto())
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
