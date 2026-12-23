package br.cenafalada.app;

import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * As duas peças que o TalkBack encontra na parte visual do projeto: a prévia (um botão que toca e pausa, com ações no
 * menu do TalkBack) e a linha do tempo (um controle ajustável: deslizar para cima ou para baixo move a agulha).
 * São transparentes e ficam exatamente sobre o desenho feito pela página (web/js/visual.js), que é escondido do leitor.
 * A página manda nome, estado, posição e ações (Ponte.pecasAtualizar) e recebe tudo de volta em window.Visual.
 * No modo enxuto (web/js/enxuto.js) as peças são outras duas: o nome do projeto (um título) e a linha do tempo falante,
 * que fica sobre a linha da página e existe mesmo com a imagem na tela desligada.
 * Na linha do tempo o toque passa direto para a página: quem enxerga arrasta e faz pinça lá.
 */
final class PecasVisuais {
    private static final int BASE_ACAO = 0x7f0a0300;

    private static final class Acao { String id, nome; }

    private final MainActivity tela;
    final Peca previa, linha, titulo;
    private String ultimo = "";

    final class Peca extends View {
        final boolean ajustavel, ehTitulo;
        String nome = "", estado = "", clique = "";
        int max = 1, pos = 0;
        final List<Acao> acoes = new ArrayList<>();
        private String conteudo = "";

        Peca(Context c, boolean ajustavel, boolean ehTitulo) {
            super(c);
            this.ajustavel = ajustavel; this.ehTitulo = ehTitulo;
            setVisibility(GONE);
            setFocusable(true);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            // só a prévia recebe o toque; sem isto a linha do tempo tiraria o arrasto da página
            if (!ajustavel && !ehTitulo) setOnClickListener(v -> tela.js("window.Visual && window.Visual.tocar()"));
        }

        /** Sem isto, explorar com o dedo cairia na página que está embaixo, onde o desenho é mudo. */
        @Override public boolean onHoverEvent(MotionEvent e) { super.onHoverEvent(e); return true; }

