package br.vozinteira.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.PowerManager;
import android.os.Build;
import android.os.IBinder;
import android.os.VibrationEffect;
import android.os.Vibrator;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Serviço que fica ouvindo o canal de recados (ntfy.sh) com o app fechado e faz o celular tocar.
 * Os recados chegam como envelopes JSON: {tipo, de, cid, pk?, dados?}. O conteúdo (dados) vem
 * criptografado e só a página abre; o serviço só lê o tipo, quem mandou e o número da chamada.
 */
public class Escuta extends Service {
    static final String SERVIDOR = "https://ntfy.sh/";
    static final String CANAL_ESCUTA = "escuta", CANAL_CHAMADA = "chamada3", CANAL_PERDIDA = "perdida", CANAL_MSG = "mensagens";
    static final int NOTIF_ESCUTA = 1, NOTIF_CHAMADA = 2, NOTIF_PERDIDA = 3, NOTIF_PEDIDO = 4;

    static Escuta atual;
    static final List<String> filaParaPagina = new ArrayList<>();
    static String cidTocando;
    static boolean emLigacao;
    static volatile boolean compartilhando;
    static String comQuem = "";

    private Thread linha;
    private volatile boolean rodando;
    private static Ringtone toque;
    private static Vibrator vibrador;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("voz", MODE_PRIVATE); }

    static void iniciar(Context c) {
        if (prefs(c).getString("meuId", "").isEmpty()) return;
        Intent i = new Intent(c, Escuta.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
        } catch (Exception e) { /* o Android não deixou agora; tenta quando o app abrir */ }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        atual = this;
        criarCanais(this);
        primeiroPlano();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        primeiroPlano();
        if (linha == null || !linha.isAlive()) {
            rodando = true;
            linha = new Thread(this::ouvir, "escuta");
            linha.start();
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        rodando = false;
        if (linha != null) linha.interrupt();
        if (atual == this) atual = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    /** Notificação fixa: pronta para receber ligações, ou em ligação (aí também segura o microfone). */
    void primeiroPlano() {
        Notification.Builder b = construtor(this, CANAL_ESCUTA)
                .setSmallIcon(android.R.drawable.sym_call_incoming)
                .setOngoing(true)
                .setContentIntent(abrirApp(this, null, null))
                .setContentTitle(emLigacao ? "Em ligação" + (comQuem.isEmpty() ? "" : " com " + comQuem) : "Voz Inteira")
                .setContentText(!emLigacao ? "Pronto para receber ligações." : compartilhando ? "Compartilhando o som do celular. Toque para voltar à ligação." : "Toque para voltar à ligação.");
        Notification n = b.build();
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                int tipo = ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING;
                if (emLigacao) tipo |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
                if (compartilhando) tipo |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION;
                startForeground(NOTIF_ESCUTA, n, tipo);
            } else if (Build.VERSION.SDK_INT >= 29) {
                int tipo = emLigacao ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE : 0;
                if (compartilhando) tipo |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION;
                startForeground(NOTIF_ESCUTA, n, tipo);
            } else {
                startForeground(NOTIF_ESCUTA, n);
            }
        } catch (Exception e) {
            // sem permissão para o tipo microfone agora: fica só como escuta
            try {
                if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIF_ESCUTA, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING);
                else startForeground(NOTIF_ESCUTA, n);
            } catch (Exception ignorado) { /* nada a fazer */ }
        }
    }

    private static PowerManager.WakeLock travaCpu;
    private static WifiManager.WifiLock travaWifi;
    private static ConnectivityManager.NetworkCallback vigiaRede;

    static void mudarLigacao(Context c, boolean ligado, String nome) {
        emLigacao = ligado;
        comQuem = nome == null ? "" : nome;
        if (atual != null) atual.primeiroPlano(); else iniciar(c);
        if (ligado) segurarAcordado(c.getApplicationContext()); else { Partilha.parar(); soltar(c.getApplicationContext()); Som.definir(c, "normal"); }
    }

    /**
     * Durante a ligação, segura o processador e o wi-fi acordados, como fazem os apps de chamada.
     * Sem isso, com a tela apagada o Android vai desligando a rede aos poucos e a ligação cai.
     */
    @SuppressWarnings("deprecation")
    private static synchronized void segurarAcordado(Context c) {
        try {
            if (travaCpu == null) {
                PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
                travaCpu = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "vozinteira:ligacao");
                travaCpu.setReferenceCounted(false);
            }
            if (!travaCpu.isHeld()) travaCpu.acquire(6 * 60 * 60 * 1000L); // no máximo 6 horas
        } catch (Exception e) { /* sem trava */ }
        try {
            if (travaWifi == null) {
                WifiManager wm = (WifiManager) c.getSystemService(Context.WIFI_SERVICE);
                int modo = Build.VERSION.SDK_INT >= 29 ? WifiManager.WIFI_MODE_FULL_LOW_LATENCY : WifiManager.WIFI_MODE_FULL_HIGH_PERF;
                travaWifi = wm.createWifiLock(modo, "vozinteira:ligacao");
                travaWifi.setReferenceCounted(false);
            }
            if (!travaWifi.isHeld()) travaWifi.acquire();
        } catch (Exception e) { /* sem wi-fi */ }
        // avisa a página quando a rede muda (wi-fi para 4G, sinal que volta), para ela reconectar
        try {
            if (vigiaRede == null && Build.VERSION.SDK_INT >= 24) {
                ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
                vigiaRede = new ConnectivityManager.NetworkCallback() {
                    private boolean primeira = true;
                    @Override public void onAvailable(Network n) {
                        if (primeira) { primeira = false; return; } // a rede atual, logo ao registrar
                        avisarPagina("window.redeMudou && window.redeMudou('voltou')");
                    }
                    @Override public void onLost(Network n) { avisarPagina("window.redeMudou && window.redeMudou('perdeu')"); }
                };
                cm.registerDefaultNetworkCallback(vigiaRede);
            }
        } catch (Exception e) { vigiaRede = null; }
    }

    private static synchronized void soltar(Context c) {
        try { if (travaCpu != null && travaCpu.isHeld()) travaCpu.release(); } catch (Exception e) { /* nada */ }
        try { if (travaWifi != null && travaWifi.isHeld()) travaWifi.release(); } catch (Exception e) { /* nada */ }
        try {
            if (vigiaRede != null) ((ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE)).unregisterNetworkCallback(vigiaRede);
        } catch (Exception e) { /* nada */ }
        vigiaRede = null;
    }

    private static void avisarPagina(String codigo) {
        MainActivity m = MainActivity.atual;
        if (m != null) m.js(codigo);
    }

    // ---------- Escuta do canal ----------

    private void ouvir() {
        int espera = 2;
        while (rodando) {
            String id = prefs(this).getString("meuId", "");
            if (id.isEmpty()) { dormir(5); continue; }
            HttpURLConnection c = null;
            try {
                String desde = prefs(this).getString("ultimo", "");
                URL u = new URL(SERVIDOR + id + "/json?since=" + (desde.isEmpty() ? "2m" : desde));
                c = (HttpURLConnection) u.openConnection();
                c.setConnectTimeout(20000);
                c.setReadTimeout(100000); // o ntfy manda um sinal de vida a cada 45 s
                BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8));
                espera = 2;
                String linhaTexto;
                while (rodando && (linhaTexto = r.readLine()) != null) {
                    if (linhaTexto.isEmpty()) continue;
                    JSONObject ev = new JSONObject(linhaTexto);
                    if (!"message".equals(ev.optString("event"))) continue;
                    prefs(this).edit().putString("ultimo", ev.optString("id")).apply();
                    // recado mais velho que 2 minutos só interessa se for mensagem do chat (ligação que já passou não)
                    boolean velho = System.currentTimeMillis() / 1000 - ev.optLong("time") > 120;
                    String corpo = ev.optString("message", "");
                    if (velho && !ehDoChat(corpo)) continue;
                    JSONObject anexo = ev.optJSONObject("attachment");
                    if (anexo != null && anexo.has("url")) { try { corpo = baixar(anexo.getString("url")); } catch (Exception x) { continue; } }
                    if (velho && !ehDoChat(corpo)) continue;
                    receber(corpo);
                }
            } catch (Exception e) {
                // caiu a internet ou o servidor: tenta de novo, esperando cada vez mais (até 30 s)
            } finally {
                if (c != null) c.disconnect();
            }
            if (!rodando) break;
            dormir(espera);
            espera = Math.min(30, espera * 2);
        }
    }

    /** Mensagem do chat, cópia de mensagem minha ou aviso de entrega: vale mesmo atrasada. */
    static boolean ehDoChat(String corpo) {
        if (corpo == null || corpo.isEmpty() || corpo.charAt(0) != '{') return corpo != null && corpo.isEmpty(); // corpo vazio = anexo ainda por baixar
        try {
            String t = new JSONObject(corpo).optString("tipo");
            return "msg".equals(t) || "msgMinha".equals(t) || "recebida".equals(t);
        } catch (Exception e) { return false; }
    }

    private void dormir(int s) { try { Thread.sleep(s * 1000L); } catch (InterruptedException e) { /* parar */ } }

    private static String baixar(String endereco) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(endereco).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            return b.toString("UTF-8");
        } finally { c.disconnect(); }
    }

    private void receber(String corpo) {
        JSONObject env;
        try { env = new JSONObject(corpo); } catch (Exception e) { return; }
        String tipo = env.optString("tipo"), cid = env.optString("cid"), de = env.optString("de");
        if (tipo.isEmpty() || cid.isEmpty()) return;
        // em ligação, a página continua viva mesmo com a tela apagada: entrega na hora
        boolean paginaAberta = MainActivity.atual != null && (MainActivity.visivel || emLigacao);

        // chat: com a página na frente (ou em ligação), entrega na hora; ela avisa e mostra o texto
        boolean ehContato = ehContato(this, de);
        if ("msg".equals(tipo) || "msgMinha".equals(tipo) || "recebida".equals(tipo)) {
            if (!"msgMinha".equals(tipo) && (!ehContato || bloqueado(this, de))) return;
            if (paginaAberta) { MainActivity.atual.js("window.sinal && window.sinal(" + JSONObject.quote(corpo) + ")"); return; }
            synchronized (filaParaPagina) { filaParaPagina.add(corpo); }
            if ("msg".equals(tipo)) {
                // o texto é trancado e só a página abre: aqui o aviso diz só de quem é
                avisoDeMensagem(this, de, nomeDe(this, de), null);
                // se a página ainda existe em segundo plano, ela abre a fila e troca o aviso por um com o texto
                if (MainActivity.atual != null) MainActivity.atual.js("window.processarPendentes && window.processarPendentes()");
            }
            return;
        }
        // bloqueados não tocam nem deixam pedido; quem não é contato só toca se a pessoa aceitar estranhos
        if (("chamada".equals(tipo) || "pedido".equals(tipo)) && bloqueado(this, de)) return;
        if ("chamada".equals(tipo) && !ehContato && !aceitaEstranhos(this) && !paginaAberta) {
            enviarSimples(this, de, "recusou", cid);
            return;
        }
        if ("pedido".equals(tipo) && !paginaAberta && !ehContato) {
            synchronized (filaParaPagina) { filaParaPagina.add(corpo); }
            avisoDePedido(this);
            return;
        }
        if ("chamada".equals(tipo) && !paginaAberta) {
            if (emLigacao) { // já em ligação: avisa que está ocupado
                enviarSimples(this, de, "ocupado", cid);
                return;
            }
            synchronized (filaParaPagina) { filaParaPagina.add(corpo); }
            mostrarChamada(this, nomeDe(this, de), cid);
            return;
        }
        // recado de outro aparelho com o mesmo código (o computador): a chamada já foi atendida ou recusada lá
        if (("atendidaAqui".equals(tipo) || "recusadaAqui".equals(tipo)) && de.equals(prefs(this).getString("meuId", ""))) {
            if (cid.equals(cidTocando)) {
                pararToque();
                cancelarNotificacao(this, NOTIF_CHAMADA);
                cidTocando = null;
                synchronized (filaParaPagina) { filaParaPagina.removeIf(s -> s.contains(cid)); }
            }
            if (paginaAberta) MainActivity.atual.js("window.sinal && window.sinal(" + JSONObject.quote(corpo) + ")");
            return;
        }
        if (("cancelou".equals(tipo) || "desligou".equals(tipo)) && cid.equals(cidTocando)) {
            pararToque();
            cancelarNotificacao(this, NOTIF_CHAMADA);
            cidTocando = null;
            synchronized (filaParaPagina) { filaParaPagina.removeIf(s -> s.contains(cid)); }
            if (!paginaAberta) chamadaPerdida(this, nomeDe(this, de));
        }
        if (paginaAberta) MainActivity.atual.js("window.sinal && window.sinal(" + JSONObject.quote(corpo) + ")");
        else synchronized (filaParaPagina) { filaParaPagina.add(corpo); }
    }

    static boolean ehContato(Context c, String id) {
        try { return new JSONObject(prefs(c).getString("contatos", "{}")).has(id); } catch (Exception e) { return false; }
    }
    static boolean bloqueado(Context c, String id) {
        try {
            JSONArray a = new JSONObject(prefs(c).getString("regras", "{}")).optJSONArray("bloqueados");
            if (a != null) for (int i = 0; i < a.length(); i++) if (id.equals(a.optString(i))) return true;
        } catch (Exception e) { /* sem regras */ }
        return false;
    }
    static boolean aceitaEstranhos(Context c) {
        try { return new JSONObject(prefs(c).getString("regras", "{}")).optBoolean("estranhos", true); } catch (Exception e) { return true; }
    }

    static String nomeDe(Context c, String id) {
        try {
            JSONObject m = new JSONObject(prefs(c).getString("contatos", "{}"));
            if (m.has(id)) return m.getString(id);
        } catch (Exception e) { /* lista vazia */ }
        return "Alguém fora dos seus contatos";
    }

    static String pegarFila() {
        JSONArray a = new JSONArray();
        synchronized (filaParaPagina) { for (String s : filaParaPagina) a.put(s); filaParaPagina.clear(); }
        return a.toString();
    }

    // ---------- Envio ----------

    /** Manda um recado para o canal de alguém. Devolve vazio se deu certo, ou o motivo do erro. */
    static String enviar(String topico, String texto) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(SERVIDOR + topico).openConnection();
            c.setRequestMethod("POST");
            c.setConnectTimeout(15000);
            c.setReadTimeout(20000);
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "text/plain; charset=utf-8");
            try (OutputStream o = c.getOutputStream()) { o.write(texto.getBytes(StandardCharsets.UTF_8)); }
            int cod = c.getResponseCode();
            if (cod == 429) return "O serviço de recados está recebendo pedidos demais. Espere um minuto.";
            if (cod >= 400) return "O serviço de recados respondeu com erro " + cod + ".";
            return "";
        } catch (java.net.UnknownHostException e) {
            return "Sem internet.";
        } catch (Exception e) {
            return "Não consegui mandar o recado: " + e.getMessage();
        } finally { if (c != null) c.disconnect(); }
    }

    /** Recados sem segredo (recusar, ocupado), que o serviço manda sozinho com o app fechado. */
    static void enviarSimples(Context ctx, String para, String tipo, String cid) {
        String meu = prefs(ctx).getString("meuId", "");
        new Thread(() -> {
            try {
                JSONObject env = new JSONObject().put("v", 1).put("tipo", tipo).put("de", meu).put("cid", cid);
                enviar(para, env.toString());
            } catch (Exception e) { /* sem internet */ }
        }).start();
    }

    // ---------- Toque e notificações ----------

    static void criarCanais(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel e = new NotificationChannel(CANAL_ESCUTA, "Pronto para ligações", NotificationManager.IMPORTANCE_LOW);
        e.setDescription("Aviso fixo enquanto o app espera ligações ou está numa ligação.");
        e.setShowBadge(false);
        nm.createNotificationChannel(e);
        NotificationChannel ch = new NotificationChannel(CANAL_CHAMADA, "Ligações recebidas", NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("Quando alguém liga para você.");
        ch.setSound(null, null); // o app toca o toque do celular sozinho, em repetição
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(ch);
        NotificationChannel p = new NotificationChannel(CANAL_PERDIDA, "Ligações perdidas", NotificationManager.IMPORTANCE_DEFAULT);
        nm.createNotificationChannel(p);
        NotificationChannel m = new NotificationChannel(CANAL_MSG, "Mensagens", NotificationManager.IMPORTANCE_HIGH);
        m.setDescription("Mensagens da conversa com os seus contatos.");
        m.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        nm.createNotificationChannel(m);
    }

    @SuppressWarnings("deprecation")
    static Notification.Builder construtor(Context c, String canal) {
        return Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, canal) : new Notification.Builder(c);
    }

    static PendingIntent abrirApp(Context c, String acao, String cid) {
        Intent i = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (acao != null) { i.putExtra("acao", acao); i.putExtra("cid", cid); i.setAction(acao + cid); }
        return PendingIntent.getActivity(c, acao == null ? 0 : (acao + cid).hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    @SuppressWarnings("deprecation")
    static void mostrarChamada(Context c, String nome, String cid) {
        cidTocando = cid;
        Intent rec = new Intent(c, Acao.class).putExtra("acao", "recusar").putExtra("cid", cid);
        PendingIntent recusar = PendingIntent.getBroadcast(c, cid.hashCode(), rec, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent atender = abrirApp(c, "atender", cid);
        Notification.Builder b = construtor(c, CANAL_CHAMADA)
                .setSmallIcon(android.R.drawable.sym_call_incoming)
                .setContentTitle(nome + " está ligando")
                .setContentText("Ligação de áudio do Voz Inteira")
                .setCategory(Notification.CATEGORY_CALL)
                .setPriority(Notification.PRIORITY_MAX)
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(abrirApp(c, "abrir", cid))
                .setFullScreenIntent(abrirApp(c, "abrir", cid), true)
                .addAction(new Notification.Action.Builder(null, "Atender", atender).build())
                .addAction(new Notification.Action.Builder(null, "Recusar", recusar).build());
        c.getSystemService(NotificationManager.class).notify(NOTIF_CHAMADA, b.build());
        tocarToque(c);
        // se ninguém atender em 50 s, para de tocar
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
            if (cid.equals(cidTocando)) {
                pararToque();
                cancelarNotificacao(c, NOTIF_CHAMADA);
                cidTocando = null;
                chamadaPerdida(c, nome);
            }
        }, 50000);
    }

    static void chamadaPerdida(Context c, String nome) {
        Notification n = construtor(c, CANAL_PERDIDA)
                .setSmallIcon(android.R.drawable.sym_call_missed)
                .setContentTitle("Ligação perdida")
                .setContentText(nome + " ligou para você.")
                .setAutoCancel(true)
                .setContentIntent(abrirApp(c, null, null))
                .build();
        c.getSystemService(NotificationManager.class).notify(NOTIF_PERDIDA, n);
    }

    static void avisoDePedido(Context c) {
        Notification n = construtor(c, CANAL_PERDIDA)
                .setSmallIcon(android.R.drawable.ic_menu_add)
                .setContentTitle("Pedido de contato")
                .setContentText("Alguém te adicionou pelo nome de usuário. Abra o Voz Inteira para ver quem é.")
                .setAutoCancel(true)
                .setContentIntent(abrirApp(c, null, null))
                .build();
        c.getSystemService(NotificationManager.class).notify(NOTIF_PEDIDO, n);
    }

    static int notifMensagem(String contatoId) { return 1000 + ((contatoId.hashCode() & 0x7fffffff) % 100000); }

    /** Aviso de mensagem nova. texto nulo = só de quem é (o serviço não abre a mensagem trancada). */
    static void avisoDeMensagem(Context c, String contatoId, String nome, String texto) {
        try {
            Notification publica = construtor(c, CANAL_MSG)
                    .setSmallIcon(android.R.drawable.sym_action_chat)
                    .setContentTitle("Mensagem nova no Voz Inteira").build();
            Notification.Builder b = construtor(c, CANAL_MSG)
                    .setSmallIcon(android.R.drawable.sym_action_chat)
                    .setContentTitle("Mensagem de " + nome)
                    .setContentText(texto == null ? "Abra para ler." : texto)
                    .setCategory(Notification.CATEGORY_MESSAGE)
                    .setVisibility(Notification.VISIBILITY_PRIVATE)
                    .setPublicVersion(publica)
                    .setAutoCancel(true)
                    .setOnlyAlertOnce(texto != null) // a troca do aviso sem texto pelo com texto não toca duas vezes
                    .setContentIntent(abrirApp(c, "conversa", contatoId));
            if (texto != null) b.setStyle(new Notification.BigTextStyle().bigText(texto));
            c.getSystemService(NotificationManager.class).notify(notifMensagem(contatoId), b.build());
        } catch (Exception e) { /* sem permissão de notificação */ }
    }

    static void cancelarNotificacao(Context c, int id) { c.getSystemService(NotificationManager.class).cancel(id); }

    @SuppressWarnings("deprecation")
    static synchronized void tocarToque(Context c) {
        pararToque();
        try {
            Uri u = RingtoneManager.getActualDefaultRingtoneUri(c, RingtoneManager.TYPE_RINGTONE);
            if (u == null) u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
            toque = RingtoneManager.getRingtone(c.getApplicationContext(), u);
            if (toque != null) {
                toque.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
                if (Build.VERSION.SDK_INT >= 28) toque.setLooping(true);
                toque.play();
            }
        } catch (Exception e) { /* sem toque */ }
        try {
            vibrador = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
            long[] padrao = {0, 800, 600, 800, 1800};
            if (vibrador != null) {
                if (Build.VERSION.SDK_INT >= 26) vibrador.vibrate(VibrationEffect.createWaveform(padrao, 0));
                else vibrador.vibrate(padrao, 0);
            }
        } catch (Exception e) { /* sem vibração */ }
    }

    static synchronized void pararToque() {
        try { if (toque != null) toque.stop(); } catch (Exception e) { /* nada */ }
        toque = null;
        try { if (vibrador != null) vibrador.cancel(); } catch (Exception e) { /* nada */ }
        vibrador = null;
    }
}
