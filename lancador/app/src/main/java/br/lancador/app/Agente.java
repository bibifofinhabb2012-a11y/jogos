package br.lancador.app;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.accessibility.AccessibilityNodeInfo;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * O agente que usa os apps (1.5): a pessoa pede ("manda no WhatsApp para a Ana que vou atrasar", "vê meu saldo no
 * app do banco") e o Lançador faz os toques no lugar dela, pelo Ajudante: lê a tela (árvore de acessibilidade e foto),
 * pergunta à IA o próximo passo, toca, escreve, rola, volta. Fala o que está fazendo. Antes de qualquer coisa que
 * envia, paga, compra, apaga ou confirma, PARA e pergunta (ConfirmarActivity). O gesto de acessibilidade para o agente.
 */
final class Agente {
    private Agente() {}

    static volatile boolean rodando = false;
    private static volatile long ultimaMudanca = 0;
    private static Thread fio;
    private static final int MAX_PASSOS = 30;

    /** Palavras que exigem a confirmação da pessoa, mesmo que a IA não marque. */
    private static final Pattern SENSIVEL = Pattern.compile(
            "(enviar|envie|mandar|send|pagar|pagamento|pague|comprar|compra|finalizar|concluir pedido|fazer pedido|confirmar|transferir|transfer[eê]ncia|pix|"
                    + "apagar|excluir|deletar|delete|remover|desinstalar|assinar|publicar|postar|ligar para|chamar|solicitar|aceitar|bloquear|sair da conta|"
                    + "denunciar|doar|resgatar|sacar|investir)", Pattern.CASE_INSENSITIVE);

    static void telaMudou() { ultimaMudanca = System.currentTimeMillis(); }

    static void parar(Context c) {
        if (!rodando) return;
        rodando = false;
        Ajudante.reconfigurar();
        if (fio != null) fio.interrupt();
        Fala.falar(c, "Parei.", true);
    }

    static final String INSTR = "Você é um agente que usa um celular Android pela pessoa, que é cega, em português do Brasil. "
            + "A cada passo você recebe o pedido, os passos já feitos e a tela atual (lista numerada de itens; às vezes também a imagem da tela). "
            + "Escolha UM próximo passo e responda SÓ com JSON: {\"acao\":\"...\",\"numero\":0,\"texto\":\"\",\"direcao\":\"\",\"app\":\"\",\"segundos\":0,"
            + "\"sensivel\":false,\"fala\":\"frase bem curta do que está fazendo\"}.\n"
            + "Ações: tocar (numero), segurar (numero, toque longo), escrever (numero do campo e texto), rolar (numero de algo rolável ou 0, direcao frente ou tras), "
            + "voltar, inicio, abrir_app (app), esperar (segundos, até 5), concluir (fala: o resultado para a pessoa, por exemplo o saldo lido ou 'mensagem enviada'), "
            + "desistir (fala: por que não deu).\n"
            + "Regras: marque sensivel true em QUALQUER passo que envia mensagem, paga, compra, transfere, apaga, publica, liga, aceita ou confirma algo "
            + "que não dá para desfazer; a pessoa vai confirmar antes. Nunca digite senhas, códigos de verificação ou dados de cartão: desista e diga para a pessoa fazer essa parte. "
            + "Se pedirem uma informação (saldo, horário, o que diz a mensagem), leia na tela e responda com concluir. "
            + "Se ficar preso repetindo os mesmos passos, tente outro caminho ou desista. Não suponha o gênero de quem usa.";

    /** Começa uma tarefa (fora da linha principal). */
    static void comecar(Context c, String pedido) throws Exception {
        if (Ajudante.ativo == null) throw new Exception("Para usar outros apps por você, ligue a assistente nos outros apps, em Configurações, IA e assistente.");
        if (!Ajudante.faz(c, "agente")) throw new Exception("Tarefas nos apps está desligado. Configurações, IA e assistente, Assistente nos outros apps, O que faz nos outros apps.");
        if (IA.chave(c).isEmpty()) throw new Exception("Falta a chave da IA. Configurações, IA e assistente, Serviços e chaves.");
        if (pedido == null || pedido.trim().isEmpty()) throw new Exception("Não entendi a tarefa.");
        if (rodando) parar(c);
        rodando = true;
        Ajudante.reconfigurar(); // o Ajudante passa a acompanhar cada mudança de tela enquanto o agente trabalha
        Context app = c.getApplicationContext();
        Thread t = new Thread(() -> {
            try { trabalhar(app, pedido.trim()); }
            catch (InterruptedException e) { /* parou */ }
            catch (Exception e) { Fala.falar(app, "O agente parou: " + e.getMessage(), true); }
            finally { rodando = false; Ajudante.reconfigurar(); }
        });
        fio = t;
        t.start();
    }

    private static void trabalhar(Context c, String pedido) throws Exception {
        Fala.falar(c, "Certo, vou fazer. Para parar, use o gesto de acessibilidade.", true);
        Thread.sleep(1800); // deixa a janela do Falar com a assistente fechar
        List<String> feitos = new ArrayList<>();
        String ultimo = "";
        int repetidos = 0;
        for (int passo = 0; passo < MAX_PASSOS && rodando; passo++) {
            esperarCalmo();
            Ajudante a = Ajudante.ativo;
            if (a == null) throw new Exception("a assistente nos outros apps foi desligada.");
            List<AccessibilityNodeInfo> nos = new ArrayList<>();
            String tela = a.telaEmTexto(nos);
            List<Object> partes = new ArrayList<>();
            if (ModoIA.prefs(c).getBoolean("agente_foto", true)) {
                Bitmap b = foto(a);
                if (b != null) partes.add(IA.reduzir(b, 900));
            }
            StringBuilder hist = new StringBuilder();
            for (int k = Math.max(0, feitos.size() - 12); k < feitos.size(); k++) hist.append(k + 1).append(". ").append(feitos.get(k)).append('\n');
            partes.add("Pedido: " + pedido + "\nPassos feitos:\n" + (hist.length() == 0 ? "(nenhum)\n" : hist) + "\nTela atual:\n" + tela);
            JSONObject o = ModoIA.json(IA.perguntar(c, partes, INSTR));
            if (!rodando) return;
            String acao = o.optString("acao");
            String fala = o.optString("fala").trim();
            if (acao.equals("concluir")) { Voz.dizer(c, fala.isEmpty() ? "Pronto." : fala, true); return; }
            if (acao.equals("desistir")) { Fala.falar(c, "Não consegui. " + fala, true); return; }
            String assinatura = acao + o.optInt("numero") + o.optString("texto") + o.optString("direcao");
            repetidos = assinatura.equals(ultimo) ? repetidos + 1 : 0;
            ultimo = assinatura;
            if (repetidos >= 3) { Fala.falar(c, "Fiquei preso nesta tela. Parei.", true); return; }

            AccessibilityNodeInfo alvo = null;
            int n = o.optInt("numero");
            if (n >= 1 && n <= nos.size()) alvo = nos.get(n - 1);
            boolean sensivel = o.optBoolean("sensivel") || (alvo != null && SENSIVEL.matcher(rotulo(alvo)).find() && (acao.equals("tocar") || acao.equals("segurar")));
            if (sensivel) {
                String pergunta = (fala.isEmpty() ? "Próximo passo: " + acao + (alvo == null ? "" : " em " + rotulo(alvo)) : fala) + ". Posso fazer?";
                if (!ConfirmarActivity.perguntar(c, "Tarefa: " + pedido, pergunta)) { Fala.falar(c, "Certo, não fiz. Parei a tarefa.", true); return; }
                if (!rodando) return;
            } else if (!fala.isEmpty()) Fala.falar(c, fala, true);

            String resultado = fazer(a, c, acao, alvo, o);
            feitos.add(acao + (alvo == null ? "" : " [" + n + "] " + rotulo(alvo)) + (o.optString("texto").isEmpty() ? "" : " texto=\"" + o.optString("texto") + "\"")
                    + (o.optString("direcao").isEmpty() ? "" : " " + o.optString("direcao")) + (o.optString("app").isEmpty() ? "" : " " + o.optString("app")) + " → " + resultado);
        }
        if (rodando) Fala.falar(c, "Foram muitos passos e não terminei. Parei para não ficar mexendo à toa.", true);
    }

    /** Espera a tela parar de mudar (até 4 segundos). */
    private static void esperarCalmo() throws InterruptedException {
        long ini = System.currentTimeMillis();
        Thread.sleep(500);
        while (System.currentTimeMillis() - ultimaMudanca < 700 && System.currentTimeMillis() - ini < 4000) Thread.sleep(150);
    }

    private static Bitmap foto(Ajudante a) throws InterruptedException {
        final Bitmap[] r = {null};
        final Object trava = new Object();
        final boolean[] veio = {false};
        a.capturar((b, erro) -> { synchronized (trava) { r[0] = b; veio[0] = true; trava.notifyAll(); } });
        synchronized (trava) { long fim = System.currentTimeMillis() + 3000; while (!veio[0] && System.currentTimeMillis() < fim) trava.wait(300); }
        return r[0];
    }

    static String rotulo(AccessibilityNodeInfo n) {
        StringBuilder s = new StringBuilder();
        if (n.getText() != null) s.append(n.getText());
        if (n.getContentDescription() != null) s.append(s.length() > 0 ? " " : "").append(n.getContentDescription());
        if (s.length() == 0 && n.getViewIdResourceName() != null) s.append(n.getViewIdResourceName().replaceAll(".*:id/", ""));
        if (s.length() == 0) for (int k = 0; k < n.getChildCount() && s.length() == 0; k++) { AccessibilityNodeInfo f = n.getChild(k); if (f != null) s.append(rotulo(f)); }
        return s.length() > 80 ? s.substring(0, 80) : s.toString();
    }

    private static String fazer(Ajudante a, Context c, String acao, AccessibilityNodeInfo alvo, JSONObject o) throws Exception {
        switch (acao) {
            case "tocar": return alvo == null ? "sem item" : clicar(a, alvo, false) ? "ok" : "não respondeu";
            case "segurar": return alvo == null ? "sem item" : clicar(a, alvo, true) ? "ok" : "não respondeu";
            case "escrever": {
                if (alvo == null) return "sem campo";
                AccessibilityNodeInfo campo = alvo.isEditable() ? alvo : achar(alvo, true);
                if (campo == null) campo = alvo;
                campo.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
                Bundle b = new Bundle();
                b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, o.optString("texto"));
                return campo.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b) ? "ok" : "não deu para escrever";
            }
            case "rolar": {
                boolean frente = !"tras".equals(o.optString("direcao"));
                AccessibilityNodeInfo r = alvo != null && alvo.isScrollable() ? alvo : rolavel(a.raizDoApp());
                if (r == null) return "nada rola";
                return r.performAction(frente ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) ? "ok" : "fim da lista";
            }
            case "voltar": return a.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK) ? "ok" : "não deu";
            case "inicio": return a.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME) ? "ok" : "não deu";
            case "abrir_app": {
                ComponentName cn = Acoes.acharApp(c, o.optString("app"));
                if (cn == null) return "app não encontrado";
                a.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(cn)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
                Thread.sleep(1500);
                return "aberto";
            }
            case "esperar": Thread.sleep(Math.min(5, Math.max(1, o.optInt("segundos", 2))) * 1000L); return "esperei";
            default: return "ação desconhecida";
        }
    }

    /** Toca no item; se ele não for tocável, no pai que for; se nada responder, toca com o dedo virtual no meio dele. */
    private static boolean clicar(Ajudante a, AccessibilityNodeInfo n, boolean longo) throws InterruptedException {
        int acao = longo ? AccessibilityNodeInfo.ACTION_LONG_CLICK : AccessibilityNodeInfo.ACTION_CLICK;
        AccessibilityNodeInfo x = n;
        for (int k = 0; x != null && k < 5; k++, x = x.getParent()) {
            if ((longo ? x.isLongClickable() : x.isClickable()) && x.performAction(acao)) return true;
        }
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        if (r.isEmpty()) return false;
        Path p = new Path();
        p.moveTo(r.exactCenterX(), r.exactCenterY());
        GestureDescription g = new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p, 0, longo ? 900 : 60)).build();
        final boolean[] ok = {false};
        final Object trava = new Object();
        a.dispatchGesture(g, new AccessibilityService.GestureResultCallback() {
            @Override public void onCompleted(GestureDescription d) { synchronized (trava) { ok[0] = true; trava.notifyAll(); } }
            @Override public void onCancelled(GestureDescription d) { synchronized (trava) { trava.notifyAll(); } }
        }, null);
        synchronized (trava) { trava.wait(2500); }
        return ok[0];
    }

    private static AccessibilityNodeInfo achar(AccessibilityNodeInfo n, boolean editavel) {
        if (n == null) return null;
        for (int k = 0; k < n.getChildCount(); k++) {
            AccessibilityNodeInfo f = n.getChild(k);
            if (f == null) continue;
            if (editavel && f.isEditable()) return f;
            AccessibilityNodeInfo r = achar(f, editavel);
            if (r != null) return r;
        }
        return null;
    }

    private static AccessibilityNodeInfo rolavel(AccessibilityNodeInfo n) {
        if (n == null) return null;
        if (n.isScrollable() && n.isVisibleToUser()) return n;
        for (int k = 0; k < n.getChildCount(); k++) { AccessibilityNodeInfo r = rolavel(n.getChild(k)); if (r != null) return r; }
        return null;
    }
}
