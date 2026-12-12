# Atendente (app Android)

## Resumo (memória rápida)
- **O que é:** bot de atendimento no WhatsApp rodando dentro do celular, sem Termux; perfis import/export (modelos Mago, agendamento, loja, dúvidas, programadas), envios programados (carta do dia, signos). Liga-se ao Lançador por `/api/lancador`.
- **Tecnologia:** bot em `atendente/bot/` (testes `npm test`); app Android `br.atendente.app` com painel em WebView; IA no painel com Gemini e Groq.
- **Versão atual:** 1.2. APK no fluxo `atendente-apk.yml` (`downloads/atendente.apk`); mudanças no bot vão sem APK novo por `atendente-programa.yml` (`downloads/atendente-programa.zip`). **Os dois fluxos contam como compilar.**
- **Convenções entre apps:** `../CONVENCOES.md`.

App separado. Quando a pessoa disser "Atendente", é este.

O bot de atendimento no WhatsApp roda dentro do celular, sem Termux:
- tem perfis (Mago, agendamento, loja, dúvidas, mensagens programadas), que se importam e exportam;
- tem envios programados (carta do dia, previsão por signo);
- mostra o painel dentro do app;
- fica ligado com uma notificação;
- se atualiza sozinho: o app pelo APK, o programa do bot sem APK novo.

O nome "Atendente" é provisório: a pessoa vai pensar em outro.

## Pastas

- `bot/`: o programa (Node.js), a fonte da verdade do bot. Leia `bot/LEIAME.md`. Testes: `cd bot && npm ci && npm test`.
- `bot/perfis/`: os modelos prontos.
  - Modelo novo é só um arquivo `.json` aqui. Ele aparece no painel, em Perfil.
  - O formulário da primeira vez do app tem a lista fixa em `MainActivity.mostrarFormulario`. Acrescente lá também.
- `app/`: o app Android em Java puro. O painel é a página do bot num WebView.
- `ferramentas/`:
  - `node_android.py`: Node.js do Termux, só no fluxo.
  - `empacotar_programa.sh`: bot com as peças do npm em `programa.zip`.
  - `chave_assinatura.py`: chave do APK.
  - `chave_programa.py`: chave que assina o programa.

O Atendimento do Mago antigo (branch `atendimento-mago`, instaladores de Termux e Windows) continua lá, separado. O Atendente abre um `mago.db` antigo se ele for posto na pasta de dados.

## Como o app funciona

- **Node.js:** é o `nodejs-lts` do Termux, para arm64. Precisa do Node 22 ou mais novo, por causa do `node:sqlite`.
  - `ferramentas/node_android.py` baixa os pacotes no fluxo do GitHub, porque a sessão do Claude não alcança o packages.termux.dev.
  - O `bin/node` vira `jniLibs/arm64-v8a/libnode.so`. É a única pasta de onde o Android deixa um app rodar um programa.
  - As bibliotecas que não terminam em `.so` recebem `.so` no fim, e `Node.preparar()` cria em `files/nodelib` os atalhos com o nome certo.
    - **Bug corrigido na 1.2 ("não liga" depois de atualizar, `symlink failed: EEXIST`):** `apagar()` usava `f.exists()`, que segue o symlink; depois de atualizar o app, os atalhos antigos ficavam pendurados (alvo em `pastaLibs` removido) e `exists()` dava false, então não eram apagados e `Os.symlink` falhava com EEXIST. Como `preparar()` lançava antes de gravar a pref `preparado`, repetia a cada tentativa. Conserto: `apagar()` detecta symlink com `Files.isSymbolicLink` (NOFOLLOW) e apaga com `Files.deleteIfExists`, mesmo pendurado; e o laço apaga o destino antes de `Os.symlink` (idempotente). É código Java do app, então **precisa de APK novo** (o `atendente-programa.yml` só troca o bot JS, não resolve).
  - O gradle tem `useLegacyPackaging` e `keepDebugSymbols`, e o manifesto `extractNativeLibs`.
  - Ambiente do node: `LD_LIBRARY_PATH`, `TZ` e `FUSO` (o fuso do aparelho, usado nos envios), `TMPDIR`, `HOME`, `SSL_CERT_FILE` e `NODE_EXTRA_CA_CERTS`.
