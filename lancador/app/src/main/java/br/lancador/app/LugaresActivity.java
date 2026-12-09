package br.lancador.app;

import android.Manifest;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Lugares (1.5): onde estou, lugares salvos, bússola e caminho até eles. */
public class LugaresActivity extends TelaBase {
    private static final int P_LOC = 1, P_FUNDO = 2;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        fixarTitulo("Lugares");
        botaoBarra("Onde estou", this::ondeEstou);
        botaoBarra("Salvar aqui", () -> pedirTexto("Nome deste lugar (casa, trabalho, ponto de ônibus...)", "", this::salvarAqui));
        botaoBarra("Voltar", this::finish);
    }

    @Override protected void onResume() { super.onResume(); desenhar(); }
    @Override protected boolean querGestos() { return true; }
    @Override protected boolean deslizou(int dx, int dy) { if (dx != 0) { voltarDeslizando(dx); return true; } return false; }
    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) { desenhar(); Gatilhos.reprogramar(this); }

    private void pedirLocalizacao() { requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, P_LOC); }

    private void ondeEstou() {
        if (!Lugares.permitido(this)) { pedirLocalizacao(); return; }
        falar("Procurando pelo GPS.");
        rodarFora(() -> {
            String r;
            try { r = Lugares.ondeEstou(this); } catch (Exception e) { r = "Não deu: " + e.getMessage(); }
            String f = r;
            runOnUiThread(() -> { desenhar(); cabecalho("Onde estou"); focar(texto(f)); falar(f); });
        });
    }

    private void salvarAqui(String nome) {
        if (!Lugares.permitido(this)) { pedirLocalizacao(); return; }
        falar("Salvando pelo GPS.");
        rodarFora(() -> {
            String r;
            try { r = Lugares.salvarAqui(this, nome); } catch (Exception e) { r = "Não deu: " + e.getMessage(); }
            String f = r;
            runOnUiThread(() -> { desenhar(); falar(f); });
        });
    }

    private void desenhar() {
        limpar();
        if (!Lugares.permitido(this)) entrada("Permitir a localização", "para Onde estou e para salvar lugares", this::pedirLocalizacao);
        else if (Build.VERSION.SDK_INT >= 29 && checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            entrada("Localização o tempo todo", "para as rotinas de chegar e sair funcionarem com o Lançador fechado: escolha Permitir o tempo todo",
                    () -> requestPermissions(new String[]{Manifest.permission.ACCESS_BACKGROUND_LOCATION}, P_FUNDO));
        List<JSONObject> l = Lugares.lista(this);
        if (l.isEmpty()) { texto("Nenhum lugar salvo. Vá até o lugar e toque em Salvar aqui, ou diga ao Falar com o Lançador: salve este lugar como casa."); return; }
        cabecalho("Lugares salvos");
        for (int k = 0; k < l.size(); k++) {
            JSONObject o = l.get(k);
            String nome = o.optString("nome");
            List<Object[]> as = new ArrayList<>();
            as.add(acao("Bússola até lá", () -> startActivity(new Intent(this, BussolaActivity.class).putExtra("lugar", nome))));
            as.add(acao("Caminho a pé", () -> caminho(o, "w")));
            as.add(acao("Caminho de carro", () -> caminho(o, "d")));
            as.add(acao("Caminho de transporte público", () -> caminho(o, "r")));
            as.add(acao("Renomear", () -> pedirTexto("Novo nome", nome, t -> {
                List<JSONObject> n = Lugares.lista(this);
                for (JSONObject x : n) if (x.optString("nome").equals(nome)) try { x.put("nome", t); } catch (Exception e) { /* nada */ }
                Lugares.salvar(this, n); desenhar(); falar("Renomeado.");
            })));
            as.add(acao("Apagar", () -> confirmar("Apagar o lugar?", nome, "Apagar", () -> {
                List<JSONObject> n = Lugares.lista(this);
                n.removeIf(x -> x.optString("nome").equals(nome));
                Lugares.salvar(this, n); desenhar(); falar("Apagado.");
            })));
            String end = o.optString("endereco");
            linha(nome + (end.isEmpty() ? "" : "\n" + end), nome + (end.isEmpty() ? "" : ", " + end), null, as);
        }
    }

    private void caminho(JSONObject o, String modo) {
        Uri u = Uri.parse("google.navigation:q=" + o.optDouble("lat") + "," + o.optDouble("lon") + "&mode=" + modo);
        try { startActivity(new Intent(Intent.ACTION_VIEW, u)); }
        catch (Exception e) { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("geo:" + o.optDouble("lat") + "," + o.optDouble("lon") + "?q=" + o.optDouble("lat") + "," + o.optDouble("lon")))); }
    }
}
