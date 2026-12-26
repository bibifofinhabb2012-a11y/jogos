package br.pocodebolso.app;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.drawable.Icon;
import android.widget.EditText;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Comando livre, favoritos, histórico e rotinas de vários passos. */
final class Rotinas {
    final MainActivity t;
    Rotinas(MainActivity t) { this.t = t; }

    // ---------------------------------------------------------------- comandos

    private String escrito = "";
    void pagina() {
        t.abrir("Comandos e rotinas", () -> {
            t.secao("Rotinas");
            List<JSONObject> r = Dados.objetos(t, "rotinas");
            for (int i = 0; i < r.size(); i++) { final int k = i; t.entrada(r.get(i).optString("nome"), passos(r.get(i)).length() + " passos", () -> rotina(k)); }
            t.botao("Criar rotina", () -> t.perguntar("Nome da rotina", "", false, n -> { JSONArray l = Dados.lista(t, "rotinas"); l.put(Dados.obj("id", "r" + Long.toString(System.currentTimeMillis(), 36), "nome", n, "passos", new JSONArray())); Dados.guardar(t, "rotinas", l); t.redesenhar(); rotina(l.length() - 1); }));
            t.secao("Comando livre");
            if (t.precisaShizuku()) return;
            EditText e = t.campo("Comando", escrito, true);
            t.botao("Executar", true, () -> { escrito = e.getText().toString().trim(); if (escrito.isEmpty()) t.falar("Escreva o comando."); else executar(null, escrito); });
            t.botao("Guardar nos favoritos", () -> { escrito = e.getText().toString().trim(); if (escrito.isEmpty()) { t.falar("Escreva o comando."); return; } t.perguntar("Nome do favorito", "", false, n -> { Dados.juntar(t, "favoritos", Dados.obj("nome", n, "cmd", escrito), 200); t.redesenhar(); t.falar("Guardado."); }); });
            t.botao("Últimos comandos", () -> t.abrir("Últimos comandos", () -> { List<JSONObject> l = Dados.objetos(t, "comandos"); if (l.isEmpty()) t.texto("Nenhum."); for (JSONObject o : l) t.entrada(o.optString("cmd"), o.optString("quando"), () -> executar(null, o.optString("cmd"))); }));
            t.secao("Favoritos");
            JSONArray f = Dados.lista(t, "favoritos");
            if (f.length() == 0) t.texto("Nenhum ainda.");
            for (int i = 0; i < f.length(); i++) { final int k = i; JSONObject o = f.optJSONObject(i); t.botao(o.optString("nome"), () -> t.escolher(o.optString("nome"), new String[]{"Executar", "Pôr no campo para mudar", "Falar o comando", "Apagar o favorito"}, a -> {
                if (a == 0) executar(o.optString("nome"), o.optString("cmd")); if (a == 1) { escrito = o.optString("cmd"); t.redesenhar(); t.falar("Está no campo Comando."); } if (a == 2) t.falar(o.optString("cmd")); if (a == 3) { Dados.tirar(t, "favoritos", k); t.redesenhar(); t.falar("Apagado."); }
            })); }
        });
    }
    void executar(String nome, String cmd) {
        String p = Leitores.perigo(cmd);
        Runnable r = () -> t.fazer("Executando.", () -> Shell.rodar(cmd, 120, 1_500_000), s -> { Dados.juntar(t, "comandos", Dados.obj("quando", Dados.agora(), "cmd", cmd), 50); t.resultado(nome == null ? "Resposta do comando" : nome, "Comando: " + cmd + "\nCódigo de saída: " + s.cod + (s.cod == 0 ? ", deu certo" : ", falhou") + "\n\n" + s.texto); });
        if (p.isEmpty()) r.run(); else t.confirmar("Atenção, este comando " + p + ".\n\n" + cmd + "\n\nExecutar?", "Executar", r);
    }

    // ---------------------------------------------------------------- rotinas

