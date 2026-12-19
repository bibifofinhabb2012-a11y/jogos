package br.brinca.app;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/** Registro curto do que aconteceu, para o relatório de erro (sem ler terminal): vai para a área de transferência. */
class Reg {
    private static final ArrayDeque<String> linhas = new ArrayDeque<>();
    private static final Set<String> bloqueados = new LinkedHashSet<>();
    private static final SimpleDateFormat hora = new SimpleDateFormat("HH:mm:ss", Locale.US);

    static synchronized void a(String t) {
        if (linhas.size() >= 80) linhas.removeFirst();
        linhas.addLast(hora.format(new Date()) + " " + t);
    }
    static synchronized void bloqueou(String host) {
        if (host != null && bloqueados.size() < 40 && bloqueados.add(host)) a("bloqueado: " + host);
    }
    static synchronized String relatorio(String versao) {
        StringBuilder s = new StringBuilder("Relatório do Brinca " + versao + "\nAparelho: " + android.os.Build.MODEL + ", Android " + android.os.Build.VERSION.RELEASE + "\n\n");
        for (String l : linhas) s.append(l).append('\n');
        if (!bloqueados.isEmpty()) s.append("\nEndereços bloqueados (anúncios e rastreio): ").append(bloqueados).append('\n');
        return s.toString();
    }
}
