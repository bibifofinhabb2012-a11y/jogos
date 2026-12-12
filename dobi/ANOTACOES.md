# Dobi: anotações

## Resumo (memória rápida)
- **O que é:** mensageiro acessível da nossa leva de apps, feito desde o começo para quem usa leitor de tela (TalkBack). Nome vindo do Dobi (Dobby), o elfo doméstico do Harry Potter.
- **Para quê:** um cliente de **Telegram** (e, bem depois, **WhatsApp**) mais gostoso de usar com o TalkBack do que os oficiais, ligado à **Ágata** (a assistente do Lançador) para ler, resumir e ajudar a responder.
- **Tecnologia:** Java puro, **views nativas** (as ações do TalkBack precisam delas — nada de WewView onde a ação do leitor importa), como o Lançador e o Orfeu. Pacote `br.dobi.app`.
- **Versão atual:** 0.2. APK no fluxo `dobi-apk.yml` (`downloads/dobi.apk`), assinado por `VOZ_FRASE`.
- **Convenções entre apps:** `../CONVENCOES.md`.
- **Estado honesto (0.2):** a arquitetura já tem **Telegram e WhatsApp** (escolha ao abrir) e o **núcleo real do Telegram** (`NucleoTdlib`), escrito por reflexão contra a API do TDLib. Mas **ainda não conecta de verdade**, porque a biblioteca nativa do Telegram (`libtdjni.so` + classes `org.drinkless.tdlib`) **não está no app** — sem ela, o `NucleoTdlib` se declara SEM_BIBLIOTECA e o app cai na demonstração. O WhatsApp é fase 2 e **não funciona** (só o aviso de risco). A **chave "Testar sem internet"** (Config.demo) liga a demonstração de propósito, a pedido dela. Falta: pôr o TDLib no build (fase 1) e conferir o `NucleoTdlib` em aparelho (nunca rodou com a biblioteca).

Pedido dela (12/12/2026): "desenvolver um cliente de telegram e whatsapp com os avisos seria ótimo, seria completamente acessível com talkback, integrado a ágata por ser da nossa suíte de apps e facilmente os cegos usariam mais que o whatsapp oficial, mesmo tendo que ter ele pra registrar o nosso cliente. o nome do cliente pode se chamar dobi."

## Por que em fases (o que é possível de verdade)

- **Telegram tem API oficial para conta pessoal:** a biblioteca **TDLib** (Telegram Database Library, do próprio Telegram), em C++, com binding Java (`org.drinkless.tdlib`). É o caminho honesto e **sem risco de banir** a conta. É por onde o Dobi começa de verdade (fase 1).
- **WhatsApp NÃO tem API oficial para conta pessoal.** Só dá por bibliotecas **não oficiais** (whatsmeow/Baileys), que **ferem os termos do WhatsApp e podem derrubar o número**. Fica para a fase 2, e só se ela decidir que vale o risco. Mesmo aí, é preciso ter o WhatsApp oficial instalado e registrado no aparelho.
- Por isso o app é montado com um **núcleo** trocável (`Nucleo`): a mesma casca serve ao Telegram agora e ao WhatsApp depois, sem reescrever as telas.

## Como está montado (arquitetura)

Tudo em `app/src/main/java/br/dobi/app/`:

