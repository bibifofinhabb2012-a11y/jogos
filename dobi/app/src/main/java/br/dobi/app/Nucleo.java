package br.dobi.app;

import android.content.Context;

import java.util.List;

/**
 * O "motor" de um mensageiro (Telegram agora; WhatsApp na fase 2).
 * O resto do app (telas, avisos, Ágata) só conhece esta interface, nunca a biblioteca por baixo.
 * Assim o núcleo real do TDLib entra depois sem mexer na interface nem nas telas.
 *
 * Núcleos:
 * - NucleoDemo: funciona sem internet, só para experimentar as telas e o TalkBack. (existe agora)
 * - NucleoTdlib: conta pessoal de verdade pela biblioteca oficial TDLib. (fase 1, a escrever)
 * - NucleoWhatsapp: fase 2, por biblioteca não oficial, com aviso de risco. (bem depois)
 */
interface Nucleo {

    /** Estados de conexão/entrada, iguais aos do TDLib para o Telegram. */
    enum Estado {
        SEM_BIBLIOTECA,  // o núcleo real ainda não está no app (só o demo)
        INICIANDO,
        ESPERA_TELEFONE,
        ESPERA_CODIGO,
        ESPERA_SENHA,    // verificação em duas etapas
        PAREAR,          // WhatsApp: o detalhe traz um código para digitar no WhatsApp oficial
        PRONTO,
        ERRO
    }

    /** Avisos que o núcleo manda de volta ao app (sempre na thread principal). */
    interface Retorno {
        void estado(Estado e, String detalhe);
        void conversas(List<Conversa> lista);
        void mensagens(long conversaId, List<Mensagem> lista);
        void mensagemNova(Conversa c, Mensagem m);
    }

    String nome();                         // "Telegram (demonstração)" etc., para mostrar na tela
    void iniciar(Context c, Retorno r);
    void telefone(String numero);
    void codigo(String codigo);
    void senha(String senha);
    void pedirConversas();
    void pedirMensagens(long conversaId);
    void enviarTexto(long conversaId, String texto);
    Estado estado();
    void encerrar();
}
