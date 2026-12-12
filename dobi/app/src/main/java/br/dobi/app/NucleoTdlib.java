package br.dobi.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Núcleo de verdade do Telegram, pela biblioteca oficial TDLib (org.drinkless.tdlib).
 *
 * É escrito por REFLEXÃO, de propósito: assim compila e roda mesmo sem a biblioteca no app
 * (sem a classe org.drinkless.tdlib.Client, o construtor marca SEM_BIBLIOTECA e o app cai na demonstração).
 * Quando a libtdjni.so e as classes Java do TDLib entrarem no app (ver dobi/ANOTACOES.md, fase 1),
 * este núcleo passa a conversar com o Telegram de verdade, sem mexer no resto.
 *
 * ATENÇÃO: nunca rodou com a biblioteca de verdade — a forma das chamadas segue a API atual do TDLib
 * (1.8+), mas precisa ser conferida em aparelho. Conferir também as chaves (api_id, api_hash) em Config.
 */
final class NucleoTdlib implements Nucleo {
    private final Handler ui = new Handler(Looper.getMainLooper());

    private Class<?> classeClient;          // org.drinkless.tdlib.Client
    private Class<?> classeResultHandler;   // org.drinkless.tdlib.Client$ResultHandler
    private Object client;                   // instância do Client
    private Context ctx;
    private Retorno r;
    private Estado estado = Estado.SEM_BIBLIOTECA;

    private final Map<Long, Conversa> chats = new LinkedHashMap<>();
    /** Mensagens por conversa (ordem de chegada), para o histórico e para o anti-apagar. */
    private final Map<Long, List<Mensagem>> mensagensPorChat = new java.util.HashMap<>();

    NucleoTdlib() {
        try {
            classeClient = Class.forName("org.drinkless.tdlib.Client");
            classeResultHandler = Class.forName("org.drinkless.tdlib.Client$ResultHandler");
            estado = Estado.INICIANDO;   // a biblioteca existe
        } catch (Throwable e) {
            estado = Estado.SEM_BIBLIOTECA;
        }
    }

    @Override public String nome() { return "Telegram"; }
    @Override public Estado estado() { return estado; }

    @Override public void iniciar(Context c, Retorno retorno) {
        this.ctx = c.getApplicationContext();
        this.r = retorno;
        if (estado == Estado.SEM_BIBLIOTECA) { mudar(Estado.SEM_BIBLIOTECA, "A biblioteca do Telegram ainda não está no app."); return; }
        if (!Config.temChavesTelegram(ctx)) { mudar(Estado.ERRO, "Faltam as chaves do Telegram (api_id e api_hash)."); return; }
        try {
            Object handler = Proxy.newProxyInstance(classeResultHandler.getClassLoader(),
                    new Class[]{classeResultHandler}, (proxy, metodo, args) -> {
                        if ("onResult".equals(metodo.getName()) && args != null && args.length > 0) atualizacao(args[0]);
                        return null;
                    });
            // Client.create(ResultHandler, ExceptionHandler, ExceptionHandler)
            java.lang.reflect.Method create = classeClient.getMethod("create",
                    classeResultHandler, Class.forName("org.drinkless.tdlib.Client$ExceptionHandler"),
                    Class.forName("org.drinkless.tdlib.Client$ExceptionHandler"));
            client = create.invoke(null, handler, null, null);
            mudar(Estado.INICIANDO, "Ligando ao Telegram…");
        } catch (Throwable e) {
            mudar(Estado.ERRO, "Não consegui iniciar o Telegram: " + e.getMessage());
        }
    }

    // ---------------------------------------------------------------- updates

