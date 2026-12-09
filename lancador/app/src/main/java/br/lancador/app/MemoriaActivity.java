package br.lancador.app;

import android.os.Bundle;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Memória (1.5): o que a pessoa guardou para o Falar com o Lançador lembrar. */
public class MemoriaActivity extends TelaBase {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        fixarTitulo("Memória");
        botaoBarra("Guardar", () -> pedirTexto("O que guardar?", "", t -> { Memoria.guardar(this, t); desenhar(); falar("Guardado."); }));
        botaoBarra("Voltar", this::finish);
    }

    @Override protected void onResume() { super.onResume(); desenhar(); }
    @Override protected boolean querGestos() { return true; }
    @Override protected boolean deslizou(int dx, int dy) { if (dx != 0) { voltarDeslizando(dx); return true; } return false; }

    private void desenhar() {
        limpar();
        texto("Peça ao Falar com o Lançador: lembra que a chave reserva está na gaveta azul. Depois: onde está a chave reserva? "
                + "Tudo fica no celular e vai junto com o pedido à IA.");
        List<JSONObject> l = Memoria.lista(this);
        if (l.isEmpty()) texto("Nada guardado ainda.");
        for (int k = 0; k < l.size(); k++) {
            int j = k;
            JSONObject o = l.get(k);
            List<Object[]> as = new ArrayList<>();
            as.add(acao("Apagar", () -> { Memoria.apagar(this, j); desenhar(); falar("Apagado."); }));
            linha(o.optString("texto"), o.optString("texto") + ", guardado em " + android.text.format.DateFormat.format("dd/MM/yyyy", o.optLong("quando")), null, as);
        }
    }
}
