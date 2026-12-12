package br.dobi.app;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Uma mensagem dentro de uma conversa. */
final class Mensagem {
    final long id;
    final boolean minha;     // true: eu mandei
    String autor;            // quem mandou (em grupo)
    String texto;            // texto, ou descrição do que é (ex.: "nota de voz, 12 s")
    long quando;             // ms
    boolean apagada;         // guardada mesmo depois de apagada (anti-apagar), para ela ainda ouvir

    Mensagem(long id, boolean minha, String texto) {
        this.id = id;
        this.minha = minha;
        this.texto = texto;
        this.quando = System.currentTimeMillis();
    }

    /** Texto que o leitor de tela fala na conversa. */
    String paraLeitor() {
        StringBuilder b = new StringBuilder();
        b.append(minha ? "Você" : (autor != null && !autor.isEmpty() ? autor : "Contato"));
        b.append(": ").append(texto);
        if (apagada) b.append(". (mensagem apagada, guardada)");
        b.append(". ").append(hora());
        return b.toString();
    }

    String hora() {
        return new SimpleDateFormat("HH:mm", new Locale("pt", "BR")).format(new Date(quando));
    }
}