    private void atualizacao(Object o) {
        if (o == null) return;
        String tipo = o.getClass().getSimpleName();
        try {
            switch (tipo) {
                case "UpdateAuthorizationState":
                    autorizacao(campo(o, "authorizationState"));
                    break;
                case "UpdateNewChat": {
                    Object chat = campo(o, "chat");
                    guardarChat(chat);
                    avisarConversas();
                    break;
                }
                case "UpdateChatLastMessage": {
                    long id = (long) campo(o, "chatId");
                    Conversa c = chats.get(id);
                    Object m = campo(o, "lastMessage");
                    if (c != null && m != null) { c.ultima = resumo(m); avisarConversas(); }
                    break;
                }
                case "UpdateNewMessage": {
                    Object m = campo(o, "message");
                    long id = (long) campo(m, "chatId");
                    Conversa c = chats.get(id);
                    if (c == null) { c = new Conversa(id, "Conversa"); chats.put(id, c); }
                    Mensagem msg = paraMensagem(m);
                    guardarMensagem(id, msg);
                    c.ultima = msg.texto;
                    if (!msg.minha) c.naoLidas++;
                    final Conversa cc = c; final Mensagem mm = msg;
                    ui.post(() -> { if (r != null) r.mensagemNova(cc, mm); });
                    avisarConversas();
                    break;
                }
                case "UpdateDeleteMessages": {
                    // anti-apagar: não tiramos da lista; marcamos como apagada-guardada para ela ainda ouvir.
                    boolean permanente = (boolean) campo(o, "isPermanent");
                    boolean doCache = (boolean) campo(o, "fromCache");
                    if (!permanente || doCache) break;
                    long chatId = (long) campo(o, "chatId");
                    long[] ids = (long[]) campo(o, "messageIds");
                    List<Mensagem> lista = mensagensPorChat.get(chatId);
                    if (lista == null || ids == null) break;
                    boolean mudou = false;
                    synchronized (lista) {
                        for (long mid : ids) for (Mensagem x : lista) if (x.id == mid && !x.apagada) { x.apagada = true; mudou = true; }
                    }
                    if (mudou) avisarMensagens(chatId);
                    break;
                }
                default:
                    break;
            }
        } catch (Throwable e) {
            // um update estranho não pode derrubar tudo
        }
    }

    private void autorizacao(Object estadoAut) {
        if (estadoAut == null) return;
        String t = estadoAut.getClass().getSimpleName();
        switch (t) {
            case "AuthorizationStateWaitTdlibParameters":
                enviarParametros();
                break;
            case "AuthorizationStateWaitPhoneNumber":
                mudar(Estado.ESPERA_TELEFONE, "Digite o seu número com o código do país.");
                break;
            case "AuthorizationStateWaitCode":
                mudar(Estado.ESPERA_CODIGO, "Digite o código que o Telegram enviou.");
                break;
            case "AuthorizationStateWaitPassword":
                mudar(Estado.ESPERA_SENHA, "Digite a senha da verificação em duas etapas.");
                break;
            case "AuthorizationStateReady":
                mudar(Estado.PRONTO, "Conectado ao Telegram.");
                pedirConversas();
                break;
            case "AuthorizationStateLoggingOut":
            case "AuthorizationStateClosing":
                mudar(Estado.INICIANDO, "Saindo…");
                break;
            case "AuthorizationStateClosed":
                mudar(Estado.INICIANDO, "Desligado.");
                break;
            case "AuthorizationStateWaitOtherDeviceConfirmation":
                mudar(Estado.INICIANDO, "O Telegram pediu confirmar por outro aparelho. Entre uma vez pelo app oficial do Telegram e tente de novo.");
                break;
            case "AuthorizationStateWaitRegistration":
                mudar(Estado.INICIANDO, "Este número ainda não tem conta no Telegram. Crie a conta uma vez pelo app oficial e volte.");
                break;
            case "AuthorizationStateWaitEmailAddress":
            case "AuthorizationStateWaitEmailCode":
                mudar(Estado.INICIANDO, "A sua conta pede confirmação por e-mail. Entre uma vez pelo app oficial do Telegram e tente de novo.");
                break;
            default:
                // um passo que o Dobi ainda não trata: não derruba, só avisa
                mudar(Estado.INICIANDO, "Passo de login não tratado ainda: " + t + ".");
                break;
        }
    }

