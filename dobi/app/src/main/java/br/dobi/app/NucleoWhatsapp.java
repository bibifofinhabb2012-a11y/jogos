package br.dobi.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Núcleo do WhatsApp DE VERDADE: conversa com o bot Baileys (dobi/bot) que roda no Node dentro do celular
 * (ServicoBot + Node). A conexão com o WhatsApp é NÃO OFICIAL e PODE DERRUBAR O NÚMERO — o app avisa antes de parear.
 *
 * O bot abre um servidor só em 127.0.0.1 (Node.ENDERECO). Aqui:
 *  - iniciar: liga o ServicoBot, espera o servidor subir e escuta os eventos (SSE);
 *  - telefone: pede o pareamento por CÓDIGO (a pessoa digita o código no WhatsApp oficial);
 *  - conversas/mensagens/enviar: pelas rotas do bot.
 * Os ids das conversas do WhatsApp são JIDs (texto), mas a interface Nucleo usa long: mapeamos jid<->long aqui.
 */
final class NucleoWhatsapp implements Nucleo {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private Context ctx;
    private Retorno r;
    private Estado estado = Estado.INICIANDO; // deixa o Mensageiros usar este núcleo (não cai no demo)
    private volatile boolean parado = false;
    private Thread sse;

    private final Map<String, Long> idPorJid = new LinkedHashMap<>();
    private final Map<Long, String> jidPorId = new LinkedHashMap<>();
    private final AtomicLong prox = new AtomicLong(1);

    @Override public String nome() { return "WhatsApp"; }
    @Override public Estado estado() { return estado; }

    @Override public void iniciar(Context c, Retorno retorno) {
        this.ctx = c.getApplicationContext();
        this.r = retorno;
        parado = false;
        if (!Node.disponivel(ctx)) {
            mudar(Estado.SEM_BIBLIOTECA, "O WhatsApp não veio neste APK (o Node.js não foi embutido). Use o Telegram ou a demonstração.");
            return;
        }
        ServicoBot.ligar(ctx);
        mudar(Estado.INICIANDO, "Ligando o WhatsApp… (a conexão é não oficial e pode bloquear o número)");
        io.execute(this::aguardarEEscutar);
    }

    private void aguardarEEscutar() {
        // espera o servidor do bot subir (a 1ª vez descompacta o programa e liga o node: alguns segundos)
        boolean up = false;
        for (int i = 0; i < 90 && !parado; i++) {
            if (http("GET", "/saude", null) != null) { up = true; break; }
            dormir(1000);
        }
        if (parado) return;
        if (!up) { mudar(Estado.ERRO, "Não consegui ligar o WhatsApp. Veja se o Node veio no app."); return; }
        String est = http("GET", "/estado", null);
        if (est != null) tratarEstado(est);
        escutarEventos();
    }

    // ---------------------------------------------------------------- comandos da interface

    @Override public void telefone(String numero) {
        final String n = numero;
        io.execute(() -> {
            try {
                String resp = http("POST", "/telefone", new JSONObject().put("numero", n).toString());
                if (resp != null) tratarEstado(resp); // o SSE também avisa, mas isto dá resposta rápida
                else mudar(Estado.ERRO, "Não consegui pedir o código. Tente de novo.");
            } catch (Exception e) { mudar(Estado.ERRO, String.valueOf(e.getMessage())); }
        });
    }

    // o WhatsApp não digita código aqui (o código é mostrado e digitado no WhatsApp oficial)
    @Override public void codigo(String codigo) {}
    @Override public void senha(String senha) {}

    @Override public void pedirConversas() {
        io.execute(() -> {
            String resp = http("GET", "/conversas", null);
            if (resp != null) tratarConversas(resp);
        });
    }

    @Override public void pedirMensagens(long conversaId) {
        final String jid = jidPorId.get(conversaId);
        if (jid == null) { ui.post(() -> { if (r != null) r.mensagens(conversaId, new ArrayList<Mensagem>()); }); return; }
        io.execute(() -> {
            String resp = http("GET", "/mensagens?jid=" + enc(jid), null);
            List<Mensagem> ms = new ArrayList<>();
            try {
                if (resp != null) {
                    JSONArray a = new JSONObject(resp).optJSONArray("mensagens");
                    if (a != null) for (int i = 0; i < a.length(); i++) ms.add(paraMensagem(a.getJSONObject(i)));
                }
            } catch (Exception e) { /* lista vazia */ }
            ui.post(() -> { if (r != null) r.mensagens(conversaId, ms); });
        });
    }

    @Override public void enviarTexto(long conversaId, String texto) {
        final String jid = jidPorId.get(conversaId);
        if (jid == null) return;
        io.execute(() -> {
            try { http("POST", "/enviar", new JSONObject().put("jid", jid).put("texto", texto).toString()); }
            catch (Exception e) { mudar(Estado.ERRO, "Não consegui enviar: " + e.getMessage()); }
        });
    }

    @Override public void encerrar() {
        parado = true;
        r = null;
        if (sse != null) sse.interrupt();
        io.shutdownNow();
        if (ctx != null) ServicoBot.desligar(ctx);
    }

    // ---------------------------------------------------------------- eventos (SSE)

    private void escutarEventos() {
        sse = new Thread(() -> {
            while (!parado) {
                HttpURLConnection con = null;
                try {
                    con = (HttpURLConnection) new URL(Node.ENDERECO + "/eventos").openConnection();
                    con.setConnectTimeout(5000);
                    con.setReadTimeout(0); // fica aberto
                    try (BufferedReader br = new BufferedReader(new InputStreamReader(con.getInputStream(), StandardCharsets.UTF_8))) {
                        StringBuilder dados = new StringBuilder();
                        String linha;
                        while (!parado && (linha = br.readLine()) != null) {
                            if (linha.startsWith("data: ")) dados.append(linha.substring(6));
                            else if (linha.isEmpty() && dados.length() > 0) {
                                tratarEvento(dados.toString());
                                dados.setLength(0);
                            }
                        }
                    }
                } catch (Exception e) {
                    // caiu: tenta de novo depois de um instante
                } finally { if (con != null) con.disconnect(); }
                if (!parado) dormir(2000);
            }
        }, "dobi-wa-sse");
        sse.start();
    }