    static final String[] TIPOS = {"Comando", "Falar um texto", "Esperar segundos", "Abrir um app", "Ligar um perfil", "Voltar do perfil", "Modo banco", "Religar o TalkBack", "Forçar parada de um app"};
    static JSONArray passos(JSONObject r) { JSONArray p = r.optJSONArray("passos"); return p == null ? new JSONArray() : p; }
    private void salvar(int k, JSONObject r) { JSONArray l = Dados.lista(t, "rotinas"); try { l.put(k, r); } catch (Exception e) { /* índice da lista */ } Dados.guardar(t, "rotinas", l); }
    static String descrever(Context c, JSONObject p) {
        String v = p.optString("v"); int k = p.optInt("t");
        return TIPOS[Math.max(0, Math.min(TIPOS.length - 1, k))] + (v.isEmpty() ? "" : ": " + (k == 3 || k == 8 ? Apps.nome(c, v) : v));
    }

    private void rotina(int k) {
        List<JSONObject> todas = Dados.objetos(t, "rotinas");
        if (k >= todas.size()) return;
        JSONObject r = todas.get(k);
        t.abrir(r.optString("nome"), () -> {
            JSONArray p = passos(r);
            if (p.length() > 0) t.botao("Rodar agora", true, () -> t.fazer("Rodando.", () -> rodar(t, r, t::andamento), s -> t.falar(s)));
            t.botao("Acrescentar um passo", () -> t.escolher("Tipo do passo", TIPOS, a -> novo(k, r, a)));
            t.secao("Passos");
            if (p.length() == 0) t.texto("Nenhum ainda.");
            for (int i = 0; i < p.length(); i++) { final int q = i; t.botao((i + 1) + ". " + descrever(t, p.optJSONObject(i)), () -> t.escolher("Passo " + (q + 1), new String[]{"Subir", "Descer", "Apagar"}, a -> {
                List<Object> l = new ArrayList<>(); for (int x = 0; x < p.length(); x++) l.add(p.opt(x));
                Object o = l.remove(q);
                if (a == 0) l.add(Math.max(0, q - 1), o); if (a == 1) l.add(Math.min(l.size(), q + 1), o);
                try { r.put("passos", new JSONArray(l)); } catch (Exception e) { /* chave fixa */ }
                salvar(k, r); t.voltarPagina(); rotina(k); t.falar(a == 2 ? "Passo apagado." : "Passo movido.");
            })); }
            if (p.length() > 0) {
                t.secao("Usar rápido");
                t.botao("Pôr um atalho na tela inicial", () -> atalho(r));
                boolean fav = r.optString("id").equals(Dados.prefs(t).getString("rotina_favorita", ""));
                t.entrada("Bloco dos ajustes rápidos", fav ? "é esta rotina" : "outra", () -> { Dados.prefs(t).edit().putString("rotina_favorita", r.optString("id")).apply(); t.redesenhar(); t.falar("O bloco Rotina favorita agora roda esta."); });
            }
            t.botao("Apagar a rotina", () -> t.confirmar("Apagar a rotina?", "Apagar", () -> { Dados.tirar(t, "rotinas", k); t.voltarPagina(); t.falar("Apagada."); }));
        });
    }
    private void novo(int k, JSONObject r, int tipo) {
        Tela.Aceita<String> por = v -> {
            JSONArray p = passos(r); p.put(Dados.obj("t", tipo, "v", v));
            try { r.put("passos", p); } catch (Exception e) { /* chave fixa */ }
            salvar(k, r); t.redesenhar(); t.falar("Passo posto.");
        };
        if (tipo == 0) t.perguntar("Comando", escrito, false, s -> { String d = Leitores.perigo(s); if (d.isEmpty()) por.aceitar(s); else t.confirmar("Este comando " + d + ". Na rotina ele roda sem perguntar. Pôr assim mesmo?", "Pôr", () -> por.aceitar(s)); });
        else if (tipo == 1) t.perguntar("Texto para falar", "", false, por);
        else if (tipo == 2) t.perguntar("Segundos", "3", true, s -> por.aceitar("" + Math.min(300, Celular.numero(s))));
        else if (tipo == 3 || tipo == 8) t.fazer("Lendo os apps.", () -> tipo == 8 ? Apps.mexiveis(t) : Apps.instalados(t, false), l -> t.escolher("Qual app", Tela.nomes(l).toArray(new String[0]), i -> por.aceitar(l.get(i).pacote)));
        else if (tipo == 4) { JSONArray l = Poder.perfis(t); String[] n = new String[l.length()]; for (int i = 0; i < n.length; i++) n[i] = l.optJSONObject(i).optString("nome"); t.escolher("Qual perfil", n, i -> por.aceitar(n[i])); }
        else por.aceitar("");
    }

