package br.lancador.app;

import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;

/** Relatório (1.5): bateria, apps que mais gastam e espaço, para ouvir. */
public class RelatorioActivity extends TelaBase {
    private String bateria = "", espaco = "Medindo o espaço…";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        fixarTitulo("Bateria e espaço");
        botaoBarra("Atualizar", this::medir);
        botaoBarra("Voltar", this::finish);
    }

    @Override protected void onResume() { super.onResume(); medir(); }
    @Override protected boolean querGestos() { return true; }
    @Override protected boolean deslizou(int dx, int dy) { if (dx != 0) { voltarDeslizando(dx); return true; } return false; }

    private void medir() {
        bateria = Relatorio.bateria(this);
        desenhar();
        rodarFora(() -> {
            String e = Relatorio.espaco(this);
            runOnUiThread(() -> { espaco = e; desenhar(); });
        });
    }

    private void desenhar() {
        limpar();
        cabecalho("Bateria");
        android.widget.TextView t = texto(bateria);
        if (!Relatorio.temUso(this)) entrada("Liberar o uso dos apps", Privilegio.pronto() ? "pelo Shizuku, sem abrir outra tela" : "abre a tela Acesso ao uso", () -> {
            if (Privilegio.pronto()) rodarFora(() -> { boolean ok = Relatorio.liberarUso(this); runOnUiThread(() -> { falar(ok ? "Liberado." : "Não deu."); medir(); }); });
            else try { startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)); } catch (Exception e) { falar("Não abriu."); }
        });
        entrada("Economia de bateria do Android", null, () -> { try { startActivity(new Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)); } catch (Exception e) { falar("Não abriu."); } });
        cabecalho("Espaço");
        texto(espaco);
        entrada("Liberar espaço (limpeza do Android)", null, () -> {
            try { startActivity(new Intent("android.os.storage.action.MANAGE_STORAGE")); }
            catch (Exception e) { try { startActivity(new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)); } catch (Exception x) { falar("Não abriu."); } }
        });
        entrada("Abrir os Arquivos", null, () -> startActivity(new Intent(this, ArquivosActivity.class)));
        focar(t);
    }
}
