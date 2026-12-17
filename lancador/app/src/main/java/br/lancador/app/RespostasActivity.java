package br.lancador.app;

import android.content.Intent;
import android.os.Bundle;

import java.util.ArrayList;
import java.util.List;

/**
 * Respostas automáticas (2.27): um lugar só para ver quem está respondendo as mensagens do WhatsApp sozinho e escolher UMA forma.
 * Antes eram três lugares (Modo ausente, Atendimento dos clientes e o modo da Ágata no Atendente) e dava para deixar mais
 * de um ligado sem perceber. Aqui aparece o que está ligado, e escolher uma forma desliga as outras.
 *  - nenhuma: ninguém responde por você;
 *  - recado: a SUA mensagem (ou uma que a Ágata escreve), uma vez por pessoa e só de novo depois de 6 horas (Ausente);
 *  - atendimento: a Ágata atende clientes direto pelo Lançador, com mensagens prontas e IA (Atendimento);
 *  - atendente: a Ágata atende pelo Atendente, em modo IA ou recado (AtendenteApp / Secretaria).
 */
public class RespostasActivity extends TelaBase {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        fixarTitulo("Respostas automáticas");
        botaoBarra("Voltar", this::finish);
        botaoBarra("Ajuda", () -> startActivity(new Intent(this, ConfigActivity.class).putExtra("secao", "ajuda:Respostas automáticas")));
    }

    @Override protected void onResume() { super.onResume(); desenhar(); }
    @Override protected boolean querGestos() { return true; }
    @Override protected boolean deslizou(int dx, int dy) { if (dx > 0) { finish(); return true; } return false; }

    // ---------------------------------------------------------------- o que está ligado

    static boolean recadoLigado(android.content.Context c) { return Ausente.ligado(c); }
    static boolean atendimentoLigado(android.content.Context c) { return Atendimento.ligado(c); }
    static boolean atendenteLigado(android.content.Context c) { return AtendenteApp.respondendoSozinha(c); }

    /** Os nomes do que está respondendo agora (vazio = ninguém). */
    static List<String> ligados(android.content.Context c) {
        List<String> l = new ArrayList<>();
        if (recadoLigado(c)) l.add("Meu recado (Modo ausente)");
        if (atendimentoLigado(c)) l.add("Atendimento dos clientes");
        if (atendenteLigado(c)) l.add(Persona.nome(c) + " pelo Atendente (" + (AtendenteApp.modoAtende(c).equals("recado") ? "recado" : "IA") + ")");
        return l;
    }

    private void desenhar() {
        limpar();
        String n = Persona.nome(this);
        texto("Aqui você vê o que responde as suas mensagens do WhatsApp sozinho e escolhe uma forma só. "
                + "Escolher uma desliga as outras. Precisa do acesso às notificações e das notificações do WhatsApp ligadas.");
        if (!Avisos.permitido(this)) entrada("Permitir o acesso às notificações", "sem ele nada responde sozinho",
                () -> startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")));

        List<String> on = ligados(this);
        cabecalho("Quem responde agora");
        if (on.isEmpty()) texto("Ninguém. Nada responde as suas mensagens sozinho.");
        else if (on.size() == 1) texto("Só: " + on.get(0) + ".");
        else {
            texto("Atenção: mais de uma forma está ligada ao mesmo tempo: " + String.join("; ", on) + ".");
            linha("Deixar só o meu recado", null, () -> aplicar("recado"), null);
            linha("Desligar todas", null, () -> aplicar("nenhuma"), null);
        }

        boolean so = on.size() <= 1;
        cabecalho("Como responder");
        opcao("Ninguém responde por mim", so && on.isEmpty(), () -> aplicar("nenhuma"));
        opcao("Meu recado", so && recadoLigado(this), () -> aplicar("recado"));
        opcao(n + " atende clientes no Lançador", so && atendimentoLigado(this), () -> aplicar("atendimento"));
        opcao(n + " atende pelo Atendente", so && atendenteLigado(this), () -> aplicar("atendente"));

        if (recadoLigado(this)) recado(n);
        if (atendimentoLigado(this)) {
            cabecalho("Atendimento dos clientes");
            entrada("Ajustar o atendimento", "negócio, mensagens prontas, agenda",
                    () -> startActivity(new Intent(this, AtendimentoActivity.class)));
        }
        if (atendenteLigado(this)) atendente(n);

        cabecalho("O que a " + n + " deixou passar");
        int dp = Recursos.listaPassou(this).size();
        entrada("Mensagens que ficaram sem aviso", dp == 0 ? "nenhuma anotada" : dp + " anotadas",
                () -> startActivity(new Intent(this, ConfigActivity.class).putExtra("secao", "passou")));

        cabecalho("O que já respondeu");
        List<String> r = new ArrayList<>();
        for (String s : Ausente.quemChamou(this)) r.add("Recado para " + s);
        r.addAll(AtendenteApp.registro(this));
        if (r.isEmpty()) texto("Nada ainda.");
        else {
            for (int k = 0; k < Math.min(15, r.size()); k++) texto("• " + r.get(k));
            linha("Limpar a lista", null, () -> { Ausente.limparLog(this); AtendenteApp.limparRegistro(this); desenhar(); falar("Lista limpa."); }, null);
        }
    }

    // ---------------------------------------------------------------- meu recado

    private void recado(String n) {
        cabecalho("Meu recado");
        texto("Cada pessoa que escrever recebe esta mensagem uma vez, e só de novo depois de 6 horas. Grupos não.");
        texto("Mensagem agora: " + Ausente.mensagemFinal(this));
        linha("Escrever a minha mensagem", "o {nome} vira " + n, () ->
                pedirTexto("Sua mensagem (o {nome} vira " + n + ")", Ausente.mensagem(this), t -> {
                    Ausente.definirMensagem(this, t); desenhar(); falar("Mensagem salva.");
                }), null);
        linha("Pedir a " + n + " para escrever", "a IA monta o recado do seu jeito", this::pedirIA, null);
        linha("Ouvir como vai ficar", null, () -> falar(Ausente.mensagemFinal(this)), null);
        linha("Voltar à mensagem sugerida", null, () -> { Ausente.definirMensagem(this, ""); desenhar(); falar("Voltou à mensagem sugerida."); }, null);

        cabecalho("Horário do recado");
        boolean hor = Ausente.horario(this);
        interruptor("Só num horário", hor ? "fora dele, o recado não vai" : "responde a qualquer hora", hor, v -> { Ausente.horario(this, v); desenhar(); });
        if (hor) {
            entrada("Das " + Ausente.horaDe(this) + "h às " + Ausente.horaAte(this) + "h", "tocar para mudar", () ->
                    escolherHora("A partir de que hora", de -> escolherHora("Até que hora", ate -> { Ausente.horas(this, de, ate); desenhar(); })));
        }

        cabecalho("Áudio do recado");
        if (!AudioOpus.disponivel()) texto("Precisa do Android 10 ou mais novo para mandar áudio.");
        else if (!AtendenteApp.ligado(this)) {
            texto("Para o recado sair em áudio, na voz de " + n + ", ligue o Atendente na mesma conta de WhatsApp. Sem ele, o recado vai em texto.");
            entrada("Ir para Mais apps", null, () -> startActivity(new Intent(this, ConfigActivity.class).putExtra("secao", "complementos")));
        } else {
            boolean aud = Ausente.responderEmAudio(this);
            interruptor("Responder em áudio", aud ? "na voz de " + n + ", reserva em texto" : "em texto", aud, v -> { Ausente.responderEmAudio(this, v); desenhar(); });
        }
        entrada("Avatar do recado", "um visual à parte da tela inicial", () ->
                startActivity(new Intent(this, ConfigActivity.class).putExtra("secao", "avatar_ausente")));
    }

    // ---------------------------------------------------------------- a assistente pelo Atendente

    private void atendente(String n) {
        final String modo = AtendenteApp.modoAtende(this);
        cabecalho("Como " + n + " responde");
        opcao("Responde cada mensagem com IA", modo.equals("agata"), () -> { AtendenteApp.definirModo(this, "agata"); desenhar(); falar(n + " vai responder cada mensagem."); });
        opcao("Deixa um recado", modo.equals("recado"), () -> { AtendenteApp.definirModo(this, "recado"); desenhar(); falar(n + " vai deixar um recado."); });
        texto("O Atendente fica quieto (sem o menu) e precisa estar ligado na mesma conta de WhatsApp.");
        interruptor("Responder em áudio", "na voz de " + n + "; se não der, vai em texto", AtendenteApp.responderAudio(this), v -> AtendenteApp.responderAudio(this, v));
        if (modo.equals("agata"))
            interruptor("Confirmar antes de enviar", "mostra a resposta e espera você tocar em Mandar",
                    AtendenteApp.confirmar(this), v -> AtendenteApp.confirmar(this, v));
        if (modo.equals("recado")) {
            String rec = AtendenteApp.recado(this);
            entrada("O recado de " + n, rec.length() > 42 ? rec.substring(0, 42) + "…" : rec,
                    () -> pedirTexto("O recado de " + n, AtendenteApp.recado(this), t -> { AtendenteApp.recado(this, t); desenhar(); }));
        }
        cabecalho("Quando " + n + " atende");
        interruptor("Só contatos salvos", "ignora números desconhecidos; grupos são sempre ignorados", AtendenteApp.soSalvos(this), v -> AtendenteApp.soSalvos(this, v));
        if (modo.equals("agata"))
            interruptor("Entender áudios", "transcreve o áudio do cliente antes de responder", AtendenteApp.responderAudios(this), v -> AtendenteApp.responderAudios(this, v));
        boolean hor = AtendenteApp.horario(this);
        interruptor("Só num horário", "fora dele, " + n + " deixa o recado", hor, v -> { AtendenteApp.horario(this, v); desenhar(); });
        if (hor) entrada("Das " + AtendenteApp.horaDe(this) + "h às " + AtendenteApp.horaAte(this) + "h", "tocar para mudar", () ->
                escolherHora("A partir de que hora", de -> escolherHora("Até que hora", ate -> { AtendenteApp.horas(this, de, ate); desenhar(); })));
        final int[] tetos = {10, 20, 40, 60, 100};
        entrada("Limite por hora", AtendenteApp.teto(this) + " respostas, evita excesso", () -> {
            List<Object[]> as = new ArrayList<>();
            for (int t : tetos) as.add(acao(t + " por hora", () -> { AtendenteApp.teto(this, t); desenhar(); }));
            menu("Limite por hora", as);
        });
    }

    private interface AoHora { void hora(int h); }

    private void escolherHora(String titulo, AoHora ao) {
        List<Object[]> as = new ArrayList<>();
        for (int hh = 0; hh < 24; hh++) { final int x = hh; as.add(acao(x + "h", () -> ao.hora(x))); }
        menu(titulo, as);
    }

    // ---------------------------------------------------------------- escolher

    private void aplicar(String qual) {
        String n = Persona.nome(this);
        boolean rec = qual.equals("recado"), atd = qual.equals("atendimento"), atn = qual.equals("atendente");
        if (atn && !AtendenteApp.ligado(this)) { falar("O Atendente não está ligado ao Lançador. Ligue em Configurações, Mais apps, Atendente."); return; }
        if (Ausente.ligado(this) != rec) Ausente.ligar(this, rec);
        if (Atendimento.ligado(this) != atd) Atendimento.prefs(this).edit().putBoolean("ligado", atd).apply();
        String modo = AtendenteApp.modoAtende(this);
        boolean modoSozinha = modo.equals("agata") || modo.equals("recado");
        if (atn) { if (!modoSozinha) AtendenteApp.definirModo(this, "agata"); }
        else if (modoSozinha) AtendenteApp.definirModo(this, "robo");
        desenhar();
        falar(rec ? "Ligado: meu recado. As outras formas foram desligadas."
                : atd ? "Ligado: " + n + " atende clientes. As outras formas foram desligadas."
                : atn ? "Ligado: " + n + " pelo Atendente. As outras formas foram desligadas."
                : "Tudo desligado. Ninguém responde por você.");
    }

    private void pedirIA() {
        if (!IA.temTexto(this)) { falar("Para isso preciso de uma IA. Insira uma chave em Serviços e chaves."); return; }
        final String n = Persona.nome(this);
        pedirTexto("Como você quer o recado? (ex.: estou dormindo, volto de manhã)", "", pedido -> {
            falar("Pensando.");
            new Thread(() -> {
                try {
                    List<Object> partes = new ArrayList<>();
                    partes.add("Escreva uma mensagem curta e gentil de resposta automática do WhatsApp, em primeira pessoa, como a assistente "
                            + n + " respondendo por quem não pode atender agora. Contexto de quem pediu: " + pedido.trim() + ". "
                            + "Uma ou duas frases, sem supor o gênero de quem escreve nem de quem recebe, com no máximo um emoji. "
                            + "Pode usar {nome} no lugar do nome da assistente. Responda só com a mensagem, sem aspas nem explicações.");
                    final String msg = IA.perguntar(this, partes, Persona.instrucao(this)).trim().replaceAll("^\"|\"$", "");
                    h.post(() -> pedirTexto("Que tal assim? (edite se quiser)", msg, t -> { Ausente.definirMensagem(this, t); desenhar(); falar("Mensagem salva."); }));
                } catch (Exception e) { h.post(() -> falar("Não consegui agora. Tente de novo.")); }
            }).start();
        });
    }
}