- **Programa:** o `assets/programa.zip` é aberto em `files/programa`. `programa.txt` traz a versão: "segundos do último commit do bot-commit".
- **Programa novo sem APK (`ProgramaNovo.java`):** o fluxo `atendente-programa.yml` publica `downloads/atendente-programa.zip` e `downloads/atendente-programa.json`, com versao, tamanho, sha256, assinatura e minimoApp.
  - A assinatura é ECDSA P-256, de uma chave que sai da frase `VOZ_FRASE`. O app leva só a parte pública, em `assets/programa-chave.pem`, posta pelo fluxo do APK.
  - O serviço procura 2 minutos depois de ligar e a cada 12 horas. Mais opções › Procurar atualização também procura.
  - Achou e conferiu: guarda em `files/programa-baixado.zip` e reinicia o node (alguns segundos).
  - Se o baixado cair 3 vezes seguidas ao ligar, volta para o do app e não baixa essa versão de novo.
  - Um APK novo traz um programa mais novo e passa a valer o dele.
  - `bot/minimo-app.txt`: suba quando o programa precisar de algo que só um app novo tem.
- **Dados:** ficam em `files/dados`: `atendente.db`, `whatsapp-sessao/`, `arquivos/`. O `allowBackup` está desligado.
- **Serviço (`Servico.java`):** serviço em primeiro plano do tipo `specialUse`.
  - Mantém a notificação "Atendimento ligado", com o botão Desligar, e um wake lock.
  - Roda `node src/index.js` na porta 38150, só em 127.0.0.1. Se cair, liga de novo depois de 10 s, com espera crescente.
  - A saída vai para `files/registro.txt`.
  - Liga quando o celular liga e depois de atualizar o app.
- **Tela (`MainActivity.java`):**
  - Primeira vez: pede as permissões (notificações, depois bateria). O formulário pede seu nome, usuário, senha e WhatsApp, o tipo de atendimento (modelo), o nome de quem atende, o WhatsApp que atende e o Pix (opcional). Ele roda `scripts/usuario.js`, `scripts/perfil.js usar <modelo>` e `scripts/ajustes.js`.
  - Depois: o estado (região viva), Ligar/Desligar, Recarregar e Mais opções (Registro, Permissões, Procurar atualização, Refazer a configuração, Sobre). Embaixo, o painel.
  - Importar perfil: o `<input type=file>` do painel abre o seletor do Android (`onShowFileChooser`). Exportar: o painel manda baixar, e o app abre "salvar como" e grava com o cookie da sessão (`setDownloadListener`).

## IA no painel (Gemini e Groq)

- `bot/src/ia.js` (`criarIA({ banco, fetch })`): serviço em `ia_servico` (`nenhum`, `gemini`, `groq` ou `ambas` = Gemini e, se falhar, Groq), chaves `ia_chave_gemini` e `ia_chave_groq`, modelos `ia_modelo_gemini` e `ia_modelo_groq` (as listas são as mesmas do Lançador). Ficam só na tabela de ajustes: não vão no perfil exportado, que só leva `AJUSTES_DO_PERFIL`. Erro passageiro tenta outros modelos.
- Páginas (`bot/src/painel/ia.js`), sem JavaScript, como o resto do painel:
  - **IA** (menu): serviço, chaves (campo de senha; mostra só o fim; vazio mantém), modelos, Testar a IA.
  - **Revisar com a IA** (`revisarComIA`): um conjunto com "O que fazer" (corrigir, mais claro, mais curto, mais formal, mais acolhedor) e um botão com `formaction` para `/ia/revisar?campo&destino&volta`. A página seguinte repete os outros campos do formulário escondidos e mostra o texto novo num campo editável que salva no `destino` (só caminhos do painel). Avisa se a IA tirou uma palavra entre chaves. Está em Mensagens e nos textos dos envios (novo e editar).
  - **Textos com a IA** na página da lista (`formSugerir`): pedido, quantidade e, nas listas por signo, um para cada signo. Os textos voltam marcados e editáveis; só entram os marcados (`/envios/:id/ia/adicionar`). A IA recebe o nome e o modelo da lista e até 12 textos que já existem.
  - **Montar um perfil com a IA** em Perfil (`formPerfilIA`): a descrição vai com as regras do formato, as chaves das mensagens e o modelo `agendamento` de exemplo; o resultado passa por `lerPerfil` e pela mesma confirmação da importação (`app.locals.confirmarPerfil`). Chave Pix inventada é tirada.
- O Lançador manda as chaves dele por `POST /api/lancador/ia` (botão "Usar no Atendente a mesma IA do Lançador").
- Testes em `bot/test/ia.test.js`, com Gemini e Groq de mentira.
- Para depois: conversa livre com IA com os clientes (desligada no começo) e IA local pelo Lançador.

