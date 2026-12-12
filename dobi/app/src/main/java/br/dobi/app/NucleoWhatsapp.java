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
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

/**
 * Núcleo do WhatsApp (fase 2). AVISO: o WhatsApp NÃO tem API oficial para conta pessoal. Isto usa a biblioteca NÃO OFICIAL
 * Baileys, que FERE OS TERMOS do WhatsApp e PODE FAZER O NÚMERO SER BLOQUEADO. Quem usa assumiu o risco.
 *
 * Como funciona: o app roda a ponte (dobi/bot, em Node.js, ver Node.java) na própria máquina e conversa com ela por HTTP
 * em 127.0.0.1 (porta 38160, com um token que só o app e a ponte sabem). Aqui só há um cliente dessa API.
 * A entrada é por código de pareamento (sem câmera): o app mostra um código de 8 letras e a pessoa digita no WhatsApp oficial,
 * em Aparelhos conectados > Conectar com número de telefone.
 */
final class NucleoWhatsapp implements Nucleo {
    private static Process processo;
    private static String token;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private volatile Retorno r;
    private volatile Estado estado = Estado.INICIANDO;
    private volatile boolean rodando;
    private Context app;
    private String ultimoAviso = "";

    NucleoWhatsapp() {}

    @Override public String nome() { return "WhatsApp"; }
    @Override public Estado estado() { return estado; }

    @Override public void iniciar(Context c, Retorno retorno) {
        this.app = c.getApplicationContext();
        this.r = retorno;
        this.rodando = true;
        mudar(Estado.INICIANDO, "Iniciando o WhatsApp. Pode levar alguns segundos.");
        new Thread(this::laco, "dobi-whatsapp").start();
    }

    // ---------------------------------------------------------------- a ponte (processo node)

    private static synchronized void ligarPonte(Context c) throws Exception {
        if (processo != null && processo.isAlive()) return;
        Node.preparar(c);
        if (token == null) {
            byte[] b = new byte[16];
            new SecureRandom().nextBytes(b);
            StringBuilder s = new StringBuilder();
            for (byte x : b) s.append(String.format("%02x", x));
            token = s.toString();
        }
        processo = Node.comando(c, token).start();
        final Process p = processo;
        Thread t = new Thread(() -> { // esvazia a saída para o node não travar
            try (BufferedReader l = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                while (l.readLine() != null) { /* o registro da ponte não é guardado */ }
            } catch (Exception ignorado) { }
        }, "dobi-node-saida");
        t.setDaemon(true);
        t.start();
    }

    private void laco() {
        try {
            if (!Node.temNode(app)) {
                mudar(Estado.ERRO, "Esta versão do Dobi não trouxe o motor do WhatsApp (Node.js). Use o Telegram ou instale uma versão completa.");
                return;
            }
            ligarPonte(app);
        } catch (Throwable e) {
            mudar(Estado.ERRO, "Não consegui iniciar o WhatsApp: " + e.getMessage());
            return;
        }
        long seq = -1;
        int semResposta = 0;
        while (rodando) {
            try {
                JSONObject s = pegar("/estado", 5000);
                semResposta = 0;
                Estado novo = traduzir(s.optString("situacao"));
                String codigo = s.optString("codigo", "");
                String detalhe = null;
                if (novo == Estado.MOSTRA_CODIGO) detalhe = codigo;
                else if ("desconectado".equals(s.optString("situacao"))) detalhe = "O WhatsApp desconectou este aparelho. Conecte de novo.";
                else if (novo == Estado.ESPERA_TELEFONE) detalhe = "Digite o número do WhatsApp para conectar.";
                else if (novo == Estado.PRONTO) detalhe = "WhatsApp conectado.";
                if (novo != null && (novo != estado || (detalhe != null && !detalhe.equals(ultimoAviso)))) {
                    ultimoAviso = detalhe == null ? "" : detalhe;
                    mudar(novo, detalhe);
                }
                if (estado == Estado.PRONTO) {
                    if (seq < 0) seq = pegar("/eventos?desde=0&espera=0", 5000).optLong("seq", 0);
                    JSONObject ev = pegar("/eventos?desde=" + seq + "&espera=20", 35000);
                    seq = ev.optLong("seq", seq);
                    JSONArray lista = ev.optJSONArray("eventos");
                    for (int i = 0; lista != null && i < lista.length(); i++) tratarEvento(lista.getJSONObject(i));
                } else {
                    seq = -1;
                    Thread.sleep(1500);
                }
            } catch (InterruptedException e) {
                return;
            } catch (Exception e) {
                // a ponte ainda está subindo, ou caiu: espera e tenta; depois de um tempo, desiste com aviso claro
                if (++semResposta > 40) { mudar(Estado.ERRO, "A ponte do WhatsApp não respondeu. Feche e abra o Dobi."); return; }
                try { Thread.sleep(1500); } catch (InterruptedException i) { return; }
            }
        }
    }

