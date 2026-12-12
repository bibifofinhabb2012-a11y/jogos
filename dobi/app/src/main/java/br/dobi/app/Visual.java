package br.dobi.app;

import android.app.Activity;
import android.graphics.Color;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;

/**
 * Aparência e barras do sistema, no padrão dos apps (nasceu no Lançador 2.8, ver ../CONVENCOES.md).
 * Edge-to-edge, barras transparentes, sem as faixas opacas, ícones conforme o fundo.
 * O conteúdo recebe o recuo das barras para não ficar embaixo delas.
 */
final class Visual {
    private Visual() {}

    /** Cores base do app (verde do Dobi). */
    static final int FUNDO = Color.parseColor("#0F1C1A");
    static final int FUNDO_CARTAO = Color.parseColor("#17302B");
    static final int DESTAQUE = Color.parseColor("#2FB38C");
    static final int TEXTO = Color.parseColor("#E8F3F0");
    static final int TEXTO_FRACO = Color.parseColor("#9DB5AF");

    /** Vai até as bordas e deixa as barras transparentes, sem faixa opaca. Ícones claros (fundo escuro). */
    static void aplicarBarras(Activity a) {
        Window w = a.getWindow();
        if (Build.VERSION.SDK_INT >= 30) {
            w.setDecorFitsSystemWindows(false);
        } else {
            w.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) {
            w.setStatusBarContrastEnforced(false);
            w.setNavigationBarContrastEnforced(false);
        }
        iconesClaros(a);
    }

    /** Ícones das barras claros (para fundo escuro). */
    static void iconesClaros(Activity a) {
        Window w = a.getWindow();
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = w.getInsetsController();
            if (c != null) {
                c.setSystemBarsAppearance(0,
                        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                                | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
            }
        } else {
            w.getDecorView().setSystemUiVisibility(w.getDecorView().getSystemUiVisibility()
                    & ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }
    }

    /** Aplica o recuo das barras (e do teclado) como espaço interno, para o conteúdo não ficar embaixo delas. */
    static void recuarBarras(View alvo) {
        alvo.setOnApplyWindowInsetsListener((v, insets) -> {
            int topo, baixo, esq, dir;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets b = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                topo = b.top; baixo = b.bottom; esq = b.left; dir = b.right;
            } else {
                topo = insets.getSystemWindowInsetTop();
                baixo = insets.getSystemWindowInsetBottom();
                esq = insets.getSystemWindowInsetLeft();
                dir = insets.getSystemWindowInsetRight();
            }
            v.setPadding(esq, topo, dir, baixo);
            return insets;
        });
    }
}
