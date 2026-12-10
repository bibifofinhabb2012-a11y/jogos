package br.lancador.app;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 2.5: Bloco de notas braille: as notas, os atalhos de texto e os ajustes da escrita em braille ("secao": atalhos, ajustes). */
public class NotasActivity extends TelaBase {
    private String secao;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        secao = getIntent().getStringExtra("secao");
        if (secao == null) {
            botaoBarra("Nova nota", () -> abrirNota(null, false));
            botaoBarra("Em braille", () -> abrirNota(null, true));
        } else if ("atalhos".equals(secao)) botaoBarra("Novo atalho", () -> editarAtalho(null, null));
        botaoBarra("Voltar", this::finish);
    }

    @Override protected void onResume() { super.onResume(); desenhar(); }
    @Override protected boolean querGestos() { return true; }
    @Override protected boolean deslizou(int dx, int dy) { if (dx != 0) { voltarDeslizando(dx); return true; } return false; }

    private void desenhar() {
        limpar();
        if ("atalhos".equals(secao)) atalhos();
        else if ("ajustes".equals(secao)) ajustes();
        else notas();
    }

    private void abrirNota(String id, boolean braille) {
        startActivity(new Intent(this, NotaActivity.class).putExtra("id", id).putExtra("braille", braille));
    }

    private void notas() {
        fixarTitulo("Notas em braille");
        linha("Nova nota", null, () -> abrirNota(null, false), null);
        linha("Nova nota, já escrevendo em braille", null, () -> abrirNota(null, true), null);
        List<JSONObject> l = Braille.notas(this);
        cabecalho(l.isEmpty() ? "Nenhuma nota ainda" : l.size() == 1 ? "1 nota" : l.size() + " notas");
        for (JSONObject o : l) {
            String id = o.optString("id"), t = o.optString("texto");
            List<Object[]> as = new ArrayList<>();
            as.add(acao("Abrir", () -> abrirNota(id, false)));
            as.add(acao("Continuar em braille", () -> abrirNota(id, true)));
            as.add(acao("Ouvir", () -> falar(t)));
            as.add(acao("Enviar", () -> startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), "Enviar a nota"))));
            as.add(acao("Copiar", () -> NotaActivity.copiar(this, t)));
            as.add(acao("Salvar como arquivo de texto", () -> falar(NotaActivity.salvarArquivo(this, t))));
            as.add(acao("Apagar", () -> confirmar("Apagar a nota?", Braille.titulo(o), "Apagar", () -> { Braille.apagar(this, id); desenhar(); falar("Nota apagada."); })));
            linha(Braille.titulo(o) + "\n" + Braille.quando(this, o), Braille.titulo(o) + ", " + Braille.quando(this, o), () -> abrirNota(id, false), as);
        }
        cabecalho("Escrita em braille");
        int na = Braille.atalhos(this).size();
        entrada("Atalhos de texto", na == 0 ? "nenhum" : na == 1 ? "1 atalho" : na + " atalhos", () -> startActivity(new Intent(this, NotasActivity.class).putExtra("secao", "atalhos")));
        entrada("Ajustes do braille", null, () -> startActivity(new Intent(this, NotasActivity.class).putExtra("secao", "ajustes")));
        entrada("Como usar", null, this::comoUsar);
    }

    private void atalhos() {
        fixarTitulo("Atalhos de texto");
        texto("Escreva a abreviação e depois um espaço ou pontuação: ela vira a frase. Funciona com os seis dedos e com qualquer teclado nas notas. Exemplo: obg vira Obrigado, até amanhã!");
        Map<String, String> m = Braille.atalhos(this);
        if (m.isEmpty()) texto("Nenhum atalho ainda. Toque em Novo atalho.");
        for (Map.Entry<String, String> e : m.entrySet()) {
            String k = e.getKey(), v = e.getValue();
            List<Object[]> as = new ArrayList<>();
            as.add(acao("Editar", () -> editarAtalho(k, v)));
            as.add(acao("Apagar", () -> { Braille.guardarAtalho(this, k, null); desenhar(); falar("Atalho apagado."); }));
            linha(k + " → " + v, k + ", vira: " + v, () -> editarAtalho(k, v), as);
        }
    }

    private void editarAtalho(String abrev, String frase) {
        pedirTexto("Abreviação (uma palavra, como obg)", abrev == null ? "" : abrev, a -> {
            String k = Braille.normalizarAbrev(a);
            if (k.isEmpty()) return;
            pedirTexto("Vira esta frase", frase == null ? "" : frase, f -> {
                if (abrev != null && !abrev.equals(k)) Braille.guardarAtalho(this, abrev, null);
                Braille.guardarAtalho(this, k, f);
                desenhar();
                falar("Atalho guardado: " + k + ".");
            });
        });
    }

    private void ajustes() {
        fixarTitulo("Ajustes do braille");
        int j = Braille.jeito(this);
        entrada("Jeito de segurar", Braille.NOMES_JEITO[j], () -> {
            new AlertDialog.Builder(this).setTitle("Jeito de segurar").setSingleChoiceItems(Braille.NOMES_JEITO, j, (x, k) -> {
                Braille.prefs(this).edit().putInt("jeito", k).apply(); x.dismiss(); desenhar();
            }).setNegativeButton("Cancelar", null).show();
        });
        texto(Braille.jeito(this) == 0
                ? "Tela virada para longe: segure o celular deitado com as duas mãos, a tela para longe de você. Mão esquerda: pontos 1, 2 e 3, do indicador ao anelar. Mão direita: pontos 4, 5 e 6."
                : "Na mesa: o celular deitado, tela para cima. Mão esquerda à esquerda: pontos 1, 2 e 3, do indicador ao anelar. Mão direita à direita: pontos 4, 5 e 6.");
        linha(Braille.calibrado(this) ? "Calibragem: feita. Desfazer" : "Calibragem: posição padrão",
                null, () -> { if (Braille.calibrado(this)) { Braille.desfazerCalibragem(this); desenhar(); falar("Voltou à posição padrão."); }
                              else falar("Para calibrar: na escrita em braille, deslize três dedos para baixo e ponha os seis dedos na tela."); }, null);
        interruptor("Deitar a tela ao escrever", "a escrita fica na horizontal, como o teclado braille do TalkBack", Braille.deitar(this),
                v -> Braille.prefs(this).edit().putBoolean("deitar", v).apply());
        interruptor("Sons dos pontos", "um tom para cada ponto, um clique na letra e um som grave quando a combinação não é letra", Braille.sons(this),
                v -> Braille.prefs(this).edit().putBoolean("sons", v).apply());
        interruptor("Falar cada letra", null, Braille.falarLetra(this), v -> Braille.prefs(this).edit().putBoolean("falarLetra", v).apply());
        interruptor("Falar a palavra no espaço", null, Braille.falarPalavra(this), v -> Braille.prefs(this).edit().putBoolean("falarPalavra", v).apply());
    }

    private void comoUsar() {
        new AlertDialog.Builder(this).setTitle("Como usar").setMessage(
                "Escrever: toque em Escrever em braille. A tela inteira vira a área dos seis pontos. Encoste os dedos da letra juntos e solte: a letra entra e é falada.\n\n"
                + "Maiúscula: pontos 4 e 6, depois a letra. Número: pontos 3, 4, 5 e 6, depois as letras de a a j.\n\n"
                + "Um dedo para a direita: espaço. Para a esquerda: apaga a letra. Para cima: fala a palavra. Para baixo: lê a nota toda.\n\n"
                + "Dois dedos para a direita: nova linha. Para a esquerda: apaga a palavra. Para baixo: sai da escrita. Para cima: sai e chama " + Persona.nome(this) + ".\n\n"
                + "Três dedos para baixo: calibrar (ponha os seis dedos onde fica confortável). Três dedos para cima: quantas palavras tem.\n\n"
                + "Com o TalkBack ligado, " + Persona.nosOutrosApps(this).toLowerCase(java.util.Locale.ROOT) + " precisa estar ligada, para o toque passar direto. "
                + "Se preferir, use o teclado braille do TalkBack no campo da nota: os atalhos e " + Persona.nome(this) + " funcionam igual.\n\n"
                + "Também dá para pedir falando: anote comprar pão; leia a minha última nota; leia a nota do mercado.")
                .setPositiveButton("Fechar", null).show();
    }
}
