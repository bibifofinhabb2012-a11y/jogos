package br.lancador.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Environment;
import android.os.IBinder;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.text.Collator;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Conectar ao computador (1.3): o celular vira um site simples na rede Wi-Fi. No PC, o navegador abre o endereço
 * (ex.: 192.168.0.12:8080), a pessoa digita o código que o celular falou, e pode entrar nas pastas, baixar arquivos
 * (ou uma pasta inteira em .zip), mandar vários arquivos de uma vez e criar pastas. Página feita para o NVDA:
 * títulos, listas, rótulos e uma região que fala o andamento do envio. Não precisa de programa no computador.
 * Segurança: só quem sabe o código entra (cookie com senha aleatória); só a memória interna; tudo some ao parar.
 */
public class ServidorArquivos extends Service {
    interface AoComecar { void pronto(boolean ok, String erro); }
    static volatile boolean rodando;
    static volatile String endereco = "", codigo = "";
    static AoComecar aoComecar;

    private ServerSocket servidor;
    private File raiz;
    private final Set<String> fichas = Collections.synchronizedSet(new java.util.HashSet<>());
    private final SecureRandom sorte = new SecureRandom();
    private int erradas;
    // 1.3, bateria: desliga depois de 20 minutos sem uso; celular acordado só enquanto um arquivo passa
    static final long SEM_USO = 20 * 60 * 1000L;
    private volatile long ultimoUso = System.currentTimeMillis();
    private int passando = 0;
    private android.os.PowerManager.WakeLock acordado;
    private android.net.wifi.WifiManager.WifiLock wifiLigado;
    private android.os.Handler relogio; // criado ao ligar (linha principal)
    private final Runnable conferirUso = new Runnable() {
        @Override public void run() {
            if (!rodando) return;
            boolean ocupado;
            synchronized (ServidorArquivos.this) { ocupado = passando > 0; }
            if (!ocupado && System.currentTimeMillis() - ultimoUso > SEM_USO) { avisarDesligou(); stopSelf(); return; }
            relogio.postDelayed(this, 60000);
        }
    };

    /** Começa a passar um arquivo: segura o processador e o Wi-Fi acordados (teto de 30 min, por segurança; na prática solta ao acabar cada transferência). */
    @SuppressWarnings("deprecation")
    private synchronized void comecouPassar() {
        ultimoUso = System.currentTimeMillis();
        if (passando++ > 0) return;
        try {
            if (acordado == null) {
                acordado = ((android.os.PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "lancador:computador");
                acordado.setReferenceCounted(false);
            }
            acordado.acquire(30 * 60 * 1000L);
            if (wifiLigado == null) {
                android.net.wifi.WifiManager w = (android.net.wifi.WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
                wifiLigado = w.createWifiLock(android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF, "lancador:computador");
                wifiLigado.setReferenceCounted(false);
            }
            wifiLigado.acquire();
        } catch (Exception e) { /* sem trava: só pode pausar com a tela apagada */ }
    }

    private synchronized void acabouPassar() {
        ultimoUso = System.currentTimeMillis();
        if (--passando > 0) return;
        passando = 0;
        soltarTravas();
    }

    private synchronized void soltarTravas() {
        try { if (acordado != null && acordado.isHeld()) acordado.release(); } catch (Exception e) { /* nada */ }
        try { if (wifiLigado != null && wifiLigado.isHeld()) wifiLigado.release(); } catch (Exception e) { /* nada */ }
    }

    private void avisarDesligou() {
        try {
            Notification n = new Notification.Builder(this, "computador")
                    .setSmallIcon(android.R.drawable.stat_sys_upload_done)
                    .setContentTitle("Conexão com o computador desligada")
                    .setContentText("Ficou 20 minutos sem uso. Para ligar de novo: Arquivos, Conectar ao computador.")
                    .setAutoCancel(true).build();
            getSystemService(NotificationManager.class).notify(8, n);
        } catch (Exception e) { /* nada */ }
    }
    private long esperarAte;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && "parar".equals(i.getAction())) { stopSelf(); return START_NOT_STICKY; }
        if (rodando || ligando) { if (rodando) avisar(true, null); return START_NOT_STICKY; }
        ligando = true;
        if (relogio == null) relogio = new android.os.Handler(android.os.Looper.getMainLooper());
        raiz = Environment.getExternalStorageDirectory();
        codigo = String.format(Locale.ROOT, "%06d", sorte.nextInt(1000000));
        primeiroPlano("Ligando…"); // o Android exige isto logo ao começar
        new Thread(() -> {
            String ip = meuIp();
            if (ip == null) { falhar("o celular não está num Wi-Fi (ou ponto de acesso)."); return; }
            for (int p : new int[]{8080, 8081, 8090, 8888, 0}) {
                try { servidor = new ServerSocket(p); break; } catch (IOException e) { /* tenta a próxima */ }
            }
            if (servidor == null) { falhar("nenhuma porta livre."); return; }
            endereco = "http://" + ip + ":" + servidor.getLocalPort();
            rodando = true;
            ligando = false;
            primeiroPlano("No computador, abra " + endereco.replace("http://", "") + " e digite o código " + codigo);
            avisar(true, null);
            ultimoUso = System.currentTimeMillis();
            relogio.postDelayed(conferirUso, 60000);
            aceitar();
        }, "servidor-arquivos").start();
        return START_NOT_STICKY;
    }

