package br.pokemonacessivel;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.graphics.Insets;
import android.os.Build;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;

final class Visual {
    static final int FUNDO = 0xff101526, AZUL = 0xff2b3a67, VERMELHO = 0xffb8323c,
            AMARELO = 0xffffcb05, VERDE = 0xff1f6f54;

    static int dp(Activity a, int v) {
        return Math.round(v * a.getResources().getDisplayMetrics().density);
    }

    static boolean contraste; // fundo preto com borda amarela

    static Button botao(Activity a, String texto, int cor) {
        Button b = new Button(a);
        b.setText(texto);
        b.setAllCaps(false);
        b.setTextColor(0xffffffff);
        b.setTextSize(15);
        b.setPadding(4, 4, 4, 4);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        GradientDrawable d = new GradientDrawable();
        d.setColor(contraste ? 0xff000000 : cor);
        if (contraste) d.setStroke(dp(a, 2), AMARELO);
        d.setCornerRadius(dp(a, 14));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x55ffffff), d, null));
        b.setStateListAnimator(null);
        return b;
    }

    static void margens(View raiz) {
        raiz.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(i.left, i.top, i.right, i.bottom);
            }
            return insets;
        });
    }
}
