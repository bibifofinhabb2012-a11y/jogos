package br.pokemonacessivel;

/** Reconhece os gestos a partir do centro dos dedos. Sem nada do Android, para testar no computador. */
final class Gestos {
    static final int CIMA = 0, BAIXO = 1, ESQUERDA = 2, DIREITA = 3;
    static final long RAPIDO = 220, DUPLO = 280, LONGO = 600;

    interface Ouvinte {
        void toque(int dedos, float x, float y);
        void duplo(int dedos);
        void deslizou(int dedos, int direcao);
        void segurou(int dedos, float x, float y);
        /** Dedo andando há mais que um peteleco. direcao em relação ao ponto onde encostou. */
        void arrastando(int dedos, float x, float y, int direcao);
        void soltou();
    }

    private final Ouvinte ouvinte;
    private final float folga;
    private boolean encostado, moveu, arrasto, feito;
    private int dedos;
    private float x0, y0, x, y;
    private long inicio;
    private int esperaDedos;
    private float esperaX, esperaY;
    private long esperaAte = -1; // toque simples aguardando o segundo

    Gestos(Ouvinte ouvinte, float folga) {
        this.ouvinte = ouvinte;
        this.folga = folga;
    }

    /** Encostou um dedo; quantos estão na tela agora e o centro deles. */
    void desce(int quantos, float cx, float cy, long t) {
        if (quantos == 1) {
            relogio(t);
            encostado = true;
            moveu = arrasto = feito = false;
            dedos = 1;
            inicio = t;
        }
        if (quantos >= dedos) { // o centro muda quando chega outro dedo: recomeça dali
            dedos = quantos;
            x0 = x = cx;
            y0 = y = cy;
            moveu = false;
        }
    }

    void move(int quantos, float cx, float cy, long t) {
        if (!encostado || feito || quantos != dedos) return; // dedos saindo não contam
        x = cx;
        y = cy;
        if (!moveu && Math.hypot(x - x0, y - y0) > folga) moveu = true;
        if (moveu && t - inicio >= RAPIDO) arrastar();
    }

    private void arrastar() {
        arrasto = true;
        ouvinte.arrastando(dedos, x, y, direcao());
    }

    private int direcao() {
        float dx = x - x0, dy = y - y0;
        if (Math.abs(dx) > Math.abs(dy)) return dx < 0 ? ESQUERDA : DIREITA;
        return dy < 0 ? CIMA : BAIXO;
    }

    void sobe(long t) {
        if (!encostado) return;
        encostado = false;
        if (feito) return;
        if (arrasto) {
            ouvinte.soltou();
        } else if (moveu) {
            soltarEspera();
            ouvinte.deslizou(dedos, direcao());
        } else if (dedos >= 3) {
            soltarEspera();
            ouvinte.toque(dedos, x0, y0);
        } else if (esperaAte >= 0 && esperaDedos == dedos) {
            esperaAte = -1;
            ouvinte.duplo(dedos);
        } else {
            soltarEspera();
            esperaDedos = dedos;
            esperaX = x0;
            esperaY = y0;
            esperaAte = t + DUPLO;
        }
    }

    void cancela() {
        if (encostado && arrasto) ouvinte.soltou();
        encostado = false;
    }

    private void soltarEspera() {
        if (esperaAte < 0) return;
        esperaAte = -1;
        ouvinte.toque(esperaDedos, esperaX, esperaY);
    }

    /** Chamar quando chegar a hora de {@link #alarme}. */
    void relogio(long t) {
        if (encostado && !feito) {
            if (!moveu && t - inicio >= LONGO) {
                feito = true;
                soltarEspera();
                ouvinte.segurou(dedos, x0, y0);
            } else if (moveu && !arrasto && t - inicio >= RAPIDO) {
                arrastar();
            }
        }
        if (!encostado && esperaAte >= 0 && t >= esperaAte) soltarEspera();
    }

    /** Próxima hora em que o relógio precisa rodar, ou -1. */
    long alarme() {
        if (encostado && !feito && !arrasto) return inicio + (moveu ? RAPIDO : LONGO);
        return encostado ? -1 : esperaAte;
    }
}