## Ligação com o Lançador Acessível

O Atendente não entra no Lançador: os dois apps se ligam. Detalhes do lado do Lançador em `lancador/ANOTACOES.md` (1.9).

- **Avisos:** com `AVISOS_APP=1` (o `Servico` põe), `avisoApp()` de `bot/src/util.js` escreve `@@aviso {titulo, texto, tipo, pedido}` na saída. O `Servico` não guarda essas linhas no registro: entrega a `Lancador.avisar`, que faz a notificação no canal "Pedidos e avisos". Saem no pedido novo, no comprovante do valor final, nos avisos dos envios programados e quando o WhatsApp desconecta o aparelho.
- **Ligar (`Lancador.java`, tela transparente exportada):**
  - Ação `br.atendente.app.LIGAR_LANCADOR`: só aceita o pacote `br.lancador.app`. Pergunta à pessoa e devolve um código novo, guardado nas prefs (`codigoLancador`) e em `dados/lancador.json`.
  - Ação `br.atendente.app.COMANDO` (extras `codigo`, `fazer`: ligar, desligar, estado): vale só o código.
  - Mais opções › Desligar do Lançador apaga o código.
- **API (`bot/src/painel/lancador.js`, montada antes do login do painel):** `/api/lancador/...` exige `Authorization: Bearer` com o código de `dados/lancador.json`, relido quando o arquivo muda. Sem o arquivo, fica fechada. `/saude` responde sem código, só se está de pé.
  - `estado`: frase pronta e números. `hoje` e `pedidos` (os que esperam a pessoa). `pedido/:id`.
  - `pedido` (POST): usa as mesmas `assistente.acoes` dos comandos pelo WhatsApp.
  - `enviar` (POST): por id ou nome, responde já e manda em segundo plano.
  - `audio` (POST, bot 0.3+): a Ágata manda uma **nota de voz** pelo WhatsApp. Corpo cru = OGG/Opus pronto (o Lançador gera na voz dela com `AudioOpus`); no cabeçalho, `X-Nome` (nome da conversa) e `X-Dica` (texto da mensagem recebida), ambos base64. Usa `express.raw` (limite 3MB; o `express.json` de 20kb não pega porque o tipo é `application/ogg`). Resolve o jid por `whatsapp.resolverPorNome(nome, dica)` e envia por `whatsapp.envio.enviarAudio(jid, buffer)` (`sendMessage` com `audio`, `ptt:true`, `mimetype: audio/ogg; codecs=opus`). Aceita nome **ou** dica. Se não estiver conectado, ou não achar a conversa, devolve `ok:false` com a frase que a Ágata fala. **Para a voz sair do número da pessoa, o Atendente tem de estar na MESMA conta de WhatsApp.**
  - **`whatsapp.resolverPorNome(nome, dica)`:** a notificação do Lançador não traz telefone/jid. Como o Atendente está na mesma conta e recebeu a mesma mensagem, a ordem é: **(1) pela dica** — o texto da mensagem recebida, casado contra `ultimo_texto` dos contatos, igual ou contém (com guardas de tamanho); **(2) pelo nome** — contra `nome_salvo`/`push_name` dos contatos e `banco.clientesRecentes`, pontuando exato > começa igual > contém, empate o mais recente; **(3)** a conversa com `visto_em` mais recente (últimos 10 min — a que está sendo respondida). O (1) resolve o caso comum em que o nome salvo não bate com o `pushName`.
  - **Contatos no banco (0.3.3):** antes os contatos e a última mensagem ficavam só na memória (mapa `contatos` + array `recentes`), e o bot **reinicia toda atualização do app**, então, logo depois de atualizar, a Ágata ouvia "não achei a conversa" mesmo com a conversa fixada. Agora fica na tabela `contatos` (`jid` PK, `nome_salvo`, `push_name`, `ultimo_texto`, `visto_em`): `banco.tocarContato(jid, {nomeSalvo,pushName,texto,quando})` faz upsert (COALESCE p/ não apagar o que já tinha; `visto_em` = MAX). Grava em `tratar` (mensagem recebida, com `pushName` e `texto`) e em `contacts.upsert`/`contacts.update`/`messaging-history.set` (nome salvo na agenda). `resolverPorNome` e `diagnostico` leem de `banco.contatosRecentes(...)` e `banco.clientesRecentes(...)`. `diagnostico()` → `{recentes, recentes10min, contatos, clientes, conectado}` (contagens para a frase explicativa quando não acha).
  - **Registrar mensagens recebidas (0.3.4):** em `tratar`, o `lembrarContato` roda para **qualquer** mensagem recebida (não só `tipoEvento === 'notify'`), **antes** do `if (tipoEvento !== 'notify') return`, com `quando = messageTimestamp * 1000` (o horário real da mensagem, não `Date.now()`). Motivo: o WhatsApp às vezes entrega mensagens novas como `'append'` em vez de `'notify'`; o gate antigo descartava a mensagem da pessoa **antes** de anotá-la, então `resolverPorNome` passo 3 (conversa recente) nunca achava e a Ágata ouvia "0 conversas de agora há pouco". Usar o horário real evita que o histórico sincronizado no connect vire "recente". O atendimento em si (`comandoDoMago`/`mensagemDoCliente`) continua só para `'notify'`. Contador `recebidas` (mensagens recebidas desde que ligou) entra no `diagnostico`, para a frase do `/audio` separar "não recebi nada" (conta errada) de "recebi, mas nada recente dessa pessoa" (peça mensagem nova).
  - **Diagnóstico de recebimento (0.3.5):** o registro passou a mostrar cada `messages.upsert` (`'chegou messages.upsert'`, com `tipo` e `quantas`), cada mensagem anotada (`'mensagem recebida anotada'`) e cada mensagem ao vivo sem conteúdo/não decifrada. A frase do `/audio` passou a usar `recebidas` (não os contatos) como sinal de "não está recebendo": se `recebidas === 0`, avisa que não recebeu nenhuma mensagem (contatos da agenda não contam) e manda desconectar/reconectar o WhatsApp no Atendente — porque "0 recebidas + N contatos" é exatamente o sintoma de companion que sincroniza a agenda mas não recebe mensagens (conta diferente, ou precisa reconectar). Serve para descobrir, pelo registro, se o furo é no recebimento (o Atendente não vê a mensagem) ou no casamento.
  - **Conferência do envio (0.3.6):** `envio.enviarAudio` devolve `{ bytes, conferencia }`; `mandar` passou a devolver a mensagem enviada. Depois do `sendMessage`, o bot baixa a própria mídia de volta (`downloadMediaMessage` na mensagem enviada) e a frase do `/audio` fala o resultado ("Conferência: N kilobytes enviados e baixei de volta M"). Se não baixar, o furo é no envio/armazenamento (não chegou inteiro ao servidor do WhatsApp — o bot resolve, sem APK); se baixar, a mídia está no servidor e o "áudio indisponível" de quem recebe é do **formato** do OGG/Opus (aí o conserto é no `AudioOpus` do Lançador, que exige APK novo). Diagnóstico para decidir de que lado está o problema antes de mexer no gerador de OGG.
  - **OGG/Opus feito no bot (0.3.7):** o Lançador passou a mandar **WAV** (PCM cru), e o OGG/Opus 48 kHz mono é montado aqui em `bot/src/opus.js` com `opusscript` (Opus puro em JS, roda no Node do Android). Motivo: o codificador Opus do Android (MediaCodec + MediaMuxer) variava por aparelho (ex.: MediaTek) e gerava um OGG que o WhatsApp mostrava como nota de voz mas **não tocava em ninguém** (nem em quem recebe, nem em quem manda) — "áudio indisponível, troque de rede". `opus.js`: `ehWav`/`ehOgg` (reconhece pelos primeiros bytes), `wavParaOggOpus` (reamostra para 48 k, 80 ms de pré-skip de silêncio, quadros de 20 ms, páginas OGG com CRC32/granulepos à mão, OpusHead+OpusTags) e `segundosDoWav`. A rota `/audio` converte WAV→OGG (aceita OGG pronto de Lançadores antigos) e passa `seconds` ao `sendMessage`. **Validado fora do celular** com ffmpeg/ffprobe (decodifica a duração certa) e por `bot/test/opus.test.js`. Precisa do Lançador 2.22 (manda WAV) + bot 0.3.7.
  - **Modo de atendimento (0.3.8) — a Ágata atende no lugar do robô:** ajuste `modo_atendimento` = `robo` (padrão, o menu de sempre) | `agata` (a assistente do Lançador responde cada mensagem) | `recado` (a assistente deixa um recado). Em `assistente.js` `mensagemDoCliente`, depois dos gates de `com_mago`/`pausado`, se o modo != `robo` retorna sem rodar o menu — o bot fica **quieto** (mas o contato continua anotado em `whatsapp.tratar`, então a Ágata acha a conversa). Quem responde é o **Lançador** (classe `Secretaria`), pela notificação do WhatsApp da mesma conta. Endpoints novos em `painel/lancador.js`: `GET /modo` e `POST /modo {modo}` (valida robo|agata|recado, grava o ajuste), `modo` no `/estado`, e `GET /perfil` (resumo: serviços com preço, textos prontos, menus — ≤2500 chars — para a IA da Ágata). O modo entra em `AJUSTES_DO_PERFIL` (`perfil.js`), então viaja no export/import. **O replicar/responder fica no Lançador**, não aqui — o bot só silencia e dá contexto. Testes em `painel.test.js` (modo + /perfil + silêncio do menu). Precisa do Lançador 2.23.
  - Testes: `bot/test/painel.test.js` (rota `/audio` com whatsapp falso; modo de atendimento e /perfil), `bot/test/opus.test.js` (WAV→OGG/Opus) e `bot/test/contatos.test.js` (`resolverPorNome`/`diagnostico` reais com banco `:memory:`, incluindo sobreviver a reabrir o banco).