    private Estado traduzir(String situacao) {
        switch (situacao) {
            case "conectado": return Estado.PRONTO;
            case "aguardando_pareamento": return Estado.MOSTRA_CODIGO;
            case "sem_conta":
            case "desconectado": return Estado.ESPERA_TELEFONE;
            case "reconectando": return estado == Estado.PRONTO ? null : Estado.INICIANDO; // queda curta: não troca de tela
            default: return Estado.INICIANDO;
        }
    }

    private void tratarEvento(JSONObject e) throws Exception {
        if (!"mensagem".equals(e.optString("tipo"))) return;
        Conversa c = conversaDe(e.getJSONObject("conversa"));
        Mensagem m = mensagemDe(e.getJSONObject("mensagem"));
        // só avisa o que é novo de verdade (o histórico que chega ao conectar não vira uma enxurrada de avisos)
        if (!m.minha && System.currentTimeMillis() - m.quando < 120000) ui.post(() -> { if (r != null) r.mensagemNova(c, m); });
        else if (!m.minha) { /* antiga: só fica na conversa */ }
        // a mensagem apagada é re-enviada pelo "mensagem" apenas quando muda; a tela se atualiza ao reabrir a conversa
    }

    // ---------------------------------------------------------------- ações da pessoa

    @Override public void telefone(String numero) {
        new Thread(() -> {
            try {
                JSONObject corpo = new JSONObject().put("telefone", numero);
                JSONObject resp = enviar("/parear", corpo.toString(), 40000);
                ultimoAviso = resp.optString("codigo");
                mudar(Estado.MOSTRA_CODIGO, resp.optString("codigo"));
            } catch (Exception e) {
                avisar("Não consegui pedir o código: " + e.getMessage());
            }
        }, "dobi-parear").start();
    }

    @Override public void codigo(String codigo) { /* o WhatsApp não pede código aqui: quem digita é a pessoa, no WhatsApp oficial */ }
    @Override public void senha(String senha) { }

    @Override public void pedirConversas() {
        new Thread(() -> {
            try {
                JSONArray a = pegar("/conversas", 10000).getJSONArray("conversas");
                final List<Conversa> l = new ArrayList<>();
                for (int i = 0; i < a.length(); i++) l.add(conversaDe(a.getJSONObject(i)));
                ui.post(() -> { if (r != null) r.conversas(l); });
            } catch (Exception e) { avisar("Não consegui carregar as conversas: " + e.getMessage()); }
        }, "dobi-conversas").start();
    }

    @Override public void pedirMensagens(long conversaId) {
        new Thread(() -> {
            try {
                JSONArray a = pegar("/mensagens/" + conversaId, 10000).getJSONArray("mensagens");
                final List<Mensagem> l = new ArrayList<>();
                for (int i = 0; i < a.length(); i++) l.add(mensagemDe(a.getJSONObject(i)));
                ui.post(() -> { if (r != null) r.mensagens(conversaId, l); });
            } catch (Exception e) { avisar("Não consegui carregar as mensagens: " + e.getMessage()); }
        }, "dobi-mensagens").start();
    }

    @Override public void enviarTexto(long conversaId, String texto) {
        new Thread(() -> {
            try {
                enviar("/enviar", new JSONObject().put("conversa", conversaId).put("texto", texto).toString(), 30000);
                pedirMensagens(conversaId);
            } catch (Exception e) { avisar("Não consegui enviar: " + e.getMessage()); }
        }, "dobi-enviar").start();
    }

