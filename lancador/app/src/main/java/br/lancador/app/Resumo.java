package br.lancador.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.StatusBarNotification;
import android.text.format.DateUtils;
import android.widget.Button;

import java.util.List;

/**
 * Resumo do que chegou (2.2): saiu de dentro do O que chegou e virou coisa própria. Aparece numa janela (ação do título
 * "Resumo do que chegou", com Atualizar e Fechar), num widget da tela inicial (com o botão Atualizar o resumo e, se a
 * pessoa quiser, atualização sozinha a cada 30 minutos, 1 hora ou 3 horas), na tela Agora e pedindo à assistente
 * ("me resume as notificações"). Tudo usa o mesmo resumo guardado nas preferências "resumo".
 */
final class Resumo {
    private Resumo() {}

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("resumo", Context.MODE_PRIVATE); }

    static final int[] INTERVALOS = {0, 30, 60, 180};
    static final String[] NOMES_INTERVALO = {"Não: só quando eu pedir", "A cada 30 minutos", "A cada hora", "A cada 3 horas"};
    static int intervalo(Context c) { return prefs(c).getInt("intervalo", 0); }
    static int indiceIntervalo(Context c) {
        int v = intervalo(c);
        for (int k = 0; k < INTERVALOS.length; k++) if (INTERVALOS[k] == v) return k;
        return 0;
    }

    static String guardado(Context c) { return prefs(c).getString("texto", ""); }
    static long quando(Context c) { return prefs(c).getLong("em", 0); }
    static void guardar(Context c, String t) { prefs(c).edit().putString("texto", t).putLong("em", System.currentTimeMillis()).apply(); }

    /** Já passou o intervalo escolhido (e ele não é "só quando eu pedir")? */
    static boolean velho(Context c) {
        int m = intervalo(c);
        return m > 0 && System.currentTimeMillis() - quando(c) > m * 60000L;
    }

    /** "há 12 minutos", "agora há pouco"… */
    static String idade(Context c) {
        long q = quando(c);
        if (q == 0) return "";
        if (System.currentTimeMillis() - q < 60000) return "agora há pouco";
        return DateUtils.getRelativeTimeSpanString(q, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString();
    }

    /**
     * 2.2: o widget só avisa, numa linha curta ("Ágata: 6 mensagens, 2 importantes"), para o leitor de tela não ler
     * o resumo inteiro a cada passada pela tela inicial. O resumo completo abre ao tocar, pelo gesto ou pedindo.
     */
    static String textoWidget(Context c) {
        String n = Persona.nome(c);
        if (fazendo) return n + ": resumindo…";
        if (!Avisos.permitido(c)) return n + ": falta o acesso às notificações";
        List<StatusBarNotification> l = Avisos.lista();
        if (l.isEmpty()) return n + ": nada novo";
        int imp = 0;
        for (StatusBarNotification s : l) {
            CharSequence t = s.getNotification().extras.getCharSequence(android.app.Notification.EXTRA_TITLE);
            if (t != null && Anuncios.eImportante(c, t.toString())) imp++;
        }
        return n + ": " + (l.size() == 1 ? "1 notificação" : l.size() + " notificações") + (imp == 0 ? "" : imp == 1 ? ", 1 importante" : ", " + imp + " importantes");
    }

    /** 2.2: o gesto de acessibilidade fala o resumo, sem sair do app em que a pessoa está. */
    static void falar(Context c) {
        Sons.tocar(c, "resumo");
        String t = guardado(c);
        if (!t.isEmpty() && System.currentTimeMillis() - quando(c) < 10 * 60000L) { Voz.dizer(c, t, true); return; }
        if (!IA.temTexto(c) || !Avisos.permitido(c)) {
            Voz.dizer(c, !IA.temTexto(c) ? "Falta a chave da IA, em " + IA.CAMINHO_CHAVES + "." : "Falta o acesso às notificações.", true);
            return;
        }
        Fala.falar(c, "Resumindo.", true);
        atualizar(c, (r, ok) -> Voz.dizer(c, r, true));
    }

    static volatile boolean fazendo = false;

    /** Faz o resumo agora (fora da linha principal). */
    static String fazer(Context c) throws Exception {
        if (!Avisos.permitido(c)) throw new Exception("falta o Acesso a notificações, em Configurações, Notificações.");
        if (!IA.temTexto(c)) throw new Exception("falta a chave da IA, em " + IA.CAMINHO_CHAVES + ".");
        List<StatusBarNotification> l = Avisos.lista();
        String r = l.isEmpty() ? "Nada chegou." : ModoIA.resumir(c, l);
        guardar(c, r);
        return r;
    }

    interface Fim { void pronto(String texto, boolean deuCerto); }

    /** Atualiza fora da linha principal e chama fim na linha principal. Se já estiver resumindo, não faz de novo. */
    static void atualizar(Context c, Fim fim) {
        if (fazendo) return;
        fazendo = true;
        Context app = c.getApplicationContext();
        Handler h = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            String r;
            boolean ok = true;
            try { r = fazer(app); } catch (Exception e) { r = "Não deu para resumir: " + e.getMessage(); ok = false; }
            fazendo = false;
            String fr = r;
            boolean fok = ok;
            if (fim != null) h.post(() -> fim.pronto(fr, fok));
        }).start();
    }

    /** A janela do resumo, com Atualizar e Fechar. Se o guardado tiver mais de 10 minutos (ou não houver), já atualiza. */
    static void mostrar(Activity a, Runnable depois) {
        String t = guardado(a);
        boolean fresco = !t.isEmpty() && System.currentTimeMillis() - quando(a) < 10 * 60000L;
        AlertDialog d = new AlertDialog.Builder(a).setTitle("Resumo do que chegou")
                .setMessage(fresco ? t + "\n\n(" + idade(a) + ")" : "Resumindo…")
                .setPositiveButton("Fechar", null)
                .setNeutralButton("Atualizar", null)
                .create();
        Runnable[] fazerAgora = new Runnable[1];
        fazerAgora[0] = () -> {
            d.setMessage("Resumindo…");
            d.getWindow().getDecorView().announceForAccessibility(Persona.nome(a) + " está resumindo.");
            atualizar(a, (r, ok) -> {
                if (!d.isShowing()) return;
                d.setMessage(r + (ok ? "\n\n(" + idade(a) + ")" : ""));
                d.getWindow().getDecorView().announceForAccessibility(r);
                if (depois != null) depois.run();
            });
        };
        d.setOnShowListener(x -> {
            Button b = d.getButton(AlertDialog.BUTTON_NEUTRAL);
            if (b != null) {
                b.setContentDescription("Atualizar o resumo");
                b.setOnClickListener(v -> fazerAgora[0].run());
            }
            if (!fresco) fazerAgora[0].run();
        });
        d.show();
    }
}