    private volatile boolean ligando;

    private void falhar(String erro) {
        ligando = false;
        avisar(false, erro);
        stopSelf();
    }

    private void avisar(boolean ok, String erro) { AoComecar a = aoComecar; aoComecar = null; if (a != null) a.pronto(ok, erro); }

    @Override
    public void onDestroy() {
        super.onDestroy();
        rodando = false;
        ligando = false;
        endereco = "";
        codigo = "";
        fichas.clear();
        if (relogio != null) relogio.removeCallbacks(conferirUso);
        soltarTravas();
        try { if (servidor != null) servidor.close(); } catch (Exception e) { /* nada */ }
    }

    /** Android 15: serviço de sincronizar dados tem limite de 6 horas; ao fim, para. */
    @Override public void onTimeout(int id, int tipo) { stopSelf(); }

    private void primeiroPlano(String texto) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        NotificationChannel c = new NotificationChannel("computador", "Conexão com o computador", NotificationManager.IMPORTANCE_LOW);
        nm.createNotificationChannel(c);
        PendingIntent parar = PendingIntent.getService(this, 0, new Intent(this, ServidorArquivos.class).setAction("parar"), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent abrir = PendingIntent.getActivity(this, 0, new Intent(this, ArquivosActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, "computador")
                .setSmallIcon(android.R.drawable.stat_sys_upload_done)
                .setContentTitle("Conectado ao computador")
                .setContentText(texto)
                .setStyle(new Notification.BigTextStyle().bigText(texto))
                .setContentIntent(abrir)
                .addAction(new Notification.Action.Builder(null, "Parar", parar).build())
                .setOngoing(true).build();
        if (Build.VERSION.SDK_INT >= 34) startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        else startForeground(7, n);
    }

    /** IPv4 do Wi-Fi (ou do ponto de acesso, se o celular for o roteador). */
    static String meuIp() {
        try {
            String reserva = null;
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                String n = ni.getName();
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (!(a instanceof Inet4Address) || a.isLoopbackAddress()) continue;
                    if (n.startsWith("wlan") || n.startsWith("swlan") || n.startsWith("ap") || n.startsWith("eth")) {
                        if (n.startsWith("wlan0")) return a.getHostAddress();
                        if (reserva == null) reserva = a.getHostAddress();
                    }
                }
            }
            return reserva;
        } catch (Exception e) { return null; }
    }

    private void aceitar() {
        while (rodando) {
            try {
                Socket s = servidor.accept();
                new Thread(() -> atender(s)).start();
            } catch (IOException e) { if (!rodando) return; }
        }
    }

    // ---------------------------------------------------------------- HTTP

    private static class Pedido {
        String metodo, caminho;
        final Map<String, String> q = new HashMap<>(), cab = new HashMap<>();
        InputStream corpo;
        long tamanho;
    }

    private void atender(Socket s) {
        try (Socket sock = s) {
            sock.setSoTimeout(60000);
            InputStream in = new BufferedInputStream(sock.getInputStream());
            OutputStream out = sock.getOutputStream();
            String l = linha(in);
            if (l == null) return;
            String[] p = l.split(" ");
            if (p.length < 2) return;
            Pedido r = new Pedido();
            r.metodo = p[0];
            String alvo = p[1];
            int qi = alvo.indexOf('?');
            r.caminho = qi < 0 ? alvo : alvo.substring(0, qi);
            if (qi >= 0) lerCampos(alvo.substring(qi + 1), r.q);
            String c;
            while ((c = linha(in)) != null && !c.isEmpty()) {
                int d = c.indexOf(':');
                if (d > 0) r.cab.put(c.substring(0, d).trim().toLowerCase(Locale.ROOT), c.substring(d + 1).trim());
            }
            try { r.tamanho = Long.parseLong(r.cab.getOrDefault("content-length", "0")); } catch (Exception e) { r.tamanho = 0; }
            r.corpo = in;
            ultimoUso = System.currentTimeMillis();
            boolean pesado = r.caminho.equals("/baixar") || r.caminho.equals("/ver") || r.caminho.equals("/zip") || r.caminho.equals("/enviar");
            if (pesado) comecouPassar();
            try { rotear(r, out); }
            catch (IOException e) {
                if (!"fora".equals(e.getMessage())) throw e;
                responder(out, 403, "text/plain; charset=utf-8", "Fora da memória interna.".getBytes(StandardCharsets.UTF_8), null);
            } finally {
                if (pesado) acabouPassar();
            }
            out.flush();
        } catch (Exception e) { /* conexão caiu */ }
    }

    private static String linha(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) != -1) {
            if (c == '\n') break;
            if (c != '\r') b.write(c);
            if (b.size() > 16384) throw new IOException("linha longa");
        }
        if (c == -1 && b.size() == 0) return null;
        return b.toString("UTF-8");
    }

    private static void lerCampos(String s, Map<String, String> m) {
        for (String par : s.split("&")) {
            if (par.isEmpty()) continue;
            int e = par.indexOf('=');
            try {
                String k = URLDecoder.decode(e < 0 ? par : par.substring(0, e), "UTF-8");
                String v = e < 0 ? "" : URLDecoder.decode(par.substring(e + 1), "UTF-8");
                m.put(k, v);
            } catch (Exception x) { /* campo estranho */ }
        }
    }

    private String lerCorpo(Pedido r) throws IOException {
        if (r.tamanho > 65536) throw new IOException("grande");
        byte[] b = new byte[(int) r.tamanho];
        int lido = 0;
        while (lido < b.length) { int n = r.corpo.read(b, lido, b.length - lido); if (n < 0) break; lido += n; }
        return new String(b, 0, lido, StandardCharsets.UTF_8);
    }

    private boolean entrou(Pedido r) {
        String ck = r.cab.get("cookie");
        if (ck == null) return false;
        for (String parte : ck.split(";")) {
            String t = parte.trim();
            if (t.startsWith("lancador=") && fichas.contains(t.substring(9))) return true;
        }
        return false;
    }

    private void rotear(Pedido r, OutputStream out) throws Exception {
        if (r.caminho.equals("/entrar") && r.metodo.equals("POST")) { entrar(r, out); return; }
        if (!entrou(r)) {
            if (r.metodo.equals("PUT") || !r.caminho.equals("/")) { responder(out, 403, "text/plain; charset=utf-8", "Entre com o código primeiro.".getBytes(StandardCharsets.UTF_8), null); return; }
            pagina(out, 200, paginaEntrar(""), null);
            return;
        }
        switch (r.caminho) {
            case "/": listar(r, out); return;
            case "/baixar": baixar(r, out, false); return;
            case "/ver": baixar(r, out, true); return;
            case "/zip": zip(r, out); return;
            case "/enviar": if (r.metodo.equals("PUT") || r.metodo.equals("POST")) { enviar(r, out); return; } break;
            case "/pasta": if (r.metodo.equals("POST")) { novaPasta(r, out); return; } break;
            case "/apagar": if (r.metodo.equals("POST")) { apagar(r, out); return; } break;
            case "/sair": sair(r, out); return;
            case "/procurar": procurar(r, out); return;
        }
        pagina(out, 404, molde("Não encontrado", "<h1>Não encontrado</h1><p><a href=\"/\">Voltar ao começo</a></p>"), null);
    }

    private void entrar(Pedido r, OutputStream out) throws Exception {
        Map<String, String> f = new HashMap<>();
        lerCampos(lerCorpo(r), f);
        long agora = System.currentTimeMillis();
        if (agora < esperarAte) { pagina(out, 200, paginaEntrar("Muitas tentativas erradas. Espere meio minuto e tente de novo."), null); return; }
        String dado = f.getOrDefault("codigo", "").replaceAll("\\D", "");
        if (!dado.equals(codigo)) {
            if (++erradas >= 5) { erradas = 0; esperarAte = agora + 30000; }
            pagina(out, 200, paginaEntrar("Código errado. Confira o código que o celular mostrou."), null);
            return;
        }
        erradas = 0;
        byte[] b = new byte[24];
        sorte.nextBytes(b);
        StringBuilder t = new StringBuilder();
        for (byte x : b) t.append(String.format("%02x", x));
        fichas.add(t.toString());
        String cab = "Set-Cookie: lancador=" + t + "; Path=/; HttpOnly; SameSite=Strict\r\nLocation: /\r\n";
        responder(out, 303, "text/plain; charset=utf-8", new byte[0], cab);
    }

    private void sair(Pedido r, OutputStream out) throws Exception {
        String ck = r.cab.get("cookie");
        if (ck != null) for (String parte : ck.split(";")) { String t = parte.trim(); if (t.startsWith("lancador=")) fichas.remove(t.substring(9)); }
        responder(out, 303, "text/plain", new byte[0], "Location: /\r\n");
    }

    /** O arquivo pedido, sempre dentro da memória interna (nada de "../"). */
    private File arquivo(String rel) throws IOException {
        File base = raiz.getCanonicalFile();
        File f = new File(base, rel == null ? "" : rel).getCanonicalFile();
        if (!f.getPath().equals(base.getPath()) && !f.getPath().startsWith(base.getPath() + "/")) throw new IOException("fora");
        return f;
    }

    private String relativo(File f) throws IOException {
        String b = raiz.getCanonicalPath(), p = f.getCanonicalPath();
        return p.length() <= b.length() ? "" : p.substring(b.length() + 1);
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String url(String s) {
        try { return URLEncoder.encode(s, "UTF-8").replace("+", "%20"); } catch (Exception e) { return s; }
    }

    private String molde(String titulo, String corpo) {
        return "<!DOCTYPE html><html lang=\"pt-BR\"><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
                + "<title>" + esc(titulo) + " - Celular</title><style>"
                + "body{font-family:Segoe UI,Arial,sans-serif;font-size:18px;margin:0 auto;max-width:960px;padding:16px;background:#0b0f1c;color:#eef}"
                + "a{color:#ffd36b}a:focus,button:focus,input:focus{outline:3px solid #ffc43d;outline-offset:2px}"
                + "table{border-collapse:collapse;width:100%}th,td{text-align:left;padding:8px;border-bottom:1px solid #334}"
                + "button,input{font-size:18px;padding:8px 14px;border-radius:10px}button{background:#2a3352;color:#fff;border:1px solid #556}"
                + "nav ol{list-style:none;padding:0;display:flex;flex-wrap:wrap;gap:6px}nav li+li:before{content:'/ ';color:#889}"
                + "ul.pastas{padding-left:20px}ul.pastas li{margin:6px 0}#estado{min-height:1.5em;font-weight:bold}"
                + ".sr{position:absolute;left:-9999px}</style></head><body>" + corpo + "</body></html>";
    }

    private String paginaEntrar(String erro) {
        return molde("Entrar", "<main><h1>Arquivos do celular</h1>"
                + (erro.isEmpty() ? "" : "<p role=\"alert\">" + esc(erro) + "</p>")
                + "<form method=\"post\" action=\"/entrar\"><p><label for=\"codigo\">Código de 6 números que o celular mostrou</label><br>"
                + "<input id=\"codigo\" name=\"codigo\" inputmode=\"numeric\" autocomplete=\"one-time-code\" autofocus required></p>"
                + "<p><button type=\"submit\">Entrar</button></p></form></main>");
    }

    /** 2.7: procura pelo nome (sem acento, sem maiúsculas) na pasta e em todas as de dentro; até 300 resultados. */
    private void procurar(Pedido r, OutputStream out) throws Exception {
        File d = arquivo(r.q.get("p"));
        if (!d.isDirectory()) d = d.getParentFile();
        String q = r.q.get("q") == null ? "" : r.q.get("q").trim();
        String alvo = semAcento(q);
        String rel = relativo(d);
        String nome = rel.isEmpty() ? "Memória interna" : d.getName();
        List<File> achados = new ArrayList<>();
        java.util.ArrayDeque<File> fila = new java.util.ArrayDeque<>();
        fila.add(d);
        int vistos = 0;
        boolean cortou = false;
        while (!fila.isEmpty() && !alvo.isEmpty()) {
            File[] fs = fila.poll().listFiles();
            if (fs == null) continue;
            for (File f : fs) {
                if (f.getName().startsWith(".")) continue;
                if (++vistos > 30000 || achados.size() >= 300) { cortou = true; break; }
                if (semAcento(f.getName()).contains(alvo)) achados.add(f);
                if (f.isDirectory() && !f.getName().equals("Android")) fila.add(f);
            }
            if (cortou) break;
        }
        StringBuilder h = new StringBuilder("<main><h1>Procurar em ").append(esc(nome)).append("</h1>");
        h.append("<form method=\"get\" action=\"/procurar\" role=\"search\"><input type=\"hidden\" name=\"p\" value=\"").append(esc(rel)).append("\">")
                .append("<p><label for=\"q\">Procurar</label><br><input type=\"search\" id=\"q\" name=\"q\" value=\"").append(esc(q)).append("\" required> <button type=\"submit\">Procurar</button></p></form>");
        h.append("<p role=\"status\">").append(achados.isEmpty() ? "Nada encontrado com " + esc(q) + "." : achados.size() + (achados.size() == 1 ? " resultado" : " resultados") + " com " + esc(q) + (cortou ? " (parei de procurar: muitos arquivos; procure numa pasta menor)" : "") + ".").append("</p>");
        if (!achados.isEmpty()) {
            h.append("<ul>");
            for (File f : achados) {
                File pai = f.getParentFile();
                String onde = pai == null ? "" : relativo(pai);
                if (f.isDirectory()) h.append("<li>Pasta <a href=\"/?p=").append(url(relativo(f))).append("\">").append(esc(f.getName())).append("</a>");
                else h.append("<li><a href=\"/baixar?p=").append(url(relativo(f))).append("\" download>").append(esc(f.getName())).append("</a> (").append(tamanho(f.length())).append(")");
                h.append(", em <a href=\"/?p=").append(url(onde)).append("\">").append(esc(onde.isEmpty() ? "Memória interna" : onde)).append("</a></li>");
            }
            h.append("</ul>");
        }
        h.append("<p><a href=\"/?p=").append(url(rel)).append("\">Voltar para ").append(esc(nome)).append("</a></p></main>");
        pagina(out, 200, molde("Procurar " + q, h.toString()), null);
    }

    private static String semAcento(String s) {
        return java.text.Normalizer.normalize(s.toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    private void listar(Pedido r, OutputStream out) throws Exception {
        File d = arquivo(r.q.get("p"));
        if (!d.isDirectory()) { baixar(r, out, false); return; }
        String rel = relativo(d);
        File[] fs = d.listFiles();
        List<File> pastas = new ArrayList<>(), arqs = new ArrayList<>();
        if (fs != null) for (File f : fs) { if (f.getName().startsWith(".")) continue; (f.isDirectory() ? pastas : arqs).add(f); }
        Collator c = Collator.getInstance(new Locale("pt", "BR"));
        c.setStrength(Collator.PRIMARY);
        pastas.sort((a, b) -> c.compare(a.getName(), b.getName()));
        arqs.sort((a, b) -> c.compare(a.getName(), b.getName()));
        String nome = rel.isEmpty() ? "Memória interna" : d.getName();
        StringBuilder h = new StringBuilder();
        // caminho (migalhas)
        h.append("<nav aria-label=\"Caminho\"><ol><li><a href=\"/\"").append(rel.isEmpty() ? " aria-current=\"page\"" : "").append(">Memória interna</a></li>");
        String acum = "";
        if (!rel.isEmpty()) for (String parte : rel.split("/")) {
            acum = acum.isEmpty() ? parte : acum + "/" + parte;
            boolean ultimo = acum.equals(rel);
            h.append("<li><a href=\"/?p=").append(url(acum)).append("\"").append(ultimo ? " aria-current=\"page\"" : "").append(">").append(esc(parte)).append("</a></li>");
        }
        h.append("</ol></nav><main><h1>").append(esc(nome)).append("</h1>");
        h.append("<p>").append(pastas.size()).append(pastas.size() == 1 ? " pasta" : " pastas").append(" e ").append(arqs.size()).append(arqs.size() == 1 ? " arquivo" : " arquivos").append(".");
        if (!rel.isEmpty()) {
            File pai = d.getParentFile();
            h.append(" <a href=\"/?p=").append(url(pai == null ? "" : relativo(pai))).append("\">Subir para a pasta de cima</a>.");
        }
        h.append("</p>");
        // 2.7: procurar nesta pasta e em todas as de dentro
        h.append("<form method=\"get\" action=\"/procurar\" role=\"search\"><input type=\"hidden\" name=\"p\" value=\"").append(esc(rel)).append("\">")
                .append("<p><label for=\"q\">Procurar nesta pasta e nas de dentro</label><br><input type=\"search\" id=\"q\" name=\"q\" required> <button type=\"submit\">Procurar</button></p></form>");
        // enviar
        h.append("<section aria-labelledby=\"t-enviar\"><h2 id=\"t-enviar\">Mandar arquivos para esta pasta</h2>")
                .append("<p><label for=\"arqs\">Escolher arquivos (pode escolher vários)</label><br><input type=\"file\" id=\"arqs\" multiple></p>")
                .append("<p><button type=\"button\" id=\"mandar\">Mandar para o celular</button></p>")
                .append("<p id=\"estado\" role=\"status\" aria-live=\"polite\"></p></section>");
        // pastas
        h.append("<section aria-labelledby=\"t-pastas\"><h2 id=\"t-pastas\">Pastas</h2>");
        if (pastas.isEmpty()) h.append("<p>Nenhuma pasta aqui.</p>");
        else {
            h.append("<ul class=\"pastas\">");
            for (File f : pastas) {
                String[] dentro = f.list();
                int n = dentro == null ? 0 : dentro.length;
                h.append("<li><a href=\"/?p=").append(url(relativo(f))).append("\">").append(esc(f.getName())).append("</a> (").append(n == 1 ? "1 item" : n + " itens").append(")</li>");
            }
            h.append("</ul>");
        }
        h.append("</section>");
        // arquivos
        SimpleDateFormat df = new SimpleDateFormat("d/MM/yyyy HH:mm", new Locale("pt", "BR"));
        h.append("<section aria-labelledby=\"t-arqs\"><h2 id=\"t-arqs\">Arquivos</h2>");
        if (arqs.isEmpty()) h.append("<p>Nenhum arquivo aqui.</p>");
        else {
            h.append("<table><caption class=\"sr\">Arquivos de ").append(esc(nome)).append("</caption><thead><tr><th scope=\"col\">Nome (baixar)</th><th scope=\"col\">Tamanho</th><th scope=\"col\">Data</th><th scope=\"col\">Abrir</th><th scope=\"col\">Apagar</th></tr></thead><tbody>");
            for (File f : arqs) {
                String rf = url(relativo(f));
                h.append("<tr><th scope=\"row\"><a href=\"/baixar?p=").append(rf).append("\" download>").append(esc(f.getName())).append("</a></th>")
                        .append("<td>").append(tamanho(f.length())).append("</td>")
                        .append("<td>").append(df.format(new Date(f.lastModified()))).append("</td>")
                        .append("<td><a href=\"/ver?p=").append(rf).append("\" target=\"_blank\" aria-label=\"Abrir ").append(esc(f.getName())).append(" no navegador\">Abrir</a></td>")
                        .append("<td><form method=\"post\" action=\"/apagar\" onsubmit=\"return confirm('Apagar ").append(esc(f.getName()).replace("'", "\\'")).append(" do celular?')\">")
                        .append("<input type=\"hidden\" name=\"p\" value=\"").append(esc(relativo(f))).append("\">")
                        .append("<button type=\"submit\" aria-label=\"Apagar ").append(esc(f.getName())).append("\">Apagar</button></form></td></tr>");
            }
            h.append("</tbody></table>");
        }
        h.append("</section>");
        // nova pasta e pasta inteira
        h.append("<section aria-labelledby=\"t-mais\"><h2 id=\"t-mais\">Mais</h2>")
                .append("<form method=\"post\" action=\"/pasta\"><input type=\"hidden\" name=\"p\" value=\"").append(esc(rel)).append("\">")
                .append("<p><label for=\"nome\">Nome da nova pasta</label><br><input id=\"nome\" name=\"nome\" required> <button type=\"submit\">Criar a pasta</button></p></form>")
                .append("<p><a href=\"/zip?p=").append(url(rel)).append("\">Baixar esta pasta inteira em .zip</a></p>")
                .append("<p><a href=\"/sair\">Sair</a></p></section></main>");
        h.append("<script>(function(){var b=document.getElementById('mandar'),i=document.getElementById('arqs'),e=document.getElementById('estado');")
                .append("var pasta=").append(json(rel)).append(";")
                .append("function um(l,k){if(k>=l.length){e.textContent=(l.length==1?'Arquivo mandado. ':l.length+' arquivos mandados. ')+'Atualizando a lista.';setTimeout(function(){location.reload()},1500);return;}")
                .append("var f=l[k],x=new XMLHttpRequest(),ult=-1;x.open('PUT','/enviar?p='+encodeURIComponent(pasta)+'&nome='+encodeURIComponent(f.name));")
                .append("x.upload.onprogress=function(v){if(!v.lengthComputable)return;var p=Math.floor(v.loaded*100/v.total/25)*25;if(p!=ult&&p<100){ult=p;e.textContent='Mandando '+(k+1)+' de '+l.length+': '+f.name+', '+p+' por cento.';}};")
                .append("x.onload=function(){if(x.status>=300){e.textContent='Erro ao mandar '+f.name+': '+x.responseText;b.disabled=false;return;}um(l,k+1)};")
                .append("x.onerror=function(){e.textContent='A conexão caiu ao mandar '+f.name+'.';b.disabled=false};")
                .append("e.textContent='Mandando '+(k+1)+' de '+l.length+': '+f.name+'.';x.send(f);}")
                .append("b.onclick=function(){if(!i.files.length){e.textContent='Escolha os arquivos primeiro.';i.focus();return;}b.disabled=true;um(i.files,0)};})();</script>");
        pagina(out, 200, molde(nome, h.toString()), null);
    }

    /** "2,3 MB" (sem depender do Android, para testar fora do celular). */
    static String tamanho(long b) {
        if (b < 1024) return b + " bytes";
        String[] u = {"KB", "MB", "GB", "TB"};
        double v = b / 1024.0;
        int k = 0;
        while (v >= 1024 && k < u.length - 1) { v /= 1024; k++; }
        return String.format(new Locale("pt", "BR"), v < 10 ? "%.1f %s" : "%.0f %s", v, u[k]);
    }

    private static String json(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c < 32 || c == '<' || c == '>') b.append(String.format("\\u%04x", (int) c));
            else b.append(c);
        }
        return b.append('"').toString();
    }

    private void baixar(Pedido r, OutputStream out, boolean ver) throws Exception {
        File f = arquivo(r.q.get("p"));
        if (!f.isFile()) { pagina(out, 404, molde("Não achei", "<h1>Arquivo não encontrado</h1><p><a href=\"/\">Voltar</a></p>"), null); return; }
        String nome = f.getName();
        String ascii = nome.replaceAll("[^\\x20-\\x7e]", "_").replace("\"", "_");
        // abrir no navegador: página isolada (sandbox), para um .html do celular não mexer no resto do site
        String cab = "Content-Disposition: " + (ver ? "inline" : "attachment") + "; filename=\"" + ascii + "\"; filename*=UTF-8''" + url(nome) + "\r\n"
                + (ver ? "Content-Security-Policy: sandbox\r\nX-Content-Type-Options: nosniff\r\n" : "");
        String tipo = Compartilhar.tipo(nome);
        if (tipo.startsWith("text/")) tipo += "; charset=utf-8";
        out.write(("HTTP/1.1 200 OK\r\nContent-Type: " + tipo + "\r\nContent-Length: " + f.length() + "\r\n" + cab + "Connection: close\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        try (InputStream in = new FileInputStream(f)) {
            byte[] b = new byte[65536];
            int n;
            while ((n = in.read(b)) > 0) out.write(b, 0, n);
        }
    }

    private void zip(Pedido r, OutputStream out) throws Exception {
        File d = arquivo(r.q.get("p"));
        if (!d.isDirectory()) { baixar(r, out, false); return; }
        String nome = (d.equals(raiz.getCanonicalFile()) ? "celular" : d.getName()) + ".zip";
        out.write(("HTTP/1.1 200 OK\r\nContent-Type: application/zip\r\nContent-Disposition: attachment; filename=\"" + nome.replaceAll("[^\\x20-\\x7e]", "_")
                + "\"; filename*=UTF-8''" + url(nome) + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        ZipOutputStream z = new ZipOutputStream(out);
        z.setLevel(1);
        porNoZip(z, d, "");
        z.finish();
    }

    private void porNoZip(ZipOutputStream z, File d, String prefixo) throws IOException {
        File[] fs = d.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            String n = prefixo + f.getName();
            if (f.isDirectory()) { z.putNextEntry(new ZipEntry(n + "/")); z.closeEntry(); porNoZip(z, f, n + "/"); continue; }
            ZipEntry e = new ZipEntry(n);
            e.setTime(f.lastModified());
            z.putNextEntry(e);
            try (InputStream in = new FileInputStream(f)) {
                byte[] b = new byte[65536];
                int k;
                while ((k = in.read(b)) > 0) z.write(b, 0, k);
            } catch (IOException x) { /* arquivo protegido: pula */ }
            z.closeEntry();
        }
    }

    private void enviar(Pedido r, OutputStream out) throws Exception {
        File d = arquivo(r.q.get("p"));
        String nome = r.q.getOrDefault("nome", "").replace("/", "_").replace("\\", "_").trim();
        if (!d.isDirectory() || nome.isEmpty() || nome.equals(".") || nome.equals("..")) {
            responder(out, 400, "text/plain; charset=utf-8", "pasta ou nome inválido".getBytes(StandardCharsets.UTF_8), null);
            return;
        }
        File f = ArquivosActivity.livre(d, nome);
        File tmp = new File(d, "." + f.getName() + ".enviando");
        long falta = r.tamanho;
        try (OutputStream o = new FileOutputStream(tmp)) {
            byte[] b = new byte[65536];
            while (falta > 0) {
                int n = r.corpo.read(b, 0, (int) Math.min(b.length, falta));
                if (n < 0) throw new IOException("a conexão caiu");
                o.write(b, 0, n);
                falta -= n;
            }
        } catch (IOException e) { tmp.delete(); throw e; }
        if (!tmp.renameTo(f)) { tmp.delete(); responder(out, 500, "text/plain; charset=utf-8", "não consegui gravar".getBytes(StandardCharsets.UTF_8), null); return; }
        responder(out, 201, "text/plain; charset=utf-8", f.getName().getBytes(StandardCharsets.UTF_8), null);
    }

    private void novaPasta(Pedido r, OutputStream out) throws Exception {
        Map<String, String> f = new HashMap<>();
        lerCampos(lerCorpo(r), f);
        File d = arquivo(f.get("p"));
        String nome = f.getOrDefault("nome", "").replace("/", "_").trim();
        if (!nome.isEmpty() && !nome.equals("..")) new File(d, nome).mkdirs();
        responder(out, 303, "text/plain", new byte[0], "Location: /?p=" + url(relativo(d)) + "\r\n");
    }

    private void apagar(Pedido r, OutputStream out) throws Exception {
        Map<String, String> f = new HashMap<>();
        lerCampos(lerCorpo(r), f);
        File a = arquivo(f.get("p"));
        File pai = a.getParentFile();
        if (a.isFile()) a.delete();
        responder(out, 303, "text/plain", new byte[0], "Location: /?p=" + url(pai == null ? "" : relativo(pai)) + "\r\n");
    }

    private void pagina(OutputStream out, int cod, String html, String cab) throws IOException {
        responder(out, cod, "text/html; charset=utf-8", html.getBytes(StandardCharsets.UTF_8), cab);
    }

    private static void responder(OutputStream out, int cod, String tipo, byte[] corpo, String cab) throws IOException {
        String txt = cod == 200 ? "OK" : cod == 201 ? "Created" : cod == 303 ? "See Other" : cod == 400 ? "Bad Request" : cod == 403 ? "Forbidden" : cod == 404 ? "Not Found" : "Error";
        out.write(("HTTP/1.1 " + cod + " " + txt + "\r\nContent-Type: " + tipo + "\r\nContent-Length: " + corpo.length
                + "\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\n" + (cab == null ? "" : cab) + "Connection: close\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(corpo);
    }
}
