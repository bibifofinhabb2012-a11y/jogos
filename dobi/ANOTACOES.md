# Dobi: anotações

## Resumo (memória rápida)
- **O que é:** mensageiro acessível da nossa leva de apps, feito desde o começo para quem usa leitor de tela (TalkBack). Nome vindo do Dobi (Dobby), o elfo doméstico do Harry Potter.
- **Para quê:** um cliente de **Telegram** (e, bem depois, **WhatsApp**) mais gostoso de usar com o TalkBack do que os oficiais, ligado à **Ágata** (a assistente do Lançador) para ler, resumir e ajudar a responder.
- **Tecnologia:** Java puro, **views nativas** (as ações do TalkBack precisam delas — nada de WewView onde a ação do leitor importa), como o Lançador e o Orfeu. Pacote `br.dobi.app`.
- **Versão atual:** 0.3. APK no fluxo `dobi-apk.yml` (`downloads/dobi.apk`), assinado por `VOZ_FRASE`. **Só arm64-v8a** (o TDLib é compilado só para arm64 e o Node do Termux só existe para arm64; cobre praticamente todo celular moderno).
- **Convenções entre apps:** `../CONVENCOES.md`.
- **Estado honesto (0.3):** os dois mensageiros agora são montados **de verdade** no APK do fluxo.
  - **Telegram:** o fluxo compila a biblioteca oficial **TDLib** (`libtdjni.so` + classes `org.drinkless.tdlib`, geradas) e põe no app. Com ela e as chaves (`api_id`/`api_hash`), o `NucleoTdlib` conecta de verdade (conta pessoal, sem risco de banir). **Nunca rodou com a biblioteca em aparelho** — conferir.
  - **WhatsApp:** há um bot **Baileys** (`dobi/bot`) que roda no **Node do Termux dentro do celular** (`ServicoBot` + `Node`), como o Atendente. O `NucleoWhatsapp` conversa com ele por HTTP em `127.0.0.1`. A conexão é **NÃO OFICIAL** e **pode derrubar o número** (o app avisa antes de parear; pareamento por código). **Nunca rodou com o WhatsApp em aparelho** — conferir.
  - A **chave "Testar sem internet"** (Config.demo) continua ligando a demonstração de propósito (código 12345).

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
- **`NucleoWhatsapp`** (0.3): **funciona de verdade** (não oficial). Conversa por HTTP (`127.0.0.1`, `Node.ENDERECO`) com o bot **Baileys** `dobi/bot`, que roda no **Node do Termux** dentro do app (`ServicoBot` roda `node src/index.js`; `Node.java` prepara o programa e as libs, como o Atendente). Pareamento por **código** (`telefone(numero)` → o bot pede o código, estado `PAREAR`, a pessoa digita no WhatsApp oficial). Recebe conversas/mensagens por SSE (`/eventos`), envia por `/enviar`, anti-apagar pelo revoke. Os ids das conversas do WhatsApp são JIDs (texto); como a interface `Nucleo` usa `long`, o núcleo mantém um mapa `jid<->long`. **Risco real de banir o número** — o app avisa antes de parear, e pede o WhatsApp oficial instalado.
- **`Mensageiros`**: fábrica do núcleo. Olha o `Config` (rede escolhida + chave de demonstração). Chave ligada → `NucleoDemo`. Telegram → tenta `NucleoTdlib`; WhatsApp → tenta `NucleoWhatsapp`; se o núcleo real se declara SEM_BIBLIOTECA, cai no `NucleoDemo`. Troca de rede/modo sem mexer nas telas.
- **`Config`**: preferências — a chave `demo` (testar sem internet), a `rede` escolhida e as chaves do Telegram (`api_id`/`api_hash`, nunca no repositório).
- **`Conversa`, `Mensagem`**: modelos, cada um com `paraLeitor()` (o texto que o TalkBack fala). `Mensagem.apagada` já prevê o **anti-apagar** (guardar a mensagem apagada para ela ainda ouvir).
- **`MainActivity`**: a tela única, em views nativas. Três momentos: conectar, lista de conversas, conversa. Fala tudo (announceForAccessibility + região viva `#aviso`). Cabeçalhos com `setAccessibilityHeading`.
- **`Visual`**: barras do sistema no padrão (`aplicarBarras`, `recuarBarras`), cores do app.
- **`Agata`**: avisa cada mensagem nova por **notificação**, para a Ágata (Lançador) ler e oferecer "quer responder?". Gancho pronto para a integração mais funda.
- **`ServicoConexao`**: serviço em primeiro plano para o Telegram (segura o núcleo e a notificação fixa). O WhatsApp usa o **`ServicoBot`**.
- **`Node`**: o Node.js dentro do app (reaproveitado do Atendente). `libnode.so` (do Termux, só arm64) roda como processo; o programa (`dobi/bot`) vem em `assets/programa.zip`, aberto em `files/programa`; porta `38170` (diferente do Atendente, 38150). `cacert.pem` para o HTTPS.
- **`ServicoBot`**: serviço em primeiro plano que roda `node src/index.js`, religa se cair, e volta quando o celular liga. Só para o WhatsApp.

Compila aqui com o stub do Android (javac): EXIT=0 na 0.3. As classes do TDLib (`org.drinkless.tdlib`) e o `libnode.so` **não** estão no repositório — entram só no APK do fluxo (por isso o `NucleoTdlib` é por reflexão e o `NucleoWhatsapp` conversa por HTTP; aqui na máquina o app roda só na demonstração). `R` não é usado no Java, de propósito, para o compile-check ser simples. O bot tem `npm test` (testa o servidor HTTP com um WhatsApp de mentira).

## Telegram (TDLib) — como está montado

