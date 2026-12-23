package br.aventuras.app.motor;

/** Sorteio com semente guardada no jogo salvo: abrir de novo não muda a sorte. */
final class Sorteio {
    long estado = 1;

    void semente(long s) {
        estado = s == 0 ? 0x9E3779B97F4A7C15L : s;
        for (int i = 0; i < 8; i++) ate(2);
    }

    /** De 0 até n-1. */
    int ate(int n) {
        estado ^= estado << 13;
        estado ^= estado >>> 7;
        estado ^= estado << 17;
        return (int) ((estado >>> 1) % n);
    }

    boolean porCento(int x) {
        return ate(100) < x;
    }
}
