package br.argus.app;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** O último relatório, uma linha por vez, com os títulos navegáveis. */
public final class RelatorioActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Visual vi = new Visual(this);
        LinearLayout c = vi.coluna();
        c.setPadding(vi.dp(20), vi.dp(16), vi.dp(20), 0);
        TextView titulo = vi.titulo("Último relatório", 26);
        c.addView(titulo);
        List<String> linhas = new ArrayList<>();
        for (String s : Pasta.textoDoUltimo(this).split("\n")) if (!s.trim().isEmpty()) linhas.add(s);
        if (linhas.isEmpty()) c.addView(vi.texto("Nenhum relatório ainda.", 18, vi.letra));
        else {
            LinearLayout botoes = new LinearLayout(this);
            View copiar = vi.botao("Copiar", false, () -> MainActivity.copiar(this, titulo)), mandar = vi.botao("Compartilhar", true, () -> MainActivity.compartilhar(this, titulo));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1), q = new LinearLayout.LayoutParams(0, -2, 1);
            q.leftMargin = vi.dp(10);
            botoes.addView(copiar, p);
            botoes.addView(mandar, q);
            c.addView(botoes);
        }
        Lista<String> lista = new Lista<>(false, (s, velha) -> {
            TextView t = velha == null ? vi.texto("", 17, vi.letra) : (TextView) velha;
            boolean cabeca = Teste.titulo(s);
            t.setText(s);
            t.setTextSize(cabeca ? 20 : 17);
            t.setTypeface(cabeca ? Typeface.create("sans-serif-medium", Typeface.NORMAL) : Typeface.DEFAULT);
            t.setPadding(0, vi.dp(cabeca ? 20 : 4), 0, vi.dp(6));
            if (Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(cabeca);
            return t;
        });
        lista.trocar(linhas);
        ListView l = new ListView(this);
        l.setDivider(null);
        l.setAdapter(lista);
        c.addView(l, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout raiz = new LinearLayout(this);
        raiz.addView(c, new LinearLayout.LayoutParams(-1, -1));
        vi.mostrar(raiz);
    }
}