        @Override public boolean onKeyDown(int tecla, android.view.KeyEvent e) {
            if (ajustavel && (tecla == android.view.KeyEvent.KEYCODE_DPAD_RIGHT || tecla == android.view.KeyEvent.KEYCODE_DPAD_LEFT)) {
                passo(tecla == android.view.KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
                return true;
            }
            return super.onKeyDown(tecla, e);
        }

        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setContentDescription(nome);
            if (ehTitulo) {
                info.setClassName("android.widget.TextView");
                if (Build.VERSION.SDK_INT >= 28) info.setHeading(true);
                return;
            }
            if (Build.VERSION.SDK_INT >= 30 && !estado.isEmpty()) info.setStateDescription(estado);
            info.setClickable(true);
            info.addAction(new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, clique));
            if (ajustavel) {
                info.setClassName("android.widget.SeekBar");
                info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT, 0, max, pos));
                if (pos < max) info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
                if (pos > 0) info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
                info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS);
            } else info.setClassName("android.widget.Button");
            for (int k = 0; k < acoes.size(); k++)
                info.addAction(new AccessibilityNodeInfo.AccessibilityAction(BASE_ACAO + k, acoes.get(k).nome));
        }

        @Override public boolean performAccessibilityAction(int acao, Bundle args) {
            int k = acao - BASE_ACAO;
            if (k >= 0 && k < acoes.size()) { tela.js("window.Visual && window.Visual.fazer('" + acoes.get(k).id + "')"); return true; }
            if (ajustavel) {
                if (acao == AccessibilityNodeInfo.ACTION_CLICK) { tela.js("window.Visual && window.Visual.acoesDaCena()"); return true; }
                if (acao == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) { passo(1); return true; }
                if (acao == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) { passo(-1); return true; }
                if (acao == AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId() && args != null) {
                    int alvo = Math.round(args.getFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, pos));
                    tela.js("window.Visual && window.Visual.irFalando(" + alvo + ")");
                    return true;
                }
            }
            return super.performAccessibilityAction(acao, args);
        }

        void aplicar(JSONObject o) throws Exception {
            if (o == null) { setVisibility(GONE); return; }
            int x = o.optInt("x"), y = o.optInt("y"), w = Math.max(1, o.optInt("w")), h = Math.max(1, o.optInt("h"));
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) getLayoutParams();
            if (lp.leftMargin != x || lp.topMargin != y || lp.width != w || lp.height != h) {
                lp.leftMargin = x; lp.topMargin = y; lp.width = w; lp.height = h;
                setLayoutParams(lp);
            }
            setVisibility(VISIBLE);
            nome = o.optString("nome"); estado = o.optString("estado"); clique = o.optString("clique");
            max = Math.max(1, o.optInt("max", 1)); pos = Math.max(0, Math.min(max, o.optInt("pos")));
            acoes.clear();
            JSONArray l = o.optJSONArray("acoes");
            for (int i = 0; l != null && i < l.length() && i < 32; i++) {
                Acao a = new Acao();
                a.id = l.getJSONObject(i).optString("id").replaceAll("[^A-Za-z0-9_-]", "");
                a.nome = l.getJSONObject(i).optString("nome");
                if (!a.id.isEmpty() && !a.nome.isEmpty()) acoes.add(a);
            }
            // o TalkBack guarda uma cópia da peça: este aviso, que não é falado, faz ele ler de novo
            String agora = o.toString();
            if (agora.equals(conteudo)) return;
            conteudo = agora;
            AccessibilityManager am = (AccessibilityManager) getContext().getSystemService(Context.ACCESSIBILITY_SERVICE);
            if (am == null || !am.isEnabled()) return;
            AccessibilityEvent ev = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);
            ev.setContentChangeTypes(AccessibilityEvent.CONTENT_CHANGE_TYPE_UNDEFINED);
            sendAccessibilityEventUnchecked(ev);
        }
    }

    PecasVisuais(MainActivity tela, FrameLayout raiz, View pagina) {
        this.tela = tela;
        previa = new Peca(tela, false, false);
        linha = new Peca(tela, true, false);
        titulo = new Peca(tela, false, true);
        previa.setId(View.generateViewId());
        linha.setId(View.generateViewId());
        titulo.setId(View.generateViewId());
        if (pagina.getId() == View.NO_ID) pagina.setId(View.generateViewId());
        raiz.addView(previa, new FrameLayout.LayoutParams(1, 1));
        raiz.addView(linha, new FrameLayout.LayoutParams(1, 1));
        raiz.addView(titulo, new FrameLayout.LayoutParams(1, 1));
        // ordem ao deslizar: prévia ou título (nunca as duas), linha do tempo, página
        titulo.setAccessibilityTraversalBefore(linha.getId());
        previa.setAccessibilityTraversalBefore(linha.getId());
        linha.setAccessibilityTraversalBefore(pagina.getId());
    }

    void passo(int dir) { tela.js("window.Visual && window.Visual.passo(" + dir + ")"); }

    /** Foco do leitor de tela numa peça. Ela pode ainda estar voltando de uma janela que fechou: tenta por meio segundo. */
    void focar(String qual) { focar("titulo".equals(qual) ? titulo : linha, 4); }

    private void focar(Peca x, int vezes) {
        x.postDelayed(() -> {
            if (x.getVisibility() != View.VISIBLE || x.getWidth() < 2) { if (vezes > 1) focar(x, vezes - 1); return; }
            x.requestFocus();
            x.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
        }, 120);
    }

    /** O foco do TalkBack ou do teclado está na linha do tempo (aí os botões de volume movem a agulha). */
    boolean linhaFocada() { return linha.getVisibility() == View.VISIBLE && (linha.isAccessibilityFocused() || linha.isFocused()); }

    /** Na thread de interface, com {previa: {...}, linha: {...}, titulo: {...}} em pixels; a que falta some. */
    void atualizar(String json) {
        if (json == null || json.equals(ultimo)) return;
        ultimo = json;
        try {
            JSONObject o = json.isEmpty() ? new JSONObject() : new JSONObject(json);
            previa.aplicar(o.optJSONObject("previa"));
            linha.aplicar(o.optJSONObject("linha"));
            titulo.aplicar(o.optJSONObject("titulo"));
        } catch (Exception e) {
            previa.setVisibility(View.GONE);
            linha.setVisibility(View.GONE);
            titulo.setVisibility(View.GONE);
        }
    }
}