    private void tratarEvento(String json) {
        try {
            JSONObject o = new JSONObject(json);
            String tipo = o.optString("tipo");
            switch (tipo) {
                case "estado": tratarEstado(json); break;
                case "conversas": tratarConversas(json); break;
                case "mensagem": {
                    JSONObject cj = o.optJSONObject("conversa");
                    JSONObject mj = o.optJSONObject("mensagem");
                    if (cj != null && mj != null) {
                        final Conversa c = paraConversa(cj);
                        final Mensagem m = paraMensagem(mj);
                        ui.post(() -> { if (r != null) r.mensagemNova(c, m); });
                    }
                    break;
                }
                case "apagada": /* a 'mensagem' seguinte já traz apagada=true */ break;
                default: break;
            }
        } catch (Exception e) { /* evento estranho: ignora */ }
    }

    private void tratarEstado(String json) {
        try {
            JSONObject o = new JSONObject(json);
            String s = o.optString("estado");
            switch (s) {
                case "precisa_numero":
                    mudar(Estado.ESPERA_TELEFONE, "Digite o seu número do WhatsApp com o código do país para parear.");
                    break;
                case "parear": {
                    String cod = o.optString("codigo");
                    mudar(Estado.PAREAR, "Código de pareamento: " + cod + ".\n\n"
                            + "No WhatsApp oficial, toque em Aparelhos conectados, depois Conectar um aparelho, "
                            + "depois Conectar com o número de telefone, e digite esse código. "
                            + "Assim que conectar, o Dobi abre as suas conversas.");
                    break;
                }
                case "conectado":
                    mudar(Estado.PRONTO, "WhatsApp conectado.");
                    pedirConversas();
                    break;
                case "desconectado":
                    mudar(Estado.ESPERA_TELEFONE, "O WhatsApp desconectou este aparelho. Pareie de novo: digite o número.");
                    break;
                case "reconectando":
                case "conectando":
                case "iniciando":
                default:
                    mudar(Estado.INICIANDO, "Ligando o WhatsApp…");
                    break;
            }
        } catch (Exception e) { /* ignora */ }
    }

    private void tratarConversas(String json) {
        try {
            JSONArray a = new JSONObject(json).optJSONArray("conversas");
            final List<Conversa> lista = new ArrayList<>();
            if (a != null) for (int i = 0; i < a.length(); i++) lista.add(paraConversa(a.getJSONObject(i)));
            ui.post(() -> { if (r != null) r.conversas(lista); });
        } catch (Exception e) { /* ignora */ }
    }

    // ---------------------------------------------------------------- conversões

    private Conversa paraConversa(JSONObject o) {
        String jid = o.optString("id");
        long id = idDe(jid);
        Conversa c = new Conversa(id, o.optString("nome", jid));
        c.grupo = o.optBoolean("grupo", false);
        c.ultima = o.optString("ultima", "");
        c.naoLidas = o.optInt("naoLidas", 0);
        return c;
    }

    private Mensagem paraMensagem(JSONObject o) {
        long id = Math.abs(o.optString("id", "").hashCode());
        Mensagem m = new Mensagem(id, o.optBoolean("minha", false), o.optString("texto", ""));
        String autor = o.optString("autor", "");
        if (!autor.isEmpty()) m.autor = autor;
        long q = o.optLong("quando", 0);
        if (q > 0) m.quando = q;
        m.apagada = o.optBoolean("apagada", false);
        return m;
    }

    private synchronized long idDe(String jid) {
        Long id = idPorJid.get(jid);
        if (id == null) { id = prox.getAndIncrement(); idPorJid.put(jid, id); jidPorId.put(id, jid); }
        return id;
    }

    // ---------------------------------------------------------------- HTTP e avisos

    /** GET/POST simples ao bot. Devolve o corpo (texto) ou null se falhou. */
    private String http(String metodo, String caminho, String corpo) {
        HttpURLConnection con = null;
        try {
            con = (HttpURLConnection) new URL(Node.ENDERECO + caminho).openConnection();
            con.setConnectTimeout(5000);
            con.setReadTimeout(20000);
            con.setRequestMethod(metodo);
            if (corpo != null) {
                con.setDoOutput(true);
                con.setRequestProperty("content-type", "application/json; charset=utf-8");
                try (OutputStream os = con.getOutputStream()) { os.write(corpo.getBytes(StandardCharsets.UTF_8)); }
            }
            int cod = con.getResponseCode();
            InputStream in = cod >= 200 && cod < 300 ? con.getInputStream() : con.getErrorStream();
            if (in == null) return cod >= 200 && cod < 300 ? "" : null;
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[4096]; int n;
            while ((n = in.read(b)) > 0) o.write(b, 0, n);
            String texto = new String(o.toByteArray(), StandardCharsets.UTF_8);
            return cod >= 200 && cod < 300 ? texto : null;
        } catch (Exception e) {
            return null;
        } finally { if (con != null) con.disconnect(); }
    }

    private static String enc(String s) {
        try { return java.net.URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; }
    }

    private void dormir(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { /* parado */ } }

    private void mudar(Estado e, String detalhe) {
        estado = e;
        ui.post(() -> { if (r != null) r.estado(estado, detalhe); });
    }
}
