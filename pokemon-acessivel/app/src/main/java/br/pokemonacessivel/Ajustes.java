package br.pokemonacessivel;

import android.content.Context;
import android.content.SharedPreferences;

/** O que a pessoa escolheu. Vale para todos os jogos. */
final class Ajustes {
    boolean propria, joystick, vozDoApp, comSom, batalha, vibrar, classico, grandes, contraste, deitado;
    int passos;
    float velocidadeVoz, tomVoz;
    String motorVoz, vozNome;
    final SharedPreferences p;

    Ajustes(Context c) {
        p = c.getSharedPreferences("jogo", 0);
        propria = p.getBoolean("propria", true);
        joystick = p.getBoolean("joystick", false);
        tomVoz = p.getFloat("tomVoz", 1f);
        vozNome = p.getString("vozNome", null);
        vozDoApp = p.getBoolean("vozDoApp", false);
        comSom = p.getBoolean("comSom", true);
        batalha = p.getBoolean("batalha", true);
        vibrar = p.getBoolean("vibrar", true);
        classico = p.getBoolean("classico", false);
        grandes = p.getBoolean("grandes", false);
        contraste = p.getBoolean("contraste", false);
        deitado = p.getBoolean("deitado", false);
        passos = p.getInt("passos", 1);
        velocidadeVoz = p.getFloat("velocidadeVoz", 1.3f);
        motorVoz = p.getString("motorVoz", null);
    }

    void guardar() {
        p.edit().putBoolean("vozDoApp", vozDoApp).putBoolean("comSom", comSom).putBoolean("batalha", batalha)
                .putBoolean("vibrar", vibrar).putBoolean("classico", classico).putBoolean("grandes", grandes)
                .putBoolean("contraste", contraste).putBoolean("deitado", deitado).putInt("passos", passos)
                .putFloat("velocidadeVoz", velocidadeVoz).putString("motorVoz", motorVoz)
                .putString("vozNome", vozNome).putFloat("tomVoz", tomVoz).putBoolean("propria", propria)
                .putBoolean("joystick", joystick).apply();
    }
}
