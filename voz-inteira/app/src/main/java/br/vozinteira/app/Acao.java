package br.vozinteira.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import org.json.JSONObject;

/** Botão Recusar da notificação de chamada: para o toque e avisa quem ligou, sem abrir o app. */
public class Acao extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        if (!"recusar".equals(i.getStringExtra("acao"))) return;
        String cid = i.getStringExtra("cid");
        Escuta.pararToque();
        Escuta.cancelarNotificacao(c, Escuta.NOTIF_CHAMADA);
        Escuta.cidTocando = null;
        String de = null;
        synchronized (Escuta.filaParaPagina) {
            for (String s : Escuta.filaParaPagina) {
                try {
                    JSONObject e = new JSONObject(s);
                    if (cid != null && cid.equals(e.optString("cid")) && "chamada".equals(e.optString("tipo"))) de = e.optString("de");
                } catch (Exception ignorado) { /* recado estranho */ }
            }
            Escuta.filaParaPagina.removeIf(s -> cid != null && s.contains(cid));
        }
        if (de != null) Escuta.enviarSimples(c, de, "recusou", cid);
        // o mesmo código pode estar tocando no computador: avisa para parar lá também
        String meu = Escuta.prefs(c).getString("meuId", "");
        if (!meu.isEmpty() && cid != null) Escuta.enviarSimples(c, meu, "recusadaAqui", cid);
    }
}
