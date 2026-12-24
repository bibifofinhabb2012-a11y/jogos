package br.argus.app;

/** Um elemento da tela, já como o leitor de tela o apresenta. Sem classes do Android, para poder ser testado no PC. */
final class Item {
    String tipo = "texto", texto = "", estado = "", id = "";
    boolean clicavel, acionavel, imagem, editavel, senha, semDica, link;
    /** Encostado na borda de uma lista que rola: o tamanho medido pode ser só o pedaço visível. */
    boolean cortadoAltura, cortadoLargura;
    float largura, altura;

    String lido() {
        String t = texto.isEmpty() ? "(sem rótulo)" : texto;
        return estado.isEmpty() ? t : t + ", " + estado;
    }

    /** Linha do relatório: texto, papel e estado. */
    String linha() {
        String t = texto.isEmpty() ? "(sem rótulo)" : texto;
        if (!tipo.equals("texto")) t += ", " + tipo;
        return estado.isEmpty() ? t : t + ", " + estado;
    }

    String nomeParaProblema() {
        String t = texto.isEmpty() ? tipo + " sem rótulo" : "\"" + Analise.curto(texto, 80) + "\", " + tipo;
        return id.isEmpty() ? t : t + ", id " + id;
    }
}
