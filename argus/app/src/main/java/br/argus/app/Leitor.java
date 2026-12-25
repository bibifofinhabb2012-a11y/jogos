package br.argus.app;

import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.InputType;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Transforma a árvore de acessibilidade em itens, na ordem em que o leitor de tela passa por eles. */
final class Leitor {
    final List<Item> itens = new ArrayList<>();
    final List<AccessibilityNodeInfo> nos = new ArrayList<>();
    /** Onde há campo de senha: é coberto na captura. */
    final List<Rect> senhas = new ArrayList<>();
    final String pacote;

    private final float densidade;
    private final long limite = SystemClock.uptimeMillis() + 5000;
    private int visitados;

    Leitor(AccessibilityNodeInfo raiz, float densidade) {
        this.densidade = densidade;
        pacote = raiz.getPackageName() == null ? "" : raiz.getPackageName().toString();
        visitar(raiz, null, null, 0);
        ordenar();
    }

    static boolean senha(AccessibilityNodeInfo n) {
        if (n.isPassword()) return true;
        int t = n.getInputType(), classe = t & InputType.TYPE_MASK_CLASS, v = t & InputType.TYPE_MASK_VARIATION;
        // com "mostrar senha" ligado, isPassword vira falso; o tipo do campo continua dizendo
        if (classe == InputType.TYPE_CLASS_TEXT) return v == InputType.TYPE_TEXT_VARIATION_PASSWORD
            || v == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD || v == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD;
        return classe == InputType.TYPE_CLASS_NUMBER && v == InputType.TYPE_NUMBER_VARIATION_PASSWORD;
    }

    private static boolean acionavel(AccessibilityNodeInfo n) {
        return n.isClickable() || n.isLongClickable() || n.isCheckable() || n.isEditable() || senha(n)
            || classe(n).endsWith("SeekBar") || (Build.VERSION.SDK_INT >= 28 && n.isScreenReaderFocusable());
    }

    private static String classe(AccessibilityNodeInfo n) { return n.getClassName() == null ? "" : n.getClassName().toString(); }

    private static String papelWeb(AccessibilityNodeInfo n) {
        Bundle b = n.getExtras();
        CharSequence c = b == null ? null : b.getCharSequence("AccessibilityNodeInfo.chromeRole");
        return c == null ? "" : c.toString();
    }

    private static boolean link(AccessibilityNodeInfo n) { return papelWeb(n).toLowerCase(java.util.Locale.ROOT).contains("link"); }

    private void visitar(AccessibilityNodeInfo n, StringBuilder dono, Rect rolagem, int nivel) {
        if (n == null || nivel > 80 || ++visitados > 4000 || SystemClock.uptimeMillis() > limite) return;
        if (nivel > 0 && !n.isVisibleToUser()) return;
        boolean acao = acionavel(n), senha = senha(n);
        if (senha) { Rect r = new Rect(); n.getBoundsInScreen(r); senhas.add(r); }
        Rect rola = rolagem;
        if (n.isScrollable()) { rola = new Rect(); n.getBoundsInScreen(rola); }
        String proprio = senha || n.isEditable() ? rotuloDoCampo(n) : proprio(n);
        if (!acao) {
            if (!proprio.isEmpty()) {
                if (dono != null) dono.append(dono.length() > 0 ? ", " : "").append(proprio);
                else guardar(n, proprio, rolagem, false);
            }
            filhos(n, dono, rola, nivel);
            return;
        }
        Item it = guardar(n, proprio, rolagem, true);
        int depois = itens.size();
        StringBuilder junto = new StringBuilder();
        filhos(n, junto, rola, nivel);
        if (it.editavel) {
            it.semDica = proprio.isEmpty();
            String valor = senha || n.isShowingHintText() ? "" : Analise.limpo(n.getText());
            if (!valor.isEmpty() && !valor.equals(proprio)) it.texto = proprio.isEmpty() ? valor : proprio + ": " + valor;
            return;
        }
        if (it.texto.isEmpty()) it.texto = junto.toString();
        if (!it.texto.isEmpty()) return;
        // recipiente mudo com controles próprios dentro: o leitor de tela para nos de dentro
        for (int k = depois; k < itens.size(); k++) if (itens.get(k).acionavel) {
            int eu = itens.indexOf(it);
            itens.remove(eu);
            nos.remove(eu);
            return;
        }
    }

