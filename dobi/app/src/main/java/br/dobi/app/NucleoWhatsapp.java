package br.dobi.app;

import android.content.Context;

import java.util.ArrayList;

/**
 * Núcleo do WhatsApp (fase 2). AVISO HONESTO:
 *
 * O WhatsApp NÃO tem API oficial para conta pessoal. A única forma é uma biblioteca NÃO OFICIAL
 * (whatsmeow/Baileys), que FERE OS TERMOS do WhatsApp e PODE DERRUBAR O NÚMERO. Além disso,
 * nenhuma dessas bibliotecas roda nativa no Android: o caminho é um "bot" num runtime (Node),
 * como já faz o app Atendente da nossa leva. Então, quando for a hora:
 *   - reaproveitar o bot do Atendente (atendente/bot, Baileys) rodando dentro do Dobi, ou
 *   - o Dobi conversar com o Atendente por uma porta local (como o Lançador faz por /api/lancador).
 * Precisa também do WhatsApp oficial instalado para registrar o aparelho (link de aparelho).
 *
 * Por ora NÃO HÁ módulo do WhatsApp no app: este núcleo informa SEM_BIBLIOTECA, e o Dobi avisa
 * na tela (com o risco) e oferece a demonstração ou o Telegram. A classe existe para o WhatsApp
 * já estar na arquitetura (escolha de mensageiro) e para o plano ficar registrado.
 */
final class NucleoWhatsapp implements Nucleo {
    private Estado estado = Estado.SEM_BIBLIOTECA;

    NucleoWhatsapp() {
        // Quando houver um módulo (ex.: br.dobi.app.BotWhatsapp), detectar aqui e ligar o fluxo real.
        try {
            Class.forName("br.dobi.app.BotWhatsapp");
            estado = Estado.INICIANDO;
        } catch (Throwable e) {
            estado = Estado.SEM_BIBLIOTECA;
        }
    }

    @Override public String nome() { return "WhatsApp"; }
    @Override public Estado estado() { return estado; }

    @Override public void iniciar(Context c, Retorno r) {
        r.estado(Estado.SEM_BIBLIOTECA, "O WhatsApp ainda não está pronto no Dobi (fase 2).");
    }

    @Override public void telefone(String numero) {}
    @Override public void codigo(String codigo) {}
    @Override public void senha(String senha) {}
    @Override public void pedirConversas() {}
    @Override public void pedirMensagens(long conversaId) {}
    @Override public void enviarTexto(long conversaId, String texto) {}
    @Override public void encerrar() {}
}
