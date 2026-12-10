package br.lancador.app;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.FrameLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Atendimento (1.7): a tela de ajustes da secretária do WhatsApp. Tudo numa lista só, com seções; cada coisa abre uma
 * subtela (o extra "parte"). Ações do TalkBack nas mensagens prontas, pedidos e conversas pausadas.
 */
public class AtendimentoActivity extends TelaBase {
    private static final int P_PERM = 1;
    private String parte = "";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        fixarTitulo("Atendimento dos clientes");
        botaoBarra("Voltar", this::voltar);
    }

    @Override protected void onResume() { super.onResume(); desenhar(); }
    @Override protected boolean querGestos() { return true; }
    @Override protected boolean deslizou(int dx, int dy) { if (dx != 0) { if (parte.isEmpty()) voltarDeslizando(dx); else voltar(); return true; } return false; }
    @Override public void onBackPressed() { voltar(); }

    private void voltar() {
        if (parte.isEmpty()) { finish(); return; }
        parte = "";
        desenhar();
        focarTitulo();
    }

    private SharedPreferences p() { return Atendimento.prefs(this); }
    private void abrir(String qual) { parte = qual; desenhar(); focarTitulo(); }

    private void desenhar() {
        limpar();
        switch (parte) {
            case "ficha": ficha(); return;
            case "prontas": prontas(); return;
            case "agenda": agenda(); return;
            case "pessoas": pessoas(); return;
            case "registro": registro(); return;
            default: inicio();
        }
    }

    // ---------------------------------------------------------------- Início

    private void inicio() {
        fixarTitulo("Atendimento dos clientes");
        texto("O Lançador responde os seus clientes no WhatsApp pela notificação, como uma secretária: conta os serviços e valores, "
                + "passa o Pix, oferece os horários livres da sua agenda e marca a consulta. Nunca responde grupos nem os seus contatos pessoais. "
                + "Quando você escreve numa conversa, ela fica com você por algumas horas.");
        if (!Avisos.permitido(this)) entrada("Permitir o acesso às notificações", "o atendimento responde pela notificação do WhatsApp",
                () -> startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")));
        interruptor("Atendimento ligado", "responde os clientes sozinho", Atendimento.ligado(this), v -> {
            p().edit().putBoolean("ligado", v).apply();
            if (v) pedirPermissoes();
            falar(v ? "Atendimento ligado." : "Atendimento desligado.");
        });
        long pausaGeral = p().getLong("tudo_pausado", 0);
        if (pausaGeral > System.currentTimeMillis())
            linha("Tudo pausado até " + hora(pausaGeral) + ". Tocar para voltar a atender", null, () -> { p().edit().remove("tudo_pausado").apply(); desenhar(); falar("Voltei a atender."); }, null);
        else linha("Pausar tudo por umas horas", "Pausar tudo por umas horas: por exemplo, enquanto você atende ou descansa", () ->
                pedirNumero("Pausar por quantas horas?", "3", t -> {
                    try { double h = Double.parseDouble(t.replace(',', '.')); p().edit().putLong("tudo_pausado", System.currentTimeMillis() + Math.round(h * 3600000)).apply(); desenhar(); falar("Pausado por " + Atendimento.horas(h) + "."); }
                    catch (Exception e) { falar("Não entendi o número."); }
                }), null);

        cabecalho("Como responder");
        String modo = Atendimento.modo(this);
        entrada("Respostas", nomeDe(Atendimento.MODOS, Atendimento.NOMES_MODOS, modo), () -> escolher("Como responder", Atendimento.NOMES_MODOS,
                indice(Atendimento.MODOS, modo), k -> p().edit().putString("modo", Atendimento.MODOS[k]).apply()));
        if (!modo.equals("prontas") && !IA.temTexto(this))
            entrada("Falta a chave da IA", "sem ela, só as mensagens prontas respondem", () -> startActivity(new Intent(this, ConfigActivity.class).putExtra("secao", "chave")));
        entrada("Seu negócio", "nome, serviços e valores, Pix, como funciona, tom", () -> abrir("ficha"));
        entrada("Mensagens prontas", Atendimento.prontas(this).length() + " prontas, boas-vindas e quando não souber", () -> abrir("prontas"));
        entrada("Agenda e horários", horariosResumo(), () -> abrir("agenda"));
        entrada("Quem atender", nomeDe(Atendimento.QUEM, Atendimento.NOMES_QUEM, Atendimento.quem(this)), () -> abrir("pessoas"));
        interruptor("Falar quando responder", "o Lançador diz Atendimento respondeu, com o nome", p().getBoolean("contar", false),
                v -> p().edit().putBoolean("contar", v).apply());
        linha("Testar uma mensagem", "Testar uma mensagem: escreva como se fosse um cliente e ouça o que sairia, sem mandar nada", () ->
                pedirLongo("Mensagem do cliente", "", t -> {
                    falar("Pensando.");
                    rodarFora(() -> { String r = Atendimento.testar(this, t); runOnUiThread(() -> confirmar("Teste", r, "Ok", () -> {})); });
                }), null);

        JSONArray pend = Atendimento.pendentes(this);
        if (pend.length() > 0) {
            cabecalho("Pedidos de horário");
            for (int k = 0; k < pend.length(); k++) {
                JSONObject o = pend.optJSONObject(k);
                int id = o.optInt("id");
                String t = o.optString("contato") + " quer " + Atendimento.quando(o.optLong("inicio")) + (o.optString("servico").isEmpty() ? "" : ", " + o.optString("servico"));
                List<Object[]> as = new ArrayList<>();
                as.add(acao("Confirmar", () -> decidir(id, true)));
                as.add(acao("Recusar e oferecer outros", () -> decidir(id, false)));
                linha(t, t + ". Toque para confirmar ou recusar", () -> menu(t, as), as);
            }
        }
        List<Object[]> pa = Atendimento.pausados(this);
        if (!pa.isEmpty()) {
            cabecalho("Conversas com você");
            for (Object[] o : pa) {
                String ct = (String) o[0];
                String t = ct + ", pausada até " + hora((Long) o[1]);
                List<Object[]> as = new ArrayList<>();
                as.add(acao("Voltar a atender", () -> { Atendimento.retomar(this, ct); desenhar(); falar("Voltei a atender " + ct + "."); }));
                linha(t, t + ". Toque para voltar a atender", () -> { Atendimento.retomar(this, ct); desenhar(); falar("Voltei a atender " + ct + "."); }, as);
            }
        }
        cabecalho("Registro");
        entrada("Últimos atendimentos", Atendimento.registro(this).length() + " guardados", () -> abrir("registro"));
        cabecalho("Bom saber");
        texto("O atendimento só responde quando a notificação do WhatsApp tem o campo de resposta. Deixe as notificações do WhatsApp ligadas, "
                + "com o conteúdo à mostra, e o Lançador sem restrição de bateria (no Poco: Configurações, Apps, Lançador, Economia de bateria, Sem restrições). "
                + "Com a assistente nos outros apps ligada, quando você começa a escrever numa conversa, ela fica com você sozinha. "
                + "Na notificação de cada aviso tem o botão Assumir a conversa.");
    }

    private void decidir(int id, boolean sim) {
        falar(sim ? "Confirmando." : "Recusando.");
        rodarFora(() -> { String r = Atendimento.decidir(this, id, sim); runOnUiThread(() -> { desenhar(); falar(r); }); });
    }

    private void pedirPermissoes() {
        List<String> f = new ArrayList<>();
        for (String x : new String[]{Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR})
            if (checkSelfPermission(x) != PackageManager.PERMISSION_GRANTED) f.add(x);
        if (!f.isEmpty()) requestPermissions(f.toArray(new String[0]), P_PERM);
    }

    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) { desenhar(); }

    // ---------------------------------------------------------------- Seu negócio

    private void ficha() {
        fixarTitulo("Seu negócio");
        texto("A IA e as mensagens prontas usam isto. Escreva do jeito que falaria com um cliente.");
        campo("Seu nome ou o nome do atendimento", "assinatura", false, "por exemplo: Mago Elias, ou Tarot da Lua");
        campo("O que você faz", "negocio", false, "por exemplo: consultas de tarot e baralho cigano");
        campo("Serviços e valores", "servicos", true, "um por linha, com o valor e o tempo");
        campo("Chave Pix", "pix", false, "com o tipo e o nome de quem recebe, por exemplo: CPF 000.000.000-00, Ana Silva, Nubank");
        campo("Como funciona", "como", true, "online ou presencial, pagamento, o que o cliente precisa saber");
        campo("Tom das respostas", "tom", false, "por exemplo: acolhedor e místico, ou direto e simples");
    }

    private void campo(String nome, String chave, boolean longo, String dica) {
        String v = Atendimento.s(this, chave);
        String mostra = v.isEmpty() ? "vazio" : v.length() > 120 ? v.substring(0, 120) + "…" : v;
        linha(nome + "\n" + mostra, nome + ": " + (v.isEmpty() ? "vazio, " + dica : v), () -> {
            AoTexto ao = t -> { p().edit().putString(chave, t).apply(); desenhar(); falar("Salvo."); };
            if (longo) pedirLongo(nome + " (" + dica + ")", v, ao); else pedirTextoLivre(nome + " (" + dica + ")", v, ao);
        }, null);
    }

    // ---------------------------------------------------------------- Mensagens prontas

    private void prontas() {
        fixarTitulo("Mensagens prontas");
        texto("Cada pronta tem um número no menu de boas-vindas e palavras que fazem ela sair. Dá para usar no texto: {nome} (o primeiro nome do cliente), "
                + "{servicos}, {pix}, {como}, {horarios} (os próximos livres da agenda) e {menu}.");
        campoPronta("Boas-vindas", "boas_vindas", "a primeira mensagem do dia de cada cliente");
        campoPronta("Quando não souber responder", "nao_sei", "sai uma vez, e o Lançador avisa você");
        cabecalho("Prontas do menu");
        JSONArray a = Atendimento.prontas(this);
        for (int k = 0; k < a.length(); k++) {
            int j = k;
            JSONObject o = a.optJSONObject(k);
            List<Object[]> as = new ArrayList<>();
            as.add(acao("Mudar o texto", () -> pedirLongo("Texto de " + o.optString("nome"), o.optString("texto"), t -> mudarPronta(j, "texto", t))));
            as.add(acao("Mudar as palavras", () -> pedirTextoLivre("Palavras, separadas por vírgula", o.optString("palavras"), t -> mudarPronta(j, "palavras", t))));
            as.add(acao("Mudar o nome", () -> pedirTextoLivre("Nome no menu", o.optString("nome"), t -> mudarPronta(j, "nome", t))));
            as.add(acao("Ouvir como fica", () -> falar(Atendimento.preencher(this, o.optString("texto"), "Cliente"))));
            if (j > 0) as.add(acao("Subir", () -> trocarPronta(j, j - 1)));
            if (j < a.length() - 1) as.add(acao("Descer", () -> trocarPronta(j, j + 1)));
            as.add(acao("Apagar", () -> confirmar("Apagar a pronta?", o.optString("nome"), "Apagar", () -> {
                JSONArray n = Atendimento.prontas(this); n.remove(j); Atendimento.salvarProntas(this, n); desenhar(); falar("Apagada.");
            })));
            String t = (k + 1) + " - " + o.optString("nome") + "\n" + o.optString("texto");
            linha(t, (k + 1) + ", " + o.optString("nome") + ". Palavras: " + o.optString("palavras") + ". Texto: " + o.optString("texto"),
                    () -> menu(o.optString("nome"), as), as);
        }
        linha("Nova mensagem pronta", null, () -> pedirTextoLivre("Nome no menu, por exemplo: Baralho cigano", "", nome ->
                pedirTextoLivre("Palavras que fazem ela sair, separadas por vírgula", "", pal ->
                        pedirLongo("Texto da resposta", "", txt -> {
                            JSONArray n = Atendimento.prontas(this);
                            n.put(Atendimento.pronta(nome, pal, txt));
                            Atendimento.salvarProntas(this, n);
                            desenhar();
                            falar("Pronta criada, número " + n.length() + ".");
                        }))), null);
        linha("Voltar às prontas de exemplo", null, () -> confirmar("Voltar às prontas de exemplo?", "As suas prontas do menu são trocadas pelas 4 de exemplo.", "Voltar",
                () -> { p().edit().remove("prontas").apply(); desenhar(); falar("Pronto."); }), null);
    }

    private void campoPronta(String nome, String chave, String dica) {
        String v = Atendimento.s(this, chave);
        linha(nome + "\n" + v, nome + ", " + dica + ": " + v, () -> pedirLongo(nome, v, t -> { p().edit().putString(chave, t).apply(); desenhar(); falar("Salvo."); }), null);
    }

    private void mudarPronta(int j, String campo, String valor) {
        JSONArray a = Atendimento.prontas(this);
        try { a.getJSONObject(j).put(campo, valor); } catch (Exception e) { return; }
        Atendimento.salvarProntas(this, a);
        desenhar();
        falar("Salvo.");
    }

    private void trocarPronta(int de, int para) {
        JSONArray a = Atendimento.prontas(this);
        try { Object x = a.get(de); a.put(de, a.get(para)); a.put(para, x); } catch (Exception e) { return; }
        Atendimento.salvarProntas(this, a);
        desenhar();
        falar("Agora é o número " + (para + 1) + ".");
    }

    // ---------------------------------------------------------------- Agenda

    private static final String[] DIAS = {"domingo", "segunda", "terça", "quarta", "quinta", "sexta", "sábado"};

    private String horariosResumo() {
        return diasResumo() + ", das " + Atendimento.s(this, "inicio") + " às " + Atendimento.s(this, "fim") + ", " + Atendimento.s(this, "duracao") + " minutos cada";
    }

    private String diasResumo() {
        String d = Atendimento.s(this, "dias");
        StringBuilder s = new StringBuilder();
        for (int k = 1; k <= 7; k++) if (("," + d + ",").contains("," + k + ",")) s.append(s.length() > 0 ? ", " : "").append(DIAS[k - 1]);
        return s.length() == 0 ? "nenhum dia" : s.toString();
    }

    private void agenda() {
        fixarTitulo("Agenda e horários");
        texto("O atendimento oferece só os horários livres: dentro dos dias e das horas abaixo, sem nada marcado na agenda do celular.");
        if (checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED || checkSelfPermission(Manifest.permission.WRITE_CALENDAR) != PackageManager.PERMISSION_GRANTED)
            entrada("Permitir a agenda", "para ver o que está marcado e marcar as consultas", this::pedirPermissoes);
        String mc = Atendimento.marcar(this);
        entrada("Marcar consultas", nomeDe(Atendimento.MARCAR, Atendimento.NOMES_MARCAR, mc), () -> escolher("Marcar consultas", Atendimento.NOMES_MARCAR,
                indice(Atendimento.MARCAR, mc), k -> p().edit().putString("marcar", Atendimento.MARCAR[k]).apply()));
        cabecalho("Dias de atendimento");
        String dias = Atendimento.s(this, "dias");
        for (int k = 1; k <= 7; k++) {
            int dia = k;
            boolean tem = ("," + dias + ",").contains("," + k + ",");
            interruptor(DIAS[k - 1].substring(0, 1).toUpperCase(Locale.ROOT) + DIAS[k - 1].substring(1), null, tem, v -> {
                List<String> l = new ArrayList<>();
                String atual = Atendimento.s(this, "dias");
                for (int x = 1; x <= 7; x++) if (x == dia ? v : ("," + atual + ",").contains("," + x + ",")) l.add(String.valueOf(x));
                p().edit().putString("dias", android.text.TextUtils.join(",", l)).apply();
            });
        }
        cabecalho("Horas");
        numero("Começa às", "inicio", "horas e minutos, por exemplo 09:00");
        numero("Termina às", "fim", "por exemplo 18:00");
        numero("Duração de cada consulta, em minutos", "duracao", "por exemplo 60");
        numero("Antecedência mínima, em horas", "antecedencia", "não oferece horários antes disso");
        numero("Oferecer até quantos dias à frente", "dias_frente", "por exemplo 7");
        List<Object[]> cals = Atendimento.calendarios(this);
        if (cals.size() > 1) {
            long atual = Atendimento.calendario(this);
            String nome = "";
            String[] nomes = new String[cals.size()];
            int ind = 0;
            for (int k = 0; k < cals.size(); k++) { nomes[k] = (String) cals.get(k)[1]; if ((Long) cals.get(k)[0] == atual) { nome = nomes[k]; ind = k; } }
            int indf = ind;
            entrada("Agenda onde marcar", nome, () -> escolher("Agenda onde marcar", nomes, indf, k -> p().edit().putLong("calendario", (Long) cals.get(k)[0]).apply()));
        }
        linha("Ouvir os próximos horários livres", null, () -> rodarFora(() -> {
            List<Long> l = Atendimento.livres(this, 6);
            StringBuilder s = new StringBuilder();
            for (long x : l) s.append(Atendimento.quando(x)).append(". ");
            runOnUiThread(() -> falar(l.isEmpty() ? "Nenhum horário livre nos próximos dias." : s.toString()));
        }), null);
    }

    private void numero(String nome, String chave, String dica) {
        String v = Atendimento.s(this, chave);
        linha(nome + ": " + v, nome + ": " + v + ". " + dica, () -> pedirTextoLivre(nome, v, t -> { p().edit().putString(chave, t.trim()).apply(); desenhar(); falar("Salvo."); }), null);
    }

    // ---------------------------------------------------------------- Quem atender

    private void pessoas() {
        fixarTitulo("Quem atender");
        String q = Atendimento.quem(this);
        for (int k = 0; k < Atendimento.QUEM.length; k++) {
            int j = k;
            opcao(Atendimento.NOMES_QUEM[k], Atendimento.QUEM[k].equals(q), () -> { p().edit().putString("quem", Atendimento.QUEM[j]).apply(); desenhar(); falar("Escolhido."); });
        }
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED)
            entrada("Permitir os contatos", "para saber quem está salvo no celular; sem isso, só os números soltos contam como clientes", this::pedirPermissoes);
        cabecalho("Listas");
        lista("Contatos pessoais (nunca responder)", "pessoais");
        lista("Lista de clientes (sempre responder)", "clientes");
        numero("Quando você escreve numa conversa, ela fica com você por quantas horas", "pausa", "por exemplo 12");
    }

    private void lista(String nome, String chave) {
        String v = Atendimento.s(this, chave).trim();
        int n = v.isEmpty() ? 0 : v.split("\n").length;
        linha(nome + ": " + n, nome + ": " + (n == 0 ? "vazia" : v.replace("\n", ", ")) + ". Um nome ou número por linha, como aparece no WhatsApp",
                () -> pedirLongo(nome + ", um nome ou número por linha", v, t -> { p().edit().putString(chave, t).apply(); desenhar(); falar("Salvo."); }), null);
    }

    // ---------------------------------------------------------------- Registro

    private void registro() {
        fixarTitulo("Últimos atendimentos");
        JSONArray a = Atendimento.registro(this);
        if (a.length() == 0) { texto("Nenhum atendimento ainda."); return; }
        linha("Apagar o registro", null, () -> confirmar("Apagar o registro?", "As conversas continuam no WhatsApp.", "Apagar", () -> { Atendimento.limparRegistro(this); desenhar(); }), null);
        for (int k = a.length() - 1; k >= 0; k--) {
            JSONObject o = a.optJSONObject(k);
            String t = hora(o.optLong("h")) + ", " + o.optString("c") + " (" + o.optString("t") + ")"
                    + (o.optString("r").isEmpty() ? "" : "\nCliente: " + o.optString("r")) + "\n" + o.optString("e");
            linha(t, t.replace("\n", ". "), null, null);
        }
    }

    // ---------------------------------------------------------------- Ajudas

    private String hora(long t) {
        long dif = System.currentTimeMillis() - t;
        if (Math.abs(dif) < 20 * 3600000L) return new SimpleDateFormat("HH:mm", Locale.ROOT).format(new Date(t));
        return new SimpleDateFormat("dd/MM HH:mm", Locale.ROOT).format(new Date(t));
    }

    private static int indice(String[] l, String v) { for (int k = 0; k < l.length; k++) if (l[k].equals(v)) return k; return 0; }
    private static String nomeDe(String[] l, String[] nomes, String v) { return nomes[indice(l, v)]; }

    interface AoEscolher { void escolheu(int k); }

    private void escolher(String titulo, String[] nomes, int atual, AoEscolher ao) {
        new AlertDialog.Builder(this).setTitle(titulo).setSingleChoiceItems(nomes, atual, (dlg, k) -> { ao.escolheu(k); dlg.dismiss(); desenhar(); falar("Escolhido."); })
                .setNegativeButton("Cancelar", null).show();
    }

    private void pedirNumero(String rotulo, String valor, AoTexto ao) { pedirTextoLivre(rotulo, valor, ao); }

    /** Uma linha, que pode ficar vazia (para apagar o campo). */
    private void pedirTextoLivre(String rotulo, String valor, AoTexto ao) { pedir(rotulo, valor, false, ao); }
    private void pedirLongo(String rotulo, String valor, AoTexto ao) { pedir(rotulo, valor, true, ao); }

    private void pedir(String rotulo, String valor, boolean longo, AoTexto ao) {
        EditText e = new EditText(this);
        e.setText(valor == null ? "" : valor);
        e.setContentDescription(rotulo);
        if (longo) {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            e.setMinLines(3);
            e.setMaxLines(10);
        } else e.setSingleLine(true);
        FrameLayout f = new FrameLayout(this);
        f.setPadding(dp(20), dp(8), dp(20), 0);
        f.addView(e);
        AlertDialog dlg = new AlertDialog.Builder(this).setTitle(rotulo).setView(f)
                .setPositiveButton("Salvar", (x, k) -> ao.ok(e.getText().toString().trim()))
                .setNegativeButton("Cancelar", null).create();
        dlg.setOnShowListener(x -> e.requestFocus());
        if (dlg.getWindow() != null) dlg.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        dlg.show();
    }
}