    private void filhos(AccessibilityNodeInfo n, StringBuilder dono, Rect rola, int nivel) {
        for (int i = 0; i < n.getChildCount(); i++) visitar(n.getChild(i), dono, rola, nivel + 1);
    }

    private static String proprio(AccessibilityNodeInfo n) {
        String d = Analise.limpo(n.getContentDescription());
        if (!d.isEmpty()) return d;
        d = Analise.limpo(n.getText());
        if (d.isEmpty()) d = Analise.limpo(n.getHintText());
        return d.isEmpty() ? rotuladoPor(n) : d;
    }

    private static String rotuladoPor(AccessibilityNodeInfo n) {
        AccessibilityNodeInfo r = n.getLabeledBy();
        if (r == null || senha(r)) return "";
        String d = Analise.limpo(r.getContentDescription());
        return d.isEmpty() ? Analise.limpo(r.getText()) : d;
    }

    /** Nunca o que está escrito no campo, só o nome dele. */
    private static String rotuloDoCampo(AccessibilityNodeInfo n) {
        String d = Analise.limpo(n.getContentDescription());
        if (d.isEmpty()) d = rotuladoPor(n);
        return d.isEmpty() ? Analise.limpo(n.getHintText()) : d;
    }

    private Item guardar(AccessibilityNodeInfo n, String texto, Rect rolagem, boolean acao) {
        Item it = new Item();
        String c = classe(n);
        it.texto = texto;
        it.acionavel = acao;
        it.senha = senha(n);
        it.editavel = n.isEditable() || it.senha;
        it.clicavel = n.isClickable() || (n.isCheckable() && acao);
        it.link = link(n);
        it.imagem = c.endsWith("ImageView") || c.endsWith("ImageButton") || c.endsWith(".Image");
        it.tipo = tipo(n, c, it);
        it.estado = estado(n);
        String id = n.getViewIdResourceName();
        it.id = id == null ? "" : id.substring(id.indexOf('/') + 1);
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        it.largura = r.width() / densidade;
        it.altura = r.height() / densidade;
        if (rolagem != null) {
            it.cortadoAltura = r.top <= rolagem.top || r.bottom >= rolagem.bottom;
            it.cortadoLargura = r.left <= rolagem.left || r.right >= rolagem.right;
        }
        itens.add(it);
        nos.add(n);
        return it;
    }

    private static String tipo(AccessibilityNodeInfo n, String c, Item it) {
        if (it.senha) return "campo de senha";
        if (it.editavel) return "campo de edição";
        CharSequence papel = n.getExtras() == null ? null : n.getExtras().getCharSequence("AccessibilityNodeInfo.roleDescription");
        if (papel != null && !Analise.limpo(papel).isEmpty()) return Analise.limpo(papel);
        if (it.link) return "link";
        if (c.endsWith("ImageButton")) return "botão";
        if (c.endsWith("ToggleButton") || c.endsWith("Switch") || c.endsWith("SwitchCompat")) return "chave";
        if (c.endsWith("RadioButton")) return "botão de opção";
        if (c.endsWith("CheckBox") || c.endsWith("CheckedTextView")) return "caixa de seleção";
        if (c.endsWith("Button")) return "botão";
        if (c.endsWith("SeekBar")) return "controle deslizante";
        if (c.endsWith("ProgressBar")) return "barra de progresso";
        if (c.endsWith("Spinner")) return "lista suspensa";
        if (Build.VERSION.SDK_INT >= 28 && n.isHeading()) return "título";
        if (it.imagem) return "imagem";
        return it.clicavel ? "item clicável" : "texto";
    }