- **Biblioteca TDLib no fluxo (0.3):** o `dobi-apk.yml` compila o TDLib para **arm64-v8a** com os scripts oficiais (`example/android` do `tdlib/td`): `build-openssl.sh` (OpenSSL 1.1.1w, só arm64 por `sed`) + `build-tdlib.sh` (`c++_static`, interface Java, API 21). Sem LTO (`sed` tira `-flto` do `CMakeLists`, por causa da RAM do runner) e `CMAKE_BUILD_PARALLEL_LEVEL=3`. Saída: `libtdjni.so` (um só, por ser estático) + as classes Java geradas `org.drinkless.tdlib`. Cache pelo commit do TDLib (`actions/cache`), porque a 1ª vez leva ~30-40 min. Se o build do TDLib falhar, o APK ainda sai (o Telegram fica na demonstração); o WhatsApp não depende disso.
- **Chaves (`api_id`/`api_hash`):** a pessoa cola uma vez (my.telegram.org); ficam só no aparelho (`Config`), nunca no repositório.
- **`NucleoTdlib`** (reflexão sobre `org.drinkless.tdlib.Client`): login `UpdateAuthorizationState` → `SetTdlibParameters` (sem `WaitEncryptionKey` no TDLib novo; ligamos `useFileDatabase`/`useChatInfoDatabase`/`useMessageDatabase`) → `SetAuthenticationPhoneNumber` → `CheckAuthenticationCode` → (se houver) `CheckAuthenticationPassword` → pronto. Conversas por `LoadChats` + `UpdateNewChat`/`UpdateChatLastMessage`; mensagens por `UpdateNewMessage`; enviar por `SendMessage`+`InputMessageText`. **Nunca rodou em aparelho** — conferir.
- **0.4:** histórico (`GetChatHistory`, 40 mensagens, guardadas por conversa), anti-apagar (`UpdateDeleteMessages` permanente marca `apagada`) e isenção de bateria pedida uma vez. Não testado em aparelho; sem Android jar na sessão, o compile-check ficou para o fluxo.
- **Falta:** mídia (receber/tocar e gravar nota de voz), nome do autor em grupo, a porta da Ágata.

## WhatsApp (Baileys) — como está montado

- **Bot `dobi/bot`** (Baileys 7.0.0-rc14), cliente **pessoal**: pareamento por código, conversas recentes (inclui grupos), histórico recente, enviar texto, receber ao vivo, anti-apagar (revoke). Servidor HTTP só em `127.0.0.1` (`/estado`, `/telefone`, `/conversas`, `/mensagens`, `/enviar`, `/sair`, `/eventos` por SSE). Roda no Node do Termux (`ServicoBot`+`Node`). `npm test` cobre o servidor com um WhatsApp de mentira.
- **`NucleoWhatsapp`** conversa com o bot por HTTP e mapeia os eventos para a interface `Nucleo` (mapa `jid<->long`).
- **Risco:** é NÃO OFICIAL e **pode derrubar o número**. O app avisa antes de parear; precisa do WhatsApp oficial instalado.
- **Falta:** conferir em aparelho (nunca rodou com o WhatsApp de verdade), mídia (receber/tocar e mandar nota de voz, reusar o `AudioOpus`/`opus.js`), e decidir o convívio com o Atendente (os dois usam Baileys; na MESMA conta, dois aparelhos conectados — conferir se não conflita).

## Ligação com a Ágata

- **Agora:** notificação por mensagem nova (a Ágata do Lançador já anuncia e transcreve notificações; a nota de voz vira texto por lá, e o "quer responder?" aparece).
- **Depois:** uma porta no Dobi (como o `/api/lancador` do Atendente) para a Ágata **resumir** a conversa e **mandar a resposta** (texto ou a voz dela). Combinar o protocolo com o Lançador (reusar o jeito do Atendente).

## Publicar

- Fluxo `dobi-apk.yml` (item `dobi-apk`), assinatura fixa pelo segredo `VOZ_FRASE` (a mesma chave dos apps novos: alias `voz`, `ferramentas/chave_assinatura.py`). Conferir `chave.txt` no artefato.
- APK em `downloads/dobi.apk`, link direto pela branch, e `downloads/dobi.json` (versão, tamanho, sha256, novidades) para a atualização automática (a escrever quando houver atualização dentro do app).
- **Nunca compilar sem ela mandar** (push na pasta `dobi/` dispara o fluxo): sem a ordem "compile", commit com `[skip ci]`.

## Testes aqui

- Java: `javac` com `android-all.jar` da sessão (sem `R`, compila direto; 0.3 compila com EXIT=0). O APK de verdade sai no fluxo (ou com o Android SDK, `./gradlew assembleRelease`).
- Bot: `cd dobi/bot && npm test` (testa o servidor HTTP com um WhatsApp de mentira; 7 testes passando). A conexão real do WhatsApp só dá para conferir no celular.
- Núcleo demo: dá para conferir o fluxo de telas num emulador; a conexão real só com as chaves/TDLib (Telegram) ou com o WhatsApp oficial para parear (WhatsApp).
- **Não testado em aparelho (0.3):**
  - **Telegram:** o `NucleoTdlib` nunca rodou com a `libtdjni.so` de verdade — conferir a forma das chamadas e, antes, se o build do TDLib no fluxo fecha (é a 1ª vez; pode precisar de ajuste no `dobi-apk.yml`).
  - **WhatsApp:** o bot nunca pareou de verdade — conferir o pareamento por código, o recebimento, o envio, o anti-apagar e o convívio com o Atendente na mesma conta. Risco de banir o número.

## Ideias para depois

- Caderno: ver a seção "Desenvolvimento" do `../CADERNO.md` (anti-apagar, avisos, integração com a Ágata).
- Programa de Windows (como os outros), se ela quiser o Dobi no computador.
