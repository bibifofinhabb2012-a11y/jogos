package br.cenafalada.app;

import android.graphics.Color;
import android.view.Gravity;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;

import androidx.camera.view.PreviewView;

/**
 * A imagem que fica embaixo da página: câmera antes de gravar, vídeo do clipe, prévia do projeto e live.
 * A página (WebView transparente por cima) diz onde fica o quadro e qual imagem mostrar; os controles e o
 * desenho do guia ficam na página. Para o leitor de tela este quadro não existe: só a página fala.
 */
final class Palco {
    final FrameLayout raiz, caixa;
    final PreviewView camera;
    final TextureView video, live;
    final SurfaceView projeto;
    private String qual = "";
    private int videoW, videoH, projetoW, projetoH, liveW, liveH;

    Palco(MainActivity tela) {
        raiz = new FrameLayout(tela);
        raiz.setBackgroundColor(Color.parseColor("#10131c"));
        caixa = new FrameLayout(tela);
        caixa.setBackgroundColor(Color.BLACK);
        caixa.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        camera = new PreviewView(tela);
        camera.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE); // TextureView: fica embaixo da página
        camera.setScaleType(PreviewView.ScaleType.FIT_CENTER);
        video = new TextureView(tela);
        live = new TextureView(tela);
        projeto = new SurfaceView(tela);
        caixa.addView(camera, cheio());
        caixa.addView(video, centro());
        caixa.addView(live, centro());
        caixa.addView(projeto, centro());
        raiz.addView(caixa, new FrameLayout.LayoutParams(1, 1));
        esconderTodos();
    }

    private static FrameLayout.LayoutParams cheio() { return new FrameLayout.LayoutParams(-1, -1); }

    private static FrameLayout.LayoutParams centro() { return new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER); }

    private void esconderTodos() {
        // a câmera nunca sai da tela de vez: a prévia da CameraX espera a superfície dela, e sem ela a câmera não liga
        camera.setAlpha(0f);
        video.setVisibility(View.INVISIBLE);
        live.setVisibility(View.INVISIBLE);
        projeto.setVisibility(View.GONE);
    }

    /** qual: camera, video, projeto, live ou vazio (nada). Posição e tamanho em pixels da tela. */
    void mostrar(String q, int x, int y, int w, int h) {
        qual = q == null ? "" : q;
        if (qual.isEmpty() || w < 2 || h < 2) {
            // escondido = um ponto embaixo da página (que nessa hora tem fundo opaco), para a câmera seguir viva
            qual = "";
            caixa.setLayoutParams(new FrameLayout.LayoutParams(1, 1));
            esconderTodos();
            camera.setAlpha(1f);
            return;
        }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, h);
        lp.leftMargin = x; lp.topMargin = y;
        caixa.setLayoutParams(lp);
        esconderTodos();
        switch (qual) {
            case "camera": camera.setAlpha(1f); break;
            case "video": video.setVisibility(View.VISIBLE); encaixar(video, videoW, videoH, w, h); break;
            case "live": live.setVisibility(View.VISIBLE); encaixar(live, liveW, liveH, w, h); break;
            case "projeto": projeto.setVisibility(View.VISIBLE); encaixar(projeto, projetoW, projetoH, w, h); break;
            default: break;
        }
    }

    String qual() { return qual; }

    void corDeFundo(int cor) { raiz.setBackgroundColor(cor); }

    void tamanhoVideo(int w, int h) { videoW = w; videoH = h; reencaixar(); }

    void tamanhoProjeto(int w, int h) { projetoW = w; projetoH = h; reencaixar(); }

    void tamanhoLive(int w, int h) { liveW = w; liveH = h; reencaixar(); }

    private void reencaixar() {
        ViewGroupSize s = new ViewGroupSize(caixa);
        if ("video".equals(qual)) encaixar(video, videoW, videoH, s.w, s.h);
        else if ("live".equals(qual)) encaixar(live, liveW, liveH, s.w, s.h);
        else if ("projeto".equals(qual)) encaixar(projeto, projetoW, projetoH, s.w, s.h);
    }

    /** Imagem inteira dentro do quadro, sem esticar (sobra preta dos lados ou em cima e embaixo). */
    private static void encaixar(View v, int iw, int ih, int cw, int ch) {
        FrameLayout.LayoutParams lp;
        if (iw <= 0 || ih <= 0 || cw <= 0 || ch <= 0) lp = centro();
        else {
            float esc = Math.min((float) cw / iw, (float) ch / ih);
            lp = new FrameLayout.LayoutParams(Math.max(2, Math.round(iw * esc)), Math.max(2, Math.round(ih * esc)), Gravity.CENTER);
        }
        v.setLayoutParams(lp);
    }

    private static final class ViewGroupSize {
        final int w, h;
        ViewGroupSize(View v) {
            android.view.ViewGroup.LayoutParams lp = v.getLayoutParams();
            w = lp != null && lp.width > 0 ? lp.width : v.getWidth();
            h = lp != null && lp.height > 0 ? lp.height : v.getHeight();
        }
    }
}