    private static String estado(AccessibilityNodeInfo n) {
        List<String> e = new ArrayList<>();
        String dito = Build.VERSION.SDK_INT >= 30 && !senha(n) ? Analise.limpo(n.getStateDescription()) : "";
        if (!dito.isEmpty()) e.add(dito);
        else if (n.isCheckable()) e.add(n.isChecked() ? "marcado" : "não marcado");
        if (n.isSelected()) e.add("selecionado");
        if (!n.isEnabled()) e.add("desativado");
        if (n.getActionList().contains(AccessibilityAction.ACTION_EXPAND)) e.add("recolhido");
        if (n.getActionList().contains(AccessibilityAction.ACTION_COLLAPSE)) e.add("expandido");
        AccessibilityNodeInfo.RangeInfo v = n.getRangeInfo();
        if (v != null && dito.isEmpty()) e.add(String.format(Teste.BR, "%.0f de %.0f", v.getCurrent(), v.getMax()));
        if (n.getLiveRegion() != 0) e.add("anuncia mudanças");
        return String.join(", ", e);
    }

    private void ordenar() {
        Map<AccessibilityNodeInfo, Integer> onde = new HashMap<>();
        for (int i = 0; i < nos.size(); i++) onde.put(nos.get(i), i);
        List<int[]> pares = new ArrayList<>();
        for (int i = 0; i < nos.size(); i++) {
            Integer antesDe = onde.get(nos.get(i).getTraversalBefore()), depoisDe = onde.get(nos.get(i).getTraversalAfter());
            if (antesDe != null) pares.add(new int[]{i, antesDe});
            if (depoisDe != null) pares.add(new int[]{depoisDe, i});
        }
        if (pares.isEmpty()) return;
        List<Item> a = new ArrayList<>(itens);
        List<AccessibilityNodeInfo> b = new ArrayList<>(nos);
        itens.clear();
        nos.clear();
        for (int i : Analise.ordenar(a.size(), pares)) { itens.add(a.get(i)); nos.add(b.get(i)); }
    }

    /** Árvore completa para o problema marcado: uma linha por elemento, com o nível. */
    static String arvore(AccessibilityNodeInfo raiz) {
        StringBuilder s = new StringBuilder();
        arvore(raiz, 0, s, new int[1], SystemClock.uptimeMillis() + 4000);
        return s.toString();
    }

    private static void arvore(AccessibilityNodeInfo n, int nivel, StringBuilder s, int[] conta, long limite) {
        if (n == null || nivel > 80 || SystemClock.uptimeMillis() > limite) return;
        if (++conta[0] > 1500) { if (conta[0] == 1501) s.append("Árvore cortada em 1500 elementos.\n"); return; }
        String c = classe(n), id = n.getViewIdResourceName();
        s.append("nível ").append(nivel).append(", ").append(c.substring(c.lastIndexOf('.') + 1));
        if (id != null) s.append(", id ").append(id.substring(id.indexOf('/') + 1));
        if (senha(n)) s.append(", campo de senha");
        else {
            por(s, "texto", n.getText());
            por(s, "descrição", n.getContentDescription());
        }
        por(s, "dica", n.getHintText());
        if (n.isClickable()) s.append(", clicável");
        if (n.isLongClickable()) s.append(", aceita toque longo");
        if (n.isFocusable()) s.append(", focável");
        if (n.isScrollable()) s.append(", rola");
        if (!n.isVisibleToUser()) s.append(", fora da vista");
        String e = estado(n);
        if (!e.isEmpty()) s.append(", ").append(e);
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        s.append(", posição ").append(r.left).append(' ').append(r.top).append(' ').append(r.right).append(' ').append(r.bottom).append('\n');
        for (int i = 0; i < n.getChildCount(); i++) arvore(n.getChild(i), nivel + 1, s, conta, limite);
    }

    private static void por(StringBuilder s, String nome, CharSequence v) {
        String t = Analise.limpo(v);
        if (!t.isEmpty()) s.append(", ").append(nome).append(" \"").append(Analise.curto(t, 300)).append('"');
    }
}