    /** Roda os passos em ordem, fora da linha principal, e para no primeiro que falhar. Serve com ou sem tela. */
    static String rodar(Context c, JSONObject r, Tela.Aceita<String> fala) {
        JSONArray p = passos(r);
        for (int i = 0; i < p.length(); i++) {
            JSONObject x = p.optJSONObject(i); String v = x.optString("v"), e = "";
            switch (x.optInt("t")) {
                case 0: { Shell.Saida s = Shell.rodar(v, 120, 200_000); e = s.erro(); break; }
                case 1: fala.aceitar(v); Shell.dormir(Math.min(15000, 800 + v.length() * 60L)); break;
                case 2: Shell.dormir(Celular.numero(v) * 1000L); break;
                case 3: { Intent a = c.getPackageManager().getLaunchIntentForPackage(v); if (a == null) e = "o app não abre ou não está instalado"; else if (Shell.pronto()) e = Shell.rodar("monkey -p " + Leitores.aspas(v) + " -c android.intent.category.LAUNCHER 1 >/dev/null").erro(); else try { c.startActivity(a.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception z) { e = Dados.motivo(z); } break; }
                case 4: { JSONArray l = Poder.perfis(c); e = "o perfil " + v + " não existe mais"; for (int k = 0; k < l.length(); k++) if (v.equals(l.optJSONObject(k).optString("nome"))) { e = Poder.ativar(c, l.optJSONObject(k)); break; } break; }
                case 5: e = Poder.voltar(c); break;
                case 6: e = Poder.banco(c); break;
                case 7: e = Poder.talkback(c, true); break;
                case 8: e = Apps.protegidos(c).contains(v) ? "não paro um app em uso como leitor, voz, teclado ou tela inicial" : Shell.rodar("am force-stop " + Leitores.aspas(v)).erro(); break;
                default: e = "passo desconhecido";
            }
            if (!e.isEmpty()) return r.optString("nome") + " parou no passo " + (i + 1) + ", " + descrever(c, x) + ": " + Tela.curto(e);
        }
        return r.optString("nome") + ": pronto.";
    }
    static JSONObject achar(Context c, String id) { for (JSONObject r : Dados.objetos(c, "rotinas")) if (id != null && id.equals(r.optString("id"))) return r; return null; }
    static String favorita(Context c) {
        JSONObject r = achar(c, Dados.prefs(c).getString("rotina_favorita", ""));
        return r == null ? "Escolha a rotina do bloco no Poco de Bolso, em Comandos e rotinas." : rodar(c, r, s -> new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> android.widget.Toast.makeText(c.getApplicationContext(), s, android.widget.Toast.LENGTH_LONG).show()));
    }
    private void atalho(JSONObject r) {
        ShortcutManager m = t.getSystemService(ShortcutManager.class);
        if (m == null || !m.isRequestPinShortcutSupported()) { t.falar("A tela inicial que você usa não aceita atalhos."); return; }
        m.requestPinShortcut(new ShortcutInfo.Builder(t, r.optString("id")).setShortLabel(r.optString("nome")).setIcon(Icon.createWithResource(t, R.drawable.icone))
                .setIntent(new Intent(t, AtalhoActivity.class).setAction("rodar").putExtra("id", r.optString("id"))).build(), null);
        t.falar("Pedi à tela inicial. Pode ser preciso confirmar.");
    }
}
