package br.lancador.app;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

/**
 * Pergunta à pessoa antes de um passo do agente que não dá para desfazer (enviar, pagar, apagar...). Quem chama
 * espera a resposta (fora da linha principal). Fechar a janela, voltar ou não responder em 2 minutos vale como não.
 */
public class ConfirmarActivity extends TelaBase {
    private static final Object TRAVA = new Object();
    private static Boolean resposta;
    private static long pedidoAtual = 0;
    private long meuPedido;

    /** Mostra a pergunta e espera a resposta. Chamar fora da linha principal. */
    static boolean perguntar(Context c, String titulo, String pergunta) throws InterruptedException {
        long id;
        synchronized (TRAVA) { resposta = null; id = ++pedidoAtual; }
        Context ctx = Ajudante.ativo != null ? Ajudante.ativo : c;
        ctx.startActivity(new Intent(ctx, ConfirmarActivity.class).putExtra("titulo", titulo).putExtra("pergunta", pergunta).putExtra("id", id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
        Fala.falar(c, pergunta, true);
        long fim = System.currentTimeMillis() + 120000;
        synchronized (TRAVA) {
            while (resposta == null && pedidoAtual == id && System.currentTimeMillis() < fim) TRAVA.wait(500);
            return resposta != null && resposta;
        }
    }

    private static void responder(long id, boolean sim) {
        synchronized (TRAVA) { if (id == pedidoAtual && resposta == null) { resposta = sim; TRAVA.notifyAll(); } }
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        meuPedido = getIntent().getLongExtra("id", 0);
        fixarTitulo("Confirmar");
        cabecalho(getIntent().getStringExtra("titulo"));
        android.widget.TextView t = texto(getIntent().getStringExtra("pergunta"));
        linha("Sim, pode fazer", null, () -> { responder(meuPedido, true); finish(); }, null);
        linha("Não", null, () -> { responder(meuPedido, false); finish(); }, null);
        linha("Parar a tarefa", null, () -> { responder(meuPedido, false); Agente.parar(this); finish(); }, null);
        focar(t);
    }

    @Override
    protected void onDestroy() {
        responder(meuPedido, false);
        super.onDestroy();
    }
}
