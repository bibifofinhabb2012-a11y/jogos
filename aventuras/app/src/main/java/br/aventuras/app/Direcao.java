package br.aventuras.app;

import android.content.Context;
import android.os.VibrationEffect;
import android.os.Vibrator;

/** As direções da bússola: nome, comando, lado do som e desenho da vibração. */
enum Direcao {
    NOROESTE("Noroeste", -0.7f, "CLL"), NORTE("Norte", 0, "C"), NORDESTE("Nordeste", 0.7f, "CL"),
    OESTE("Oeste", -1, "LL"), LESTE("Leste", 1, "L"),
    SUDOESTE("Sudoeste", -0.7f, "CCLL"), SUL("Sul", 0, "CC"), SUDESTE("Sudeste", 0.7f, "CCL"),
    CIMA("Cima", 0, "123"), BAIXO("Baixo", 0, "321");

    final String nome;
    final float lado;
    private final String desenho;

    Direcao(String nome, float lado, String desenho) {
        this.nome = nome;
        this.lado = lado;
        this.desenho = desenho;
    }

    String comando() {
        return nome.toLowerCase(java.util.Locale.ROOT);
    }

    boolean diagonal() {
        return this == NOROESTE || this == NORDESTE || this == SUDOESTE || this == SUDESTE;
    }

    /** A direção de um comando digitado ou falado, para o som sair do lado certo; nulo se não for direção. */
    static Direcao doComando(String c) {
        String s = br.aventuras.app.motor.Jogo.simples(c).replaceFirst("^(ir|vai|andar) (para )?(o |a )?", "");
        switch (s) {
            case "n": return NORTE;
            case "s": return SUL;
            case "l": case "e": return LESTE;
            case "o": case "w": return OESTE;
            case "ne": return NORDESTE;
            case "no": case "nw": return NOROESTE;
            case "se": return SUDESTE;
            case "so": case "sw": return SUDOESTE;
            default:
                for (Direcao d : values()) if (d.comando().equals(s)) return d;
                return null;
        }
    }

    /** C = curta, L = longa; cima fica mais forte, baixo fica mais fraco. */
    void vibra(Context c) {
        Vibrator v = c.getSystemService(Vibrator.class);
        if (v == null || !v.hasVibrator() || !Ajustes.liga(c, Ajustes.VIBRAR)) return;
        long[] t = new long[desenho.length() * 2];
        int[] f = new int[t.length];
        for (int i = 0; i < desenho.length(); i++) {
            char x = desenho.charAt(i);
            t[2 * i] = i == 0 ? 0 : 90;
            t[2 * i + 1] = x == 'L' ? 190 : x == 'C' ? 45 : 60;
            f[2 * i + 1] = x >= '1' && x <= '3' ? 60 + (x - '1') * 95 : 200;
        }
        v.vibrate(VibrationEffect.createWaveform(t, f, -1));
    }
}