    @Override public boolean enviaAudio() { return true; }

    @Override public void enviarAudio(long conversaId, byte[] wav, int segundos) {
        new Thread(() -> {
            try {
                HttpURLConnection h = (HttpURLConnection) new URL(Node.ENDERECO + "/audio/" + conversaId).openConnection();
                try {
                    h.setRequestMethod("POST");
                    h.setConnectTimeout(3000);
                    h.setReadTimeout(60000);
                    h.setRequestProperty("X-Token", token == null ? "" : token);
                    h.setRequestProperty("Content-Type", "audio/wav");
                    h.setDoOutput(true);
                    h.setFixedLengthStreamingMode(wav.length);
                    try (OutputStream o = h.getOutputStream()) { o.write(wav); }
                    int codigo = h.getResponseCode();
                    if (codigo >= 400) {
                        InputStream e = h.getErrorStream();
                        String t = e == null ? "" : new String(e.readAllBytes(), StandardCharsets.UTF_8);
                        String msg = t.isEmpty() ? "erro " + codigo : new JSONObject(t).optString("erro", "erro " + codigo);
                        throw new Exception(msg);
                    }
                } finally { h.disconnect(); }
                avisar("Nota de voz enviada.");
                pedirMensagens(conversaId);
            } catch (Exception e) { avisar("Não consegui enviar a nota de voz: " + e.getMessage()); }
        }, "dobi-audio").start();
    }

    @Override public void encerrar() {
        rodando = false; // só para de ouvir; a ponte continua ligada (a sessão do WhatsApp não cai ao trocar de tela)
    }

    // ---------------------------------------------------------------- conversa com a ponte

    private static Conversa conversaDe(JSONObject j) {
        Conversa c = new Conversa(j.optLong("id"), j.optString("nome"));
        c.ultima = j.optString("ultima");
        c.naoLidas = j.optInt("naoLidas");
        c.grupo = j.optBoolean("grupo");
        return c;
    }

    private static Mensagem mensagemDe(JSONObject j) {
        Mensagem m = new Mensagem(j.optLong("id"), j.optBoolean("minha"), j.optString("texto"));
        m.autor = j.optString("autor");
        m.quando = j.optLong("quando", System.currentTimeMillis());
        m.apagada = j.optBoolean("apagada");
        return m;
    }

    private JSONObject pegar(String caminho, int leitura) throws Exception { return chamar("GET", caminho, null, leitura); }
    private JSONObject enviar(String caminho, String corpo, int leitura) throws Exception { return chamar("POST", caminho, corpo, leitura); }

    private static JSONObject chamar(String metodo, String caminho, String corpo, int leitura) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(Node.ENDERECO + caminho).openConnection();
        try {
            h.setRequestMethod(metodo);
            h.setConnectTimeout(3000);
            h.setReadTimeout(leitura);
            h.setRequestProperty("X-Token", token == null ? "" : token);
            if (corpo != null) {
                h.setDoOutput(true);
                h.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                try (OutputStream o = h.getOutputStream()) { o.write(corpo.getBytes(StandardCharsets.UTF_8)); }
            }
            int codigo = h.getResponseCode();
            InputStream in = codigo >= 400 ? h.getErrorStream() : h.getInputStream();
            String texto = "";
            if (in != null) {
                java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
                byte[] b = new byte[8192];
                int n;
                while ((n = in.read(b)) > 0) o.write(b, 0, n);
                texto = o.toString("UTF-8");
            }
            JSONObject j = texto.isEmpty() ? new JSONObject() : new JSONObject(texto);
            if (codigo >= 400) throw new Exception(j.optString("erro", "erro " + codigo));
            return j;
        } finally {
            h.disconnect();
        }
    }

    private void mudar(Estado e, String detalhe) {
        estado = e;
        ui.post(() -> { if (r != null) r.estado(e, detalhe); });
    }

    private void avisar(String texto) {
        ui.post(() -> { if (r != null) r.aviso(texto); });
    }
}
