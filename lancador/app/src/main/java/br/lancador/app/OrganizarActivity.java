package br.lancador.app;

import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.os.Bundle;
import android.os.Process;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * Organizar as telas em pastas (1.4): a IA propõe pastas com nome para os apps das telas; a pessoa ouve a proposta
 * e só então aplica (ou pede outra). Dá para voltar com Desfazer a última mudança, nas ações do título da tela.
 */
public class OrganizarActivity extends TelaBase {
    static final String INSTR = "Você organiza os apps da tela inicial de uma pessoa cega em pastas, em português do Brasil. "
            + "Recebe a lista numerada dos apps. Agrupe por uso (por exemplo: Mensagens, Redes sociais, Bancos, Compras, Música e vídeo, Fotos, Ferramentas, Google, Jogos, Ajustes), "
            + "com nomes curtos de pasta. Apps muito usados no dia a dia (telefone, mensagens principais) podem ficar fora de pastas. "
            + "Responda SÓ com um JSON: {\"pastas\":[{\"nome\":\"...\",\"apps\":[1,2]}],\"soltos\":[3]}, usando os números da lista. Cada app em um lugar só.";

    private Dados d;
    private int escopo = -1; // -1 todas as telas; senão, só essa tela
    private final List<String> comps = new ArrayList<>();
    private final Map<String, String> nomes = new HashMap<>();
    private JSONObject proposta;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        fixarTitulo("Organizar as telas");
        botaoBarra("Cancelar", this::finish);
        d = Dados.ler(this);
        LauncherApps la = (LauncherApps) getSystemService(LAUNCHER_APPS_SERVICE);
        try { for (LauncherActivityInfo i : la.getActivityList(null, Process.myUserHandle())) nomes.put(i.getComponentName().flattenToString(), String.valueOf(i.getLabel())); }
        catch (Exception e) { /* nada */ }
        escolherEscopo();
    }

    @Override protected boolean querGestos() { return true; }
    @Override protected boolean deslizou(int dx, int dy) { if (dx != 0) { voltarDeslizando(dx); return true; } return false; }

    private void escolherEscopo() {
        limpar();
        if (IA.chave(this).isEmpty()) { texto("Falta a chave da IA: Configurações, IA e assistente, Serviços e chaves."); return; }
        texto("A IA olha os apps e propõe pastas. Você ouve a proposta antes; nada muda até tocar em Aplicar. A doca fica como está.");
        linha("Organizar todas as telas", "Organizar todas as telas: juntas viram uma tela só, com as pastas", () -> pedir(-1), null);
        for (int k = 0; k < d.telas.size(); k++) {
            int t = k;
            linha("Organizar só a " + d.nomeDaTela(k).toLowerCase(java.util.Locale.ROOT), null, () -> pedir(t), null);
        }
        focarTitulo();
    }

    private List<Dados.Tela> telasDoEscopo() {
        List<Dados.Tela> l = new ArrayList<>();
        if (escopo < 0) l.addAll(d.telas); else l.add(d.telas.get(escopo));
        return l;
    }

    private void pedir(int qual) {
        escopo = qual;
        comps.clear();
        LinkedHashSet<String> todos = new LinkedHashSet<>();
        for (Dados.Tela t : telasDoEscopo()) for (Dados.Item it : t.itens) {
            if (it.ePasta()) for (Dados.Item a : it.apps) todos.add(a.comp); else todos.add(it.comp);
        }
        comps.addAll(todos);
        if (comps.size() < 3) { falar("Poucos apps para organizar."); return; }
        StringBuilder s = new StringBuilder();
        for (int k = 0; k < comps.size(); k++) s.append(k + 1).append(". ").append(nome(comps.get(k))).append('\n');
        limpar();
        texto("A IA está pensando nas pastas para " + comps.size() + " apps…");
        falar("Pensando.");
        rodarFora(() -> {
            try {
                List<Object> partes = new ArrayList<>();
                partes.add(s.toString());
                JSONObject o = ModoIA.json(IA.perguntar(this, partes, INSTR));
                h.post(() -> mostrar(o));
            } catch (Exception e) { h.post(() -> { limpar(); texto("Não deu: " + e.getMessage()); linha("Tentar de novo", null, () -> pedir(escopo), null); }); }
        });
    }

    private String nome(String comp) { String n = nomes.get(comp); return n == null ? comp.split("/")[0] : n; }

    private String comp(int n) { return n >= 1 && n <= comps.size() ? comps.get(n - 1) : null; }

    private void mostrar(JSONObject o) {
        proposta = o;
        limpar();
        barra.removeAllViews();
        botaoBarra("Aplicar", this::aplicar);
        botaoBarra("Outra proposta", () -> { barra.removeAllViews(); botaoBarra("Cancelar", this::finish); pedir(escopo); });
        botaoBarra("Cancelar", this::finish);
        JSONArray ps = o.optJSONArray("pastas");
        int np = ps == null ? 0 : ps.length();
        android.widget.TextView t = texto("Proposta: " + np + (np == 1 ? " pasta" : " pastas") + ". Toque em Aplicar, embaixo, para usar.");
        if (ps != null) for (int k = 0; k < ps.length(); k++) {
            JSONObject p = ps.optJSONObject(k);
            if (p == null) continue;
            JSONArray as = p.optJSONArray("apps");
            StringBuilder s = new StringBuilder();
            int n = 0;
            if (as != null) for (int j = 0; j < as.length(); j++) { String c = comp(as.optInt(j)); if (c != null) { s.append(n++ > 0 ? ", " : "").append(nome(c)); } }
            if (n == 0) continue;
            texto("Pasta " + p.optString("nome") + ", " + n + (n == 1 ? " app: " : " apps: ") + s + ".");
        }
        JSONArray so = o.optJSONArray("soltos");
        if (so != null && so.length() > 0) {
            StringBuilder s = new StringBuilder();
            for (int j = 0; j < so.length(); j++) { String c = comp(so.optInt(j)); if (c != null) s.append(s.length() > 0 ? ", " : "").append(nome(c)); }
            texto("Fora de pastas: " + s + ".");
        }
        focar(t);
    }

    private void aplicar() {
        if (proposta == null) return;
        d.lembrar();
        List<Dados.Item> novos = new ArrayList<>();
        LinkedHashSet<String> usados = new LinkedHashSet<>();
        JSONArray ps = proposta.optJSONArray("pastas");
        if (ps != null) for (int k = 0; k < ps.length(); k++) {
            JSONObject p = ps.optJSONObject(k);
            if (p == null) continue;
            Dados.Item pasta = Dados.Item.pasta(p.optString("nome", "Pasta"));
            JSONArray as = p.optJSONArray("apps");
            if (as != null) for (int j = 0; j < as.length(); j++) { String c = comp(as.optInt(j)); if (c != null && usados.add(c)) pasta.apps.add(Dados.Item.app(c)); }
            if (pasta.apps.size() == 1) novos.add(pasta.apps.get(0));
            else if (pasta.apps.size() > 1) novos.add(pasta);
        }
        List<Dados.Item> soltos = new ArrayList<>();
        JSONArray so = proposta.optJSONArray("soltos");
        if (so != null) for (int j = 0; j < so.length(); j++) { String c = comp(so.optInt(j)); if (c != null && usados.add(c)) soltos.add(Dados.Item.app(c)); }
        for (String c : comps) if (usados.add(c)) soltos.add(Dados.Item.app(c)); // o que a IA esqueceu não some
        // soltos primeiro (os do dia a dia), depois as pastas
        List<Dados.Item> fim = new ArrayList<>(soltos);
        fim.addAll(novos);
        if (escopo < 0) {
            Dados.Tela t = d.telas.get(0);
            t.itens.clear();
            t.itens.addAll(fim);
            while (d.telas.size() > 1) d.telas.remove(1);
        } else {
            Dados.Tela t = d.telas.get(escopo);
            t.itens.clear();
            t.itens.addAll(fim);
        }
        d.salvar();
        MainActivity.recarregar = true;
        falar("Telas organizadas. Para voltar como era: nas ações do título da tela, Desfazer a última mudança.");
        h.postDelayed(this::finish, 1800);
    }
}
