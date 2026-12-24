package br.pokemonacessivel;

import android.content.Context;
import android.view.MotionEvent;
import android.widget.TextView;

/** Tela de gestos: um dedo joga, dois dedos usam o leitor, três abrem o resto. */
final class Gestos extends TextView {
    interface Acoes {
        void segurar(int bit);      // 0 solta
        void andar(int bit);        // arrastada rápida
        void tecla(int bit);        // toque
        void leitor(String comando);
        void menu();
        boolean talkback();
        void detectou(String gesto);
    }

    private static final String[] NOMES = {"cima", "baixo", "esquerda", "direita"};

    private final Acoes acoes;
    private final float limite;
    private float x0, y0, x, y;
    private long inicio;
    private int dedos, direcao;
    private boolean moveu, usado;
    private float hx, hy;
    private int hdirecao;
    private final Runnable segurouParado = () -> {
        if (moveu) return;
        usado = true;
        if (dedos == 1) acoes().tecla(JogoActivity.START);
        else if (dedos == 2) acoes().leitor("ir");
    };

    Gestos(Context c, Acoes acoes) {
        super(c);
        this.acoes = acoes;
        limite = 40 * c.getResources().getDisplayMetrics().density;
        setText("Tela de gestos.\nUm dedo: arraste para andar, toque para A, segure para Start.\n"
                + "Dois dedos: toque para B. Arraste para os lados: item anterior ou próximo. "
                + "Para cima: item atual. Para baixo: caminho. Segure: ir até lá.\n"
                + "Três dedos: toque abre o menu; arraste para cima lê o texto; para o lado diz onde você está.");
        setTextColor(0xffffffff);
        setTextSize(17);
        setGravity(android.view.Gravity.CENTER);
        setPadding(32, 32, 32, 32);
        setFocusable(true);
    }

    private Acoes acoes() {
        return acoes;
    }

    /** Com o TalkBack, arrastar um dedo devagar chega aqui como exploração por toque. */
    @Override
    public boolean onHoverEvent(MotionEvent e) {
        super.onHoverEvent(e); // mantém o foco do TalkBack
        if (!acoes.talkback()) return true;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_HOVER_ENTER:
                hx = e.getX();
                hy = e.getY();
                hdirecao = 0;
                break;
            case MotionEvent.ACTION_HOVER_MOVE:
                if (Math.hypot(e.getX() - hx, e.getY() - hy) < limite) break;
                int d = direcao(e.getX() - hx, e.getY() - hy);
                if (d != hdirecao) {
                    hdirecao = d;
                    acoes.detectou("um dedo, " + nome(d));
                    acoes.segurar(d);
                }
                break;
            case MotionEvent.ACTION_HOVER_EXIT:
                if (hdirecao != 0) acoes.segurar(0);
                hdirecao = 0;
                break;
            default:
                break;
        }
        return true;
    }

    private static String nome(int d) {
        return NOMES[d == JogoActivity.CIMA ? 0 : d == JogoActivity.BAIXO ? 1 : d == JogoActivity.ESQUERDA ? 2 : 3];
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                x0 = x = e.getX();
                y0 = y = e.getY();
                inicio = e.getEventTime();
                dedos = 1;
                direcao = 0;
                moveu = usado = false;
                if (!acoes.talkback()) postDelayed(segurouParado, 600);
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                dedos = Math.max(dedos, e.getPointerCount());
                if (direcao != 0) {
                    direcao = 0;
                    acoes.segurar(0);
                }
                break;
            case MotionEvent.ACTION_MOVE:
                if (e.getPointerId(0) != 0) break; // o primeiro dedo já saiu
                x = e.getX(0);
                y = e.getY(0);
                if (Math.hypot(x - x0, y - y0) < limite) break;
                moveu = true;
                removeCallbacks(segurouParado);
                // uma arrastada que continua encostada anda enquanto durar
                if (!acoes.talkback() && dedos == 1 && !usado && e.getEventTime() - inicio > 250) {
                    int d = direcao(x - x0, y - y0);
                    if (d != direcao) {
                        direcao = d;
                        acoes.segurar(d);
                    }
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(segurouParado);
                if (direcao != 0) {
                    direcao = 0;
                    acoes.segurar(0);
                } else if (!usado && e.getActionMasked() == MotionEvent.ACTION_UP) {
                    soltar(x - x0, y - y0);
                }
                break;
            default:
                break;
        }
        return true;
    }

    private static int direcao(float dx, float dy) {
        if (Math.abs(dx) > Math.abs(dy)) return dx > 0 ? JogoActivity.DIREITA : JogoActivity.ESQUERDA;
        return dy > 0 ? JogoActivity.BAIXO : JogoActivity.CIMA;
    }

    private void soltar(float dx, float dy) {
        boolean lado = Math.abs(dx) > Math.abs(dy);
        // com o TalkBack, o arrasto de dois dedos é entregue ao app como se fosse um só
        if (acoes.talkback() && dedos == 1 && moveu) {
            acoes.detectou("dois dedos, " + nome(direcao(dx, dy)));
            dedos = 2;
        }
        if (dedos == 1) {
            if (moveu) acoes.andar(direcao(dx, dy));
            else acoes.tecla(JogoActivity.A);
        } else if (dedos == 2) {
            if (!moveu) acoes.tecla(JogoActivity.B);
            else if (lado) acoes.leitor(dx > 0 ? "L" : "J");
            else acoes.leitor(dy < 0 ? "K" : "P");
        } else {
            if (!moveu) acoes.menu();
            else if (lado) acoes.leitor("M");
            else if (dy < 0) acoes.leitor("T");
        }
    }
}