    private void enviarParametros() {
        try {
            Object p = tdapi("SetTdlibParameters");
            set(p, "databaseDirectory", ctx.getFilesDir().getAbsolutePath() + "/tdlib");
            set(p, "useFileDatabase", true);
            set(p, "useChatInfoDatabase", true);
            set(p, "useMessageDatabase", true);
            set(p, "useSecretChats", false);
            set(p, "apiId", Config.apiId(ctx));
            set(p, "apiHash", Config.apiHash(ctx));
            set(p, "systemLanguageCode", "pt");
            set(p, "deviceModel", android.os.Build.MODEL == null ? "Android" : android.os.Build.MODEL);
            set(p, "systemVersion", "Android " + android.os.Build.VERSION.RELEASE);
            set(p, "applicationVersion", "Dobi 0.5");
            enviar(p);
        } catch (Throwable e) { mudar(Estado.ERRO, "Parâmetros: " + e.getMessage()); }
    }

    // ---------------------------------------------------------------- comandos da interface

    @Override public void telefone(String numero) {
        try { Object f = tdapi("SetAuthenticationPhoneNumber"); set(f, "phoneNumber", numero); set(f, "settings", null); enviar(f); }
        catch (Throwable e) { mudar(Estado.ERRO, String.valueOf(e.getMessage())); }
    }

    @Override public void codigo(String codigo) {
        try { Object f = tdapi("CheckAuthenticationCode"); set(f, "code", codigo); enviar(f); }
        catch (Throwable e) { mudar(Estado.ERRO, String.valueOf(e.getMessage())); }
    }

    @Override public void senha(String senha) {
        try { Object f = tdapi("CheckAuthenticationPassword"); set(f, "password", senha); enviar(f); }
        catch (Throwable e) { mudar(Estado.ERRO, String.valueOf(e.getMessage())); }
    }

    @Override public void pedirConversas() {
        try { Object f = tdapi("LoadChats"); set(f, "chatList", null); set(f, "limit", 50); enviar(f); }
        catch (Throwable e) { /* a lista vai chegando pelos updates */ }
        avisarConversas();
    }

    @Override public void pedirMensagens(long conversaId) {
        avisarMensagens(conversaId);   // o que já se sabe, na hora
        try {
            Object f = tdapi("GetChatHistory");
            set(f, "chatId", conversaId); set(f, "fromMessageId", 0L); set(f, "offset", 0);
            set(f, "limit", 40); set(f, "onlyLocal", false);
            enviar(f, resultado -> {
                try {
                    if (resultado == null || !"Messages".equals(resultado.getClass().getSimpleName())) return;
                    Object[] arr = (Object[]) campo(resultado, "messages");
                    if (arr == null) return;
                    // o TDLib entrega da mais nova para a mais antiga; guardamos em ordem de leitura
                    for (int i = arr.length - 1; i >= 0; i--) {
                        if (arr[i] != null) guardarMensagem(conversaId, paraMensagem(arr[i]));
                    }
                    avisarMensagens(conversaId);
                } catch (Throwable e) { /* histórico parcial não derruba */ }
            });
        } catch (Throwable e) { /* fica com o que já tem */ }
        try {   // marca como lida ao abrir
            Object f = tdapi("OpenChat"); set(f, "chatId", conversaId); enviar(f);
        } catch (Throwable e) { /* nada */ }
    }

    @Override public void enviarTexto(long conversaId, String texto) {
        try {
            Object ft = tdapi("FormattedText"); set(ft, "text", texto); set(ft, "entities", null);
            Object imt = tdapi("InputMessageText"); set(imt, "text", ft);
            Object f = tdapi("SendMessage"); set(f, "chatId", conversaId); set(f, "inputMessageContent", imt);
            enviar(f);
        } catch (Throwable e) { mudar(Estado.ERRO, String.valueOf(e.getMessage())); }
    }

    @Override public void encerrar() {
        r = null;
        try { if (client != null) { Object f = tdapi("Close"); enviar(f); } } catch (Throwable e) { /* nada */ }
        client = null;
    }

    // ---------------------------------------------------------------- ajudas de reflexão

    private Object tdapi(String simpleName) throws Exception {
        Class<?> c = Class.forName("org.drinkless.tdlib.TdApi$" + simpleName);
        return c.getDeclaredConstructor().newInstance();
    }

    private void set(Object o, String campo, Object valor) throws Exception {
        o.getClass().getField(campo).set(o, valor);
    }