## Compilar

- **APK:** fluxo `.github/workflows/atendente-apk.yml`, item `atendente-apk`. Roda com push em `atendente/app`, `ferramentas`, gradle ou `novidades.txt`, ou à mão, na `main`. Link direto: `downloads/atendente.apk`, e `downloads/atendente.json` para a atualização.
  - Assinatura fixa da frase `VOZ_FRASE`, com sal `atendente-assinatura-1` e apelido `atendente`.
  - Impressão digital SHA-256 do certificado (conferida no APK 1.0): `dc261861b4c92dfec2d92fcc08138655ca151e009d4cf5274ecc644693cad23e`. Está presa no passo "Pôr o APK em downloads/": com outra chave, o APK não é publicado.
- **Programa:** fluxo `.github/workflows/atendente-programa.yml`, item `atendente-programa`. Roda com push em `atendente/bot/**`: testa, empacota, assina e publica. É o jeito de mudar o bot sem APK novo.
  - Também é "compilar" pela regra do CLAUDE.md: só com a ordem da pessoa.
- **Conferir o Java aqui:** `javac` contra o `android-all.jar`, com um `R` de mentira que só tenha `drawable.ic_notificacao`.

## Riscos ainda não testados no celular

- O node do Termux foi feito para o prefixo dele. Os caminhos que importam estão nas variáveis de ambiente, mas algo pode procurar lá. Se não abrir, o Registro mostra o erro.
- Atalhos (symlinks) em `files/` para a pasta de bibliotecas, por causa do SELinux.
- Envio programado é envio em massa: risco de bloqueio do número com listas grandes.