- **`Nucleo`** (interface): o "motor" de um mensageiro. Estados (sem_biblioteca, espera_telefone, espera_código, espera_senha, pronto, erro), e os avisos de volta (`Retorno`: estado, conversas, mensagens, mensagem nova). As telas só conhecem esta interface, nunca a biblioteca por baixo.
- **`NucleoDemo`**: funciona **sem internet**, só para experimentar as telas e o TalkBack. "Login" aceita qualquer número e o código `12345`; monta duas conversas de mentira e responde curto quando você manda algo. Leva a rede (Telegram/WhatsApp) para dizer de qual é a demonstração. Deixa claro na tela que é demonstração.
- **`NucleoTdlib`** (0.2): o núcleo **real do Telegram**, pela biblioteca oficial TDLib (`org.drinkless.tdlib`). Escrito por **reflexão** de propósito: compila e roda sem a biblioteca no app (sem a classe `Client`, ele se declara SEM_BIBLIOTECA e o app cai na demonstração). Faz o fluxo de login (parâmetros → telefone → código → senha → pronto), recebe conversas (`UpdateNewChat`/`UpdateChatLastMessage`) e mensagens novas (`UpdateNewMessage`), e envia texto (`SendMessage`). As chaves (`api_id`, `api_hash`) vêm do `Config` (só no aparelho). **Nunca rodou com a biblioteca de verdade** — conferir em aparelho. Falta: histórico (`GetChatHistory`) e o anti-apagar guardando as mensagens por conversa.
- **`NucleoWhatsapp`** (0.2): fase 2, **não funciona**. O WhatsApp não tem API oficial para conta pessoal; só por biblioteca não oficial (whatsmeow/Baileys), que fere os termos e pode derrubar o número, e que nem roda nativa no Android (precisaria de um bot num runtime, como o Atendente). Por ora declara SEM_BIBLIOTECA (o app cai na demonstração) e a tela mostra o aviso de risco. A classe existe para o WhatsApp já estar na arquitetura e o plano ficar registrado (reusar o bot do Atendente).
- **`Mensageiros`**: fábrica do núcleo. Olha o `Config` (rede escolhida + chave de demonstração). Chave ligada → `NucleoDemo`. Telegram → tenta `NucleoTdlib`; WhatsApp → tenta `NucleoWhatsapp`; se o núcleo real se declara SEM_BIBLIOTECA, cai no `NucleoDemo`. Troca de rede/modo sem mexer nas telas.
- **`Config`**: preferências — a chave `demo` (testar sem internet), a `rede` escolhida e as chaves do Telegram (`api_id`/`api_hash`, nunca no repositório).
- **`Conversa`, `Mensagem`**: modelos, cada um com `paraLeitor()` (o texto que o TalkBack fala). `Mensagem.apagada` já prevê o **anti-apagar** (guardar a mensagem apagada para ela ainda ouvir).
- **`MainActivity`**: a tela única, em views nativas. Três momentos: conectar, lista de conversas, conversa. Fala tudo (announceForAccessibility + região viva `#aviso`). Cabeçalhos com `setAccessibilityHeading`.
- **`Visual`**: barras do sistema no padrão (`aplicarBarras`, `recuarBarras`), cores do app.
- **`Agata`**: avisa cada mensagem nova por **notificação**, para a Ágata (Lançador) ler e oferecer "quer responder?". Gancho pronto para a integração mais funda.
- **`ServicoConexao`**: serviço em primeiro plano para receber mensagens com a tela apagada (por ora só segura o núcleo e a notificação fixa).

Compila aqui com o stub do Android (javac), sem depender de nenhuma biblioteca externa (o núcleo real do Telegram é descoberto por reflexão). Nenhuma referência a `R` no Java, de propósito, para o compile-check ser simples.

## Fase 1 — Telegram de verdade (TDLib embutido na 0.3; falta testar)
- **Build do TDLib:** `.github/workflows/tdlib-android.yml` (scripts oficiais, só arm64, publica `tdlib-dobi.zip` na release `tdlib-android`); `dobi-apk.yml` baixa e copia `libtdjni.so` e `org/drinkless/tdlib/*.java` (ignorados pelo git).

1. **Chaves do Telegram:** criar `api_id` e `api_hash` em my.telegram.org (uma conta de desenvolvedor). **Não entram no repositório** (o original é público). Decidir onde guardar: embutir ofuscado é fraco; o melhor é a pessoa colar as chaves uma vez, ou virem de um segredo no fluxo. Anotar a decisão aqui.
2. **Biblioteca TDLib:** entra como `libtdjni.so` (e os `.so` de dependência) em `app/src/main/jniLibs/<abi>/`, ou por um artefato Maven. Compilar o TDLib para Android é pesado (precisa de OpenSSL e zlib por arquitetura); provavelmente num passo próprio do fluxo ou trazendo um build pronto confiável. **Decidir e registrar aqui.**
3. **`NucleoTdlib`** já existe (0.2), por reflexão (falta só a biblioteca no build e conferir em aparelho). Para referência, o fluxo que ele faz com `org.drinkless.tdlib.Client` (create/send/execute). Fluxo de login: `UpdateAuthorizationState` → `SetTdlibParameters` (apiId, apiHash, pasta do banco, idioma pt, modelo do aparelho) → `SetAuthenticationPhoneNumber` → `CheckAuthenticationCode` → (se houver) `CheckAuthenticationPassword` → pronto. Conversas por `LoadChats`/`GetChats` e `UpdateNewChat`/`UpdateChatLastMessage`; mensagens por `GetChatHistory` e `UpdateNewMessage` (texto em `message.content` → `MessageText.text.text`). Enviar por `SendMessage` com `InputMessageText`.
4. **Avisos em segundo plano:** o `ServicoConexao` segura a conexão; cada `UpdateNewMessage` que não está na tela vira notificação pela `Agata` (a Ágata lê). Confirmar bateria (isenção) como nos outros apps.
5. **Mídia:** receber e tocar nota de voz (e, com a Ágata, transcrever, como o Lançador faz com o WhatsApp); mandar nota de voz (o botão já existe, falta gravar — dá para reusar o padrão do `Audio`/`AudioOpus` do Lançador).
6. **Anti-apagar:** ao receber `UpdateDeleteMessages`, não apagar da lista: marcar `apagada` e guardar o texto, para ela ainda ouvir.