    private Object campo(Object o, String campo) throws Exception {
        return o.getClass().getField(campo).get(o);
    }

    private interface Resposta { void quando(Object resultado); }

    private void enviar(Object function, Resposta resposta) throws Exception {
        Object h = Proxy.newProxyInstance(classeResultHandler.getClassLoader(), new Class[]{classeResultHandler},
                (proxy, metodo, args) -> {
                    if ("onResult".equals(metodo.getName()) && args != null && args.length > 0) resposta.quando(args[0]);
                    return null;
                });
        java.lang.reflect.Method send = classeClient.getMethod("send",
                Class.forName("org.drinkless.tdlib.TdApi$Function"), classeResultHandler);
        send.invoke(client, function, h);
    }

    private void enviar(Object function) throws Exception {
        java.lang.reflect.Method send = classeClient.getMethod("send",
                Class.forName("org.drinkless.tdlib.TdApi$Function"), classeResultHandler);
        send.invoke(client, function, null);
    }

    private void guardarChat(Object chat) throws Exception {
        long id = (long) campo(chat, "id");
        String titulo = String.valueOf(campo(chat, "title"));
        Conversa c = chats.get(id);
        if (c == null) { c = new Conversa(id, titulo); chats.put(id, c); }
        else c.nome = titulo;
        Object ultima = campo(chat, "lastMessage");
        if (ultima != null) c.ultima = resumo(ultima);
    }

    private Mensagem paraMensagem(Object m) throws Exception {
        long id = (long) campo(m, "id");
        boolean minha = (boolean) campo(m, "isOutgoing");
        Mensagem msg = new Mensagem(id, minha, resumo(m));
        try { Object data = campo(m, "date"); if (data instanceof Integer) msg.quando = ((Integer) data).longValue() * 1000L; } catch (Throwable ignorado) {}
        return msg;
    }

    /** Texto para ler: o texto da mensagem, ou uma descrição do tipo (nota de voz, foto…). */
    private String resumo(Object mensagem) {
        try {
            Object conteudo = campo(mensagem, "content");
            String t = conteudo.getClass().getSimpleName();
            if ("MessageText".equals(t)) {
                Object ft = campo(conteudo, "text");
                return String.valueOf(campo(ft, "text"));
            }
            switch (t) {
                case "MessageVoiceNote": return "nota de voz";
                case "MessagePhoto": return "foto";
                case "MessageVideo": return "vídeo";
                case "MessageAudio": return "áudio";
                case "MessageDocument": return "arquivo";
                case "MessageSticker": return "figurinha";
                case "MessageAnimation": return "GIF";
                default: return "mensagem";
            }
        } catch (Throwable e) { return "mensagem"; }
    }

    // ---------------------------------------------------------------- avisos ao app

    private void mudar(Estado e, String detalhe) {
        estado = e;
        ui.post(() -> { if (r != null) r.estado(estado, detalhe); });
    }

    /** Guarda sem repetir (pelo id); uma mensagem já guardada mantém a marca de apagada. */
    private void guardarMensagem(long chatId, Mensagem msg) {
        List<Mensagem> lista;
        synchronized (mensagensPorChat) {
            lista = mensagensPorChat.get(chatId);
            if (lista == null) { lista = new ArrayList<>(); mensagensPorChat.put(chatId, lista); }
        }
        synchronized (lista) {
            for (Mensagem x : lista) if (x.id == msg.id) return;
            lista.add(msg);
            java.util.Collections.sort(lista, (a, b) -> Long.compare(a.quando, b.quando));
        }
    }

    private void avisarMensagens(long chatId) {
        final List<Mensagem> copia;
        List<Mensagem> lista = mensagensPorChat.get(chatId);
        if (lista == null) copia = new ArrayList<>();
        else synchronized (lista) { copia = new ArrayList<>(lista); }
        ui.post(() -> { if (r != null) r.mensagens(chatId, copia); });
    }

    private void avisarConversas() {
        final List<Conversa> lista = new ArrayList<>(chats.values());
        ui.post(() -> { if (r != null) r.conversas(lista); });
    }
}
