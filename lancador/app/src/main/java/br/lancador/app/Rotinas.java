package br.lancador.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Rotinas (1.5): "quando X, faça Y", criadas falando. A IA transforma o pedido numa regra (gatilho + ações do
 * Lançador); a pessoa ouve o resumo e salva. Os gatilhos ficam vivos no Ajudante e no Avisos ({@link Gatilhos}).
 */
final class Rotinas {
    private Rotinas() {}

    static final String GATILHOS = "Gatilhos possíveis (um por rotina):\n"
            + "{\"tipo\":\"hora\",\"hora\":7,\"minuto\":30,\"dias\":[1,2,3,4,5,6,7]} (1 é domingo, 7 é sábado)\n"
            + "{\"tipo\":\"wifi_conectar\",\"rede\":\"nome da rede\"} ou {\"tipo\":\"wifi_sair\",\"rede\":\"...\"} (rede vazia: qualquer uma)\n"
            + "{\"tipo\":\"bluetooth_conectar\",\"aparelho\":\"nome\"} ou {\"tipo\":\"bluetooth_sair\",\"aparelho\":\"...\"}\n"
            + "{\"tipo\":\"fone_conectar\"} ou {\"tipo\":\"fone_sair\"} (fone com fio ou Bluetooth)\n"
            + "{\"tipo\":\"carregador_conectar\"} ou {\"tipo\":\"carregador_sair\"}\n"
            + "{\"tipo\":\"bateria_baixa\",\"porcento\":20}\n"
            + "{\"tipo\":\"notificacao\",\"app\":\"nome do app ou vazio\",\"de\":\"pessoa ou vazio\",\"contem\":\"palavra ou vazio\"}\n"
            + "{\"tipo\":\"desbloquear\"}\n"
            + "{\"tipo\":\"chegar_lugar\",\"lugar\":\"nome de um lugar salvo\"} ou {\"tipo\":\"sair_lugar\",\"lugar\":\"...\"}\n"
            + "{\"tipo\":\"chamada\",\"de\":\"pessoa ou vazio\"} (quando o telefone tocar)\n";

    static final String INSTR = "Você cria rotinas automáticas num lançador de Android para uma pessoa cega, em português do Brasil. "
            + "Transforme o pedido numa rotina. Responda SÓ com um JSON: {\"nome\":\"nome curto\",\"resumo\":\"Quando ..., o Lançador ...\",\"gatilho\":{...},\"acoes\":[...]}.\n"
            + GATILHOS + Acoes.LISTA
            + "Para falar algo em voz alta, use a ação falar. Para ler mensagens, use ler_notificacoes. "
            + "Se o pedido não der para virar rotina, responda {\"erro\":\"explicação curta\"}. Não suponha o gênero de quem fala.";

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("rotinas", Context.MODE_PRIVATE); }

    static synchronized List<JSONObject> lista(Context c) {
        List<JSONObject> l = new ArrayList<>();
        try { JSONArray a = new JSONArray(prefs(c).getString("lista", "[]")); for (int k = 0; k < a.length(); k++) l.add(a.getJSONObject(k)); } catch (Exception e) { /* nada */ }
        return l;
    }

    static synchronized void salvar(Context c, List<JSONObject> l) {
        JSONArray a = new JSONArray();
        for (JSONObject o : l) a.put(o);
        prefs(c).edit().putString("lista", a.toString()).apply();
        Gatilhos.reprogramar(c);
    }

    static void inserir(Context c, JSONObject r) {
        List<JSONObject> l = lista(c);
        try { r.put("id", System.currentTimeMillis()).put("ligada", true); } catch (Exception e) { /* nada */ }
        l.add(r);
        salvar(c, l);
    }

    static JSONObject criar(Context c, String pedido) throws Exception {
        List<Object> partes = new ArrayList<>();
        partes.add("Agora: " + android.text.format.DateFormat.format("EEEE, yyyy-MM-dd HH:mm", System.currentTimeMillis())
                + "\nLugares salvos: " + Lugares.nomes(c) + "\nApps: " + Acoes.listaDeApps(c) + "\n\nPedido: " + pedido);
        JSONObject o = ModoIA.json(IA.perguntar(c, partes, INSTR));
        if (o.has("erro")) throw new Exception(o.optString("erro"));
        if (o.optJSONObject("gatilho") == null || o.optJSONArray("acoes") == null) throw new Exception("A IA não montou a rotina. Tente dizer de outro jeito.");
        o.put("pedido", pedido);
        return o;
    }

    /** O que a rotina precisa de permissão, para pedir ao salvar. */
    static List<String> permissoes(JSONObject r) {
        List<String> p = new ArrayList<>();
        String t = r.optJSONObject("gatilho") == null ? "" : r.optJSONObject("gatilho").optString("tipo");
        if (t.startsWith("wifi") || t.endsWith("_lugar")) p.add(android.Manifest.permission.ACCESS_FINE_LOCATION);
        if (t.startsWith("bluetooth") && android.os.Build.VERSION.SDK_INT >= 31) p.add(android.Manifest.permission.BLUETOOTH_CONNECT);
        if (t.equals("chamada")) { p.add(android.Manifest.permission.READ_PHONE_STATE); p.add(android.Manifest.permission.READ_CALL_LOG); p.add(android.Manifest.permission.READ_CONTACTS); }
        return p;
    }
}