## Fase 2 — WhatsApp (feita na 0.3, ainda sem teste em aparelho)
- **Risco assumido pela pessoa:** Baileys é não oficial, fere os termos e pode bloquear o número. A tela de conectar avisa antes.
- **Arquitetura:** `bot/` (Node.js, ESM): `ponte.js` (Baileys: pareamento por código, reconexão com espera crescente, mensagens → loja), `loja.js` (ids numéricos, persistência JSON, long-poll de eventos, anti-apagar), `texto.js` (descrição falável de cada tipo de mensagem), `servidor.js` (API HTTP em 127.0.0.1:38160, cabeçalho `X-Token`), `opus.js` (WAV → OGG/Opus, para nota de voz; endpoint `/audio/:id` pronto, falta o app gravar).
- **App:** `Node.java` (prepara programa.zip + libnode.so, igual ao Atendente), `NucleoWhatsapp` (cliente HTTP; laço consulta `/estado` e `/eventos`), estado novo `MOSTRA_CODIGO` e tela `telaPareamento` (código lido letra por letra).
- **Build:** `ferramentas/empacotar_programa.sh` e `node_android.py` (cópias das do Atendente). `ServicoConexao` é `specialUse`.
- **Sessão:** `files/dados/whatsapp-sessao` (Baileys) e `files/dados/loja.json`. Se o WhatsApp desligar o aparelho, a sessão é apagada e a pessoa conecta de novo.
- **Falta:** gravar/enviar e ouvir nota de voz; mídia; testar em aparelho (atenção a jids `@lid` do Baileys 7).

## Ligação com a Ágata

- **Agora:** notificação por mensagem nova (a Ágata do Lançador já anuncia e transcreve notificações; a nota de voz vira texto por lá, e o "quer responder?" aparece).
- **Depois:** uma porta no Dobi (como o `/api/lancador` do Atendente) para a Ágata **resumir** a conversa e **mandar a resposta** (texto ou a voz dela). Combinar o protocolo com o Lançador (reusar o jeito do Atendente).

## Publicar

- Fluxo `dobi-apk.yml` (item `dobi-apk`), assinatura fixa pelo segredo `VOZ_FRASE` (a mesma chave dos apps novos: alias `voz`, `ferramentas/chave_assinatura.py`). Conferir `chave.txt` no artefato.
- APK em `downloads/dobi.apk`, link direto pela branch, e `downloads/dobi.json` (versão, tamanho, sha256, novidades) para a atualização automática (a escrever quando houver atualização dentro do app).
- **Nunca compilar sem ela mandar** (push na pasta `dobi/` dispara o fluxo): sem a ordem "compile", commit com `[skip ci]`.

## Testes aqui

- Java: `javac` com `android-all.jar` da sessão (sem `R`, compila direto; 0.2 compila com EXIT=0). O APK de verdade sai no fluxo (ou com o Android SDK, `./gradlew assembleRelease`).
- Núcleo demo: dá para conferir o fluxo de telas num emulador; a conexão real só com as chaves e o TDLib.
- **Não testado (0.2):** o `NucleoTdlib` por reflexão nunca rodou com a biblioteca — conferir em aparelho a forma das chamadas do TDLib (nomes dos campos de `SetTdlibParameters`, `SetAuthenticationPhoneNumber`, `CheckAuthenticationCode/Password`, `LoadChats`, `SendMessage`) e os updates (`UpdateAuthorizationState`, `UpdateNewChat`, `UpdateNewMessage`).

## Ideias para depois

- Caderno: ver a seção "Desenvolvimento" do `../CADERNO.md` (anti-apagar, avisos, integração com a Ágata).
- Programa de Windows (como os outros), se ela quiser o Dobi no computador.