## Para depois

- Importar o perfil (ou os dados do Mago) como ficha no Atendimento do Lançador: o formato `atendente-perfil` serve para isso. A pessoa disse "vejo isso depois".
- Nome definitivo do app.

## Visual do painel (1.1)

- Todo no `CSS` de `bot/src/painel/html.js`: variáveis de cor para claro e escuro (`prefers-color-scheme`), topo fixo escuro com a marca e o menu em pílulas que rola para o lado, cartões (`.cartao`, fieldset, dl, `ul.lista > li`), botões arredondados, animação de entrada que some com `prefers-reduced-motion`.
- Ícones do menu são emojis dentro de `<span aria-hidden="true">`: o TalkBack lê só o nome.
- Início: `ul.painel` com cartões de resumo (WhatsApp, pedidos novos, perfil, envios ligados), cada um um link inteiro; a cor da borda de cima diz o estado (`bom`, `meio`, `ruim`), e o texto diz o mesmo. As frases que repetiam isso saíram.

## Agenda, lista de espera e comprovante lido (bot, 12/12/2026)
- Tabelas novas: `anotacoes`, `agendamentos` (situação marcado/confirmado/cancelado; `lembrete_enviado` 0 = não manda), `espera` (aguardando/oferecido/atendido/desistiu).
- Ajustes novos: `resumo_horario`, `sumiu_dias`, `lembrete_horas` (0 desliga), `ia_ler_comprovante`.
- A resposta 1/2 do cliente é tratada em `assistente.mensagemDoCliente` antes do menu e do modo Ágata, mas só se o cliente não abriu o menu depois do aviso.
- Horários são lidos por `util.lerQuando` ("14/12 15:00", "amanhã 9h", "segunda 14h"); texto que não entende volta como erro, nunca marca no chute.
- Nada é mandado a cliente sem ação dela, exceto o lembrete de horário que ela mesma marcou e a resposta 1/2.
