package br.aventuras.app;

import android.content.Context;
import android.content.SharedPreferences;

/** Todos os ajustes. O modo clássico desliga de uma vez tudo o que não é texto, sem apagar as escolhas. */
final class Ajustes {
    static final String VOZ = "voz", ACOES = "acoes", BOTAO_ACOES = "botaoAcoes", BUSSOLA = "bussola", VIBRAR = "vibrar",
            INCLINAR = "inclinar", SACUDIR = "sacudir", FONE = "fone", LADO = "lado", EFEITOS = "efeitos", AMBIENTE = "ambiente",
            FACIL = "facil", LER = "ler", DESENHO = "desenho";

    private Ajustes() {
    }

    static SharedPreferences de(Context c) {
        return c.getSharedPreferences("ajustes", Context.MODE_PRIVATE);
    }

    static boolean padrao(String nome) {
        return !nome.equals(LADO) && !nome.equals(FACIL) && !nome.equals(LER);
    }

    /** O que a pessoa escolheu. */
    static boolean escolhido(Context c, String nome) {
        return de(c).getBoolean(nome, padrao(nome));
    }

    static boolean classico(Context c) {
        return de(c).getBoolean("classico", false);
    }

    /** O que vale agora. */
    static boolean liga(Context c, String nome) {
        if (classico(c) && !nome.equals(LER)) return false;
        return escolhido(c, nome);
    }

    static void muda(Context c, String nome, boolean v) {
        de(c).edit().putBoolean(nome, v).apply();
    }

    static int numero(Context c, String nome) {
        return de(c).getInt(nome, nome.equals("volumeEfeitos") ? 7 : nome.equals("volumeAmbiente") ? 4 : nome.equals("letra") ? 1 : 0);
    }

    static void numero(Context c, String nome, int v) {
        de(c).edit().putInt(nome, v).apply();
    }
}
