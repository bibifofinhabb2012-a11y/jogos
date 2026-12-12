package br.dobi.app;

/** Uma conversa (chat) do Telegram: pessoa, grupo ou canal. */
final class Conversa {
    final long id;
    String nome;
    String ultima;      // resumo da última mensagem, para ler na lista
    int naoLidas;       // quantas não lidas
    boolean grupo;

    Conversa(long id, String nome) {
        this.id = id;
        this.nome = nome;
        this.ultima = "";
    }

    /** Texto que o leitor de tela fala na lista de conversas. */
    String paraLeitor() {
        StringBuilder b = new StringBuilder(nome);
        if (naoLidas > 0) {
            b.append(", ").append(naoLidas).append(naoLidas == 1 ? " não lida" : " não lidas");
        }
        if (ultima != null && !ultima.isEmpty()) {
            b.append(". ").append(ultima);
        }
        return b.toString();
    }
}
