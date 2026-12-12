package br.dobi.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Núcleo de demonstração: sem internet, só para experimentar as telas com o TalkBack
 * enquanto o núcleo real do Telegram (NucleoTdlib) não entra. Deixa claro na tela que é demonstração.
 * O "login" aceita qualquer número e qualquer código 12345.
 */
final class NucleoDemo implements Nucleo {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private Retorno r;
    private Estado estado = Estado.INICIANDO;

    private final List<Conversa> conversas = new ArrayList<>();
    private final Map<Long, List<Mensagem>> mensagens = new HashMap<>();
    private long proximoId = 1000;
    private final Mensageiros.Rede rede;

    NucleoDemo(Mensageiros.Rede rede) { this.rede = rede == null ? Mensageiros.Rede.TELEGRAM : rede; }

    @Override public String nome() { return rede.nome + " (demonstração, sem internet)"; }

    @Override public void iniciar(Context c, Retorno retorno) {
        this.r = retorno;
        mudar(Estado.ESPERA_TELEFONE, "Digite um número para experimentar (demonstração).");
    }

    @Override public void telefone(String numero) {
        mudar(Estado.ESPERA_CODIGO, "Código enviado (na demonstração é 12345).");
    }

    @Override public void codigo(String codigo) {
        if ("12345".equals(codigo.trim())) {
            montarDemonstracao();
            mudar(Estado.PRONTO, "Conectado (demonstração).");
            ui.post(() -> { if (r != null) r.conversas(new ArrayList<>(conversas)); });
        } else {
            mudar(Estado.ESPERA_CODIGO, "Código errado. Na demonstração é 12345.");
        }
    }

    @Override public void senha(String senha) { /* a demonstração não pede senha */ }

    @Override public void pedirConversas() {
        ui.post(() -> { if (r != null) r.conversas(new ArrayList<>(conversas)); });
    }

    @Override public void pedirMensagens(long conversaId) {
        List<Mensagem> m = mensagens.get(conversaId);
        if (m == null) m = new ArrayList<>();
        final List<Mensagem> copia = new ArrayList<>(m);
        ui.post(() -> { if (r != null) r.mensagens(conversaId, copia); });
    }

    @Override public boolean enviaAudio() { return true; }

    @Override public void enviarAudio(long conversaId, byte[] wav, int segundos) {
        List<Mensagem> m = mensagens.get(conversaId);
        if (m == null) { m = new ArrayList<>(); mensagens.put(conversaId, m); }
        m.add(new Mensagem(proximoId++, true, "nota de voz, " + segundos + (segundos == 1 ? " segundo" : " segundos")));
        pedirMensagens(conversaId);
    }

    @Override public void enviarTexto(long conversaId, String texto) {
        List<Mensagem> m = mensagens.get(conversaId);
        if (m == null) { m = new ArrayList<>(); mensagens.put(conversaId, m); }
        m.add(new Mensagem(proximoId++, true, texto));
        pedirMensagens(conversaId);
        // na demonstração, o "contato" responde curto depois de um instante
        final long id = conversaId;
        ui.postDelayed(() -> {
            List<Mensagem> l = mensagens.get(id);
            if (l == null) return;
            Mensagem resp = new Mensagem(proximoId++, false, "Isto é só uma demonstração 🙂");
            resp.autor = nomeDa(id);
            l.add(resp);
            Conversa c = conversaDe(id);
            if (c != null) c.ultima = resp.texto;
            pedirMensagens(id);
            if (r != null && c != null) r.mensagemNova(c, resp);
        }, 1200);
    }

    @Override public Estado estado() { return estado; }

    @Override public void encerrar() { r = null; }

    // ---- interno ----

    private void mudar(Estado e, String detalhe) {
        estado = e;
        ui.post(() -> { if (r != null) r.estado(estado, detalhe); });
    }

    private Conversa conversaDe(long id) {
        for (Conversa c : conversas) if (c.id == id) return c;
        return null;
    }

    private String nomeDa(long id) {
        Conversa c = conversaDe(id);
        return c != null ? c.nome : "Contato";
    }

    private void montarDemonstracao() {
        conversas.clear();
        mensagens.clear();
        Conversa a = new Conversa(1, "Maria (demonstração)");
        a.ultima = "Oi! Tudo bem?";
        a.naoLidas = 1;
        Conversa b = new Conversa(2, "Grupo da família (demonstração)");
        b.grupo = true;
        b.ultima = "João: cheguei em casa";
        conversas.add(a);
        conversas.add(b);

        List<Mensagem> ma = new ArrayList<>();
        Mensagem m1 = new Mensagem(1, false, "Oi! Tudo bem?");
        m1.autor = "Maria";
        ma.add(m1);
        mensagens.put(1L, ma);

        List<Mensagem> mb = new ArrayList<>();
        Mensagem m2 = new Mensagem(2, false, "cheguei em casa");
        m2.autor = "João";
        mb.add(m2);
        mensagens.put(2L, mb);
    }
}
