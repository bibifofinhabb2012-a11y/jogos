package br.aventuras.app;

import android.content.res.ColorStateList;
import android.view.View;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.Arrays;

/** Ajustes: modo, controles, sons e aparência. Cada controle e cada enfeite liga e desliga. */
public class AjustesActivity extends TelaBase {
    private Sons sons;

    @Override protected void desenha() {
        boolean classico = Ajustes.classico(this);
        titulo("Ajustes");
        opcoes("Modo de jogo", new String[]{"Aventura, com sons e ajudas", "Clássico, só texto"}, classico ? 1 : 0, i -> {
            Ajustes.muda(this, "classico", i == 1);
            int y = rolagem.getScrollY();
            monta();
            rolagem.post(() -> rolagem.scrollTo(0, y));
            focar(achaMarcado(i == 1 ? "Clássico, só texto" : "Aventura, com sons e ajudas"));
        });
        if (classico) texto("No modo clássico, os controles e sons abaixo ficam desligados. Suas escolhas ficam guardadas.");

        secao("Controles");
        chave(Ajustes.VOZ, "Botão de falar o comando");
        chave(Ajustes.ACOES, "Ações do lugar no menu do TalkBack");
        chave(Ajustes.BOTAO_ACOES, "Botão Ações daqui");
        chave(Ajustes.BUSSOLA, "Bússola na tela");
        chave(Ajustes.VIBRAR, "Vibração por direção");
        chave(Ajustes.INCLINAR, "Segurar e inclinar para andar");
        chave(Ajustes.SACUDIR, "Sacudir para repetir");
        chave(Ajustes.FONE, "Botões do fone");
        chave(Ajustes.FACIL, "Modo fácil: um som em cada sala parecida");
        chave(Ajustes.LER, "Ler as respostas com a voz do celular quando não houver leitor de tela");

        secao("Sons");
        chave(Ajustes.EFEITOS, "Efeitos");
        volume("Volume dos efeitos", "volumeEfeitos");
        chave(Ajustes.AMBIENTE, "Som de fundo do lugar");
        volume("Volume do fundo", "volumeAmbiente");
        chave(Ajustes.LADO, "Som que indica o lado, melhor com fone");

        aparencia("Cores", "tema", Tema.NOMES);
        aparencia("Tamanho da letra", "letra", Tema.LETRAS);
        aparencia("Barras do sistema", "barras", Tema.BARRAS);
        secao("Enfeites");
        chave(Ajustes.DESENHO, "Desenho do lugar");
    }

    private void aparencia(String nome, String chave, String[] itens) {
        opcoes(nome, itens, Ajustes.numero(this, chave), i -> {
            Ajustes.numero(this, chave, i);
            int y = rolagem.getScrollY();
            monta();
            rolagem.post(() -> rolagem.scrollTo(0, y));
            focar(achaMarcado(itens[i]));
        });
    }

    private View achaMarcado(String rotulo) {
        java.util.ArrayList<View> l = new java.util.ArrayList<>();
        tela.findViewsWithText(l, rotulo, View.FIND_VIEWS_WITH_TEXT);
        return l.isEmpty() ? titulo : l.get(0);
    }

    private void chave(String nome, String rotulo) {
        Switch s = new Switch(this);
        s.setText(rotulo);
        s.setTextSize(tema.letra);
        s.setTextColor(tema.texto);
        s.setMinHeight(dp(56));
        s.setThumbTintList(ColorStateList.valueOf(tema.destaque));
        s.setChecked(Ajustes.escolhido(this, nome));
        s.setOnCheckedChangeListener((b, v) -> Ajustes.muda(this, nome, v));
        poe(s);
    }

    private void volume(String rotulo, String nome) {
        TextView t = texto(rotulo);
        SeekBar b = new SeekBar(this);
        b.setMax(10);
        b.setProgress(Ajustes.numero(this, nome));
        b.setMinimumHeight(dp(52));
        b.setContentDescription(rotulo);
        b.setProgressTintList(ColorStateList.valueOf(tema.destaque));
        b.setThumbTintList(ColorStateList.valueOf(tema.destaque));
        t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        t.setFocusable(false);
        b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar x, int v, boolean daPessoa) {
                if (!daPessoa) return;
                Ajustes.numero(AjustesActivity.this, nome, v);
                if (sons == null) sons = new Sons(AjustesActivity.this);
                if (nome.equals("volumeEfeitos")) sons.efeitos(Arrays.asList("moeda"), 0, 0);
                else sons.ambiente("mar");
            }

            @Override public void onStartTrackingTouch(SeekBar x) {
            }

            @Override public void onStopTrackingTouch(SeekBar x) {
            }
        });
        poe(b);
    }

    @Override protected void onPause() {
        if (sons != null) sons.fecha();
        sons = null;
        super.onPause();
    }
}
