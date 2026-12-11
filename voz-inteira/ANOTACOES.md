# Voz Inteira: anotações do projeto

## Resumo (memória rápida)
- **O que é:** ligação de voz entre duas pessoas com som cru e de alta qualidade (Opus até 510 kbps, estéreo, 48 kHz, sem eco/ruído/AGC — cada um vira opção). Quem usa é cega; a outra pessoa também usa leitor de tela.
- **Tecnologia:** fonte em `voz-inteira/web/`, lida direto como assets; controles HTML nativos com rótulo e região `#status`. PC em `voz-inteira/pc/` (Electron + captura em C++). Servidor de nomes em `voz-inteira/nomes/` (Cloudflare Worker + Durable Object).
- **Versão atual:** 2.2. APK no fluxo `voz-inteira-apk.yml` (`voz-inteira-apk`), assinatura fixa derivada de `VOZ_FRASE` (conferir `chave.txt` no artefato antes de publicar); PC `voz-inteira-pc.yml`; nomes `voz-inteira-nomes.yml`.
- **Convenções entre apps:** `../CONVENCOES.md`.

App Android de ligação de voz entre duas pessoas, com som cru e de alta qualidade, como o TeamTalk com tudo desligado: Opus até 510 kbps, estéreo, 48 kHz, sem cancelamento de eco, sem supressão de ruído e sem controle automático de volume (cada um vira opção). Quem usa é cega e usa TalkBack; a outra pessoa também usa leitor de tela. Tudo é controle HTML nativo com rótulo, e cada acontecimento é anunciado em `#status`.

## Como funciona

- **Som:** WebRTC dentro da WebView. `turbinarSdp()` mexe no SDP (o próprio e o recebido): `stereo=1; sprop-stereo=1; maxaveragebitrate=<kbps>; maxplaybackrate=48000; useinbandfec=1; usedtx=0; cbr=0` e `ptime:20`. `ajustarEnvio()` põe `maxBitrate` no envio. O microfone é pedido com `echoCancellation/noiseSuppression/autoGainControl` conforme a configuração (padrão: tudo desligado) e `channelCount` 2.
- **Conexão:** direta entre os celulares, com STUN do Google e da Cloudflare. **Sem TURN** por enquanto: em algumas redes de celular (NAT simétrico, CGNAT) a ligação toca mas não conecta, e o app diz isso. Próximo passo, se acontecer muito: TURN da Cloudflare (precisa de conta e chave dela, gerando credenciais temporárias).
- **Recados (sinalização):** pelo ntfy.sh, grátis e sem conta. Cada pessoa tem um canal secreto (`vi` + 24 letras aleatórias). Envelope JSON `{v, tipo, de, cid, pk, dados?}`; `tipo` é chamada, atendeu, recusou, ocupado, cancelou ou desligou. `dados` (SDP, nome, hora) vai criptografado: ECDH P-256 entre as chaves das duas pessoas, HKDF, AES-GCM, comprimido com deflate. Recados sem segredo (recusou, ocupado, desligou, cancelou) só valem se o `cid` bater com a ligação atual. Recado com mais de 60 s é ignorado. Tamanho típico 1,4 KB (o ntfy aceita 4 KB no corpo; acima disso vira anexo, e o serviço baixa o anexo).
- **Código de contato:** `VOZ1-` + base64url de `{n, id, pk}`. Troca por WhatsApp; colar em "Adicionar contato".

## Onde está cada coisa

- `web/index.html`: interface, criptografia, contatos, ligação. O app lê `web/` direto como assets. Fora do app, `?servidor=http://...` aponta outro servidor de recados (para testes), e a própria página escuta o canal.
- `app/src/main/java/br/vozinteira/app/`:
  - `Escuta.java`: serviço em primeiro plano (tipo remoteMessaging; durante a ligação, também microphone) que lê `https://ntfy.sh/<meuId>/json` em fluxo contínuo, reconecta com espera crescente e `since=<último id>`. Com o app fechado, uma chamada vira notificação de chamada (tela cheia, Atender e Recusar), com o toque do celular em repetição e vibração; para em 50 s ou quando chega cancelou. Com o app aberto, repassa para `window.sinal()`. Também manda recados (POST).
  - `Acao.java`: botão Recusar da notificação (manda recusou sem abrir o app).
  - `Inicio.java`: religa a escuta quando o celular reinicia ou o app é atualizado.
  - `MainActivity.java`: WebView em `https://voz.local/`, permissão de microfone para a WebView, ação vinda da notificação (`acaoInicial`, `acaoDoAndroid`).
  - `Ponte.java`: `configurar(meuId, contatos)`, `pendentes()`, `enviar()`, `tocar()`, `emLigacao()`, `modoAudio('musica'|'chamada')`, `altoFalante()`, bateria, colar, copiar, compartilhar.

## Ligação longa (versão 1.1)

Ela relatou queda perto dos 40 minutos. O que mudou:
- `Escuta.mudarLigacao` segura o processador (PARTIAL_WAKE_LOCK, 6 h) e o wi-fi (WifiLock de baixa latência) durante a ligação, e avisa a página quando a rede muda (`window.redeMudou('voltou'|'perdeu')`).
- Bug corrigido: com a tela apagada durante a ligação, os recados iam para a fila e não chegavam à página. Agora, em ligação, vão direto.
- A página não encerra mais quando a conexão falha: quem ligou faz reinício de ICE e manda `renegociar` (SDP cifrado); quem atendeu responde `renegociado`; se quem atendeu perceber primeiro, manda `reconectar`. Repete a cada 8 s, desiste em 60 s.
- `onRenderProcessGone`: se o Android matar a WebView, a Activity se recria e guarda quando e por quê (`Android.paginaMorreu()`). Prioridade do renderizador em IMPORTANT.
- Registro: `L.registro` (estados, rede, reconexões, medida a cada 30 s quando há perda), salvo em `voz.ultima` no fim e em `voz.emAndamento` durante (para quando o app é fechado no meio). Botão "Detalhes da última ligação" lê em voz alta.
- Se cair de novo: pedir o texto dos detalhes, se estava no wi-fi ou dados, tela apagada, marca do celular. Sem TURN, uma rede que bloqueie o caminho direto depois de mudar de IP ainda derruba.

## Áudio, Bluetooth e TalkBack (versão 1.2)

Relato: com fone Bluetooth, ao mexer no TalkBack a voz da ligação travava e o TalkBack ia para o alto-falante.
Causa provável: a WebView põe o Android em MODE_IN_COMMUNICATION ao abrir o microfone; nesse modo, sem SCO, a política de áudio manda voz e acessibilidade para auricular/alto-falante (no modo normal, a estratégia de telefone usa A2DP).
- `Som.java`: guarda o modo escolhido durante a ligação, reaplica a cada 1,5 s, no OnModeChangedListener (31+) e quando um fone conecta/desconecta. Conta as correções (`Android.correcoesDeAudio()`, vai para o registro).
- Microfone: "celular" (padrão, modo normal, fone BT em A2DP) ou "fone" (MODE_IN_COMMUNICATION + setCommunicationDevice SCO/BLE; antes do 31, startBluetoothSco). Fone BT com microfone é sempre som de chamada (HFP) nos dois sentidos: limite do Bluetooth clássico. Fone com fio: o Android escolhe o microfone dele sozinho, a WebView não deixa forçar.
- Depois de trocar o caminho, a página pega um microfone novo e faz `replaceTrack` (`reabrirMicrofone`), sem derrubar.
- O `<audio>` da ligação volta a tocar se o sistema pausar.
- Bateria: `Android.bateria()` no começo e no fim; aparece nos detalhes da última ligação.
- Compartilhamento de tela (imagem): não feito; ela escolheu compartilhar o som (versão 1.3, abaixo).

## Compartilhar o som de outros apps (versão 1.3)

- `Partilha.java`: MediaProjection + AudioPlaybackCaptureConfiguration (Android 10+), usos MEDIA/GAME/UNKNOWN, `excludeUid(myUid)` para não devolver a voz da outra pessoa. AudioRecord 48 kHz estéreo 16 bits, pedaços de 40 ms em base64 por WebMessagePort (`postWebMessage("partilha", [porta])`).
- Escuta vira primeiro plano também do tipo mediaProjection (`Escuta.compartilhando`) ANTES de `getMediaProjection` (obrigatório no 14). No 14+, o pedido usa `createConfigForDefaultDisplay` (tela inteira; com um app só, o som dos outros não vem).
- Página: `partilha-worklet.js` (fila com pré-carga de 3 pedaços, atraso máx. ~400 ms) → ganho (select de volume) + microfone → MediaStreamDestination estéreo → `replaceTrack`. Parar devolve a faixa do microfone. `reabrirMicrofone` durante a partilha troca só a fonte da mistura. Em 8 s, avisa se não chegou nada ou se chegou silêncio (app que bloqueia captura).
- Não passam: VOICE_COMMUNICATION (outros apps de ligação), ACCESSIBILITY (TalkBack), notificações/toques, apps com `allowAudioPlaybackCapture=false` ou alvo < 29, e conteúdo com DRM.

## Assinatura fixa (versão 1.3.1)

- Segredo do repositório `VOZ_FRASE` (frase que só ela sabe, 20+ caracteres). O fluxo roda `ferramentas/chave_assinatura.py`: scrypt da frase → sorteio HMAC → primos RSA 2048 gerados no próprio script (não depende de como a biblioteca sorteia) → certificado com datas e número de série fixos. Mesma frase = mesmo certificado (conferido com cryptography 43 e 50). A chave só existe no runner, apagada no fim.
- O artefato traz `chave.txt` com a impressão digital SHA-256 do certificado, ou o aviso de que saiu com a chave de depuração (sem o segredo).
- A sessão do Claude não consegue gravar segredos (o proxy bloqueia /actions/secrets): quem cria é ela, em Settings > Secrets and variables > Actions.
- Certificado da chave fixa (SHA-256): `0315565991c5c3232fb0ce45a07efa18c131fe78d94e969f32cb98abfa15e470`. Se `chave.txt` vier com outro, a frase mudou: não publicar e avisar.
- A partir da primeira versão com a chave fixa, as próximas instalam por cima. A troca de depuração para fixa exige desinstalar uma última vez.

## Cópia de segurança (versão 1.4)

- Tela `tela-copia`, botão "Cópia de segurança" no início. Guarda `{v, quando, eu, contatos, config}` (inclui a chave privada: é a identidade) trancado com senha: PBKDF2-SHA-256, 600 mil voltas, sal 16 + iv 12 + AES-GCM. Texto do arquivo: uma frase explicando (data e número de contatos, sem nomes) + `VOZCOPIA1.` + base64url.
- Guardar: `Android.guardarArquivo(nome, texto)` (ACTION_CREATE_DOCUMENT, a pessoa escolhe Downloads, Drive...; resposta `window.arquivoGuardado(erro)`) ou `Android.mandarTexto` (compartilhar). Trazer: `Android.abrirArquivo()` (ACTION_OPEN_DOCUMENT, `*/*`, até 512 KB; `window.arquivoAberto(texto, erro)`) ou colar.
- Ao trazer: identidade da cópia volta (mesmo `id` e chaves, então os contatos não trocam códigos), contatos da cópia + os que só existem no celular, configurações da cópia. Se a identidade atual for outra e houver contatos que não estão na cópia, pede confirmação (quem recebeu o código novo vai precisar do antigo). Recarrega a página; o aviso vai por `voz.avisoInicial`. Bloqueado durante ligação.
- `voz.copiaEm` e `voz.copiaContatos`: a tela avisa quando os contatos mudaram depois da última cópia.
- Também nesta versão: "Bem-vindo" virou "Boas-vindas" (não supor gênero).

## Windows e mesmo código em dois aparelhos (versão 1.5)

- `pc/`: programa de Windows em Electron (33.2.1, electron-builder 25.1.8, instalador NSIS de um clique, por usuário). A página é a mesma `web/` (copiada para `pc/web` na compilação), servida em `app://voz/`. `preload.js` cria o mesmo objeto `window.Android` (com `plataforma()` = `'pc'`; na página, `PC`). `main.js` faz o papel do serviço Escuta: lê `ntfy.sh/<id>/json` com a janela escondida (janela fechada vira bandeja, `backgroundThrottling: false`), abre com o Windows (`--oculto`), toca (toque no preload, notificação, janela na frente), atalhos globais Ctrl+Alt+Shift+V (abrir), +A (atender) e +R (recusar, só enquanto toca), arquivos da cópia por diálogo do Windows. Estado da escuta em `userData/escuta.json`.
- Som do computador: `pc/captura/captura.cpp` (MSVC, CMake) usa a captura por processo do Windows (AUDIOCLIENT_ACTIVATION_TYPE_PROCESS_LOOPBACK, EXCLUDE_TARGET_PROCESS_TREE com o PID do processo principal do Electron): entra NVDA, música, vídeo; não entra o áudio do próprio Voz Inteira (o serviço de áudio do Electron é filho dele). PCM 48 kHz estéreo 16 bits na saída padrão; "OK" ou "ERRO: ..." na de erro. O `main.js` corta em pedaços de 40 ms e manda em base64 pelo mesmo canal (MessagePort) da partilha do Android, então a mistura da página é a mesma. Precisa do Windows 11 (ou build 20348+); sem isso, vai só a imagem.
- Imagem da tela: toda ligação abre um canal de vídeo vazio (`L.video`, transceiver `sendrecv`; quem atende põe `sendrecv` antes de responder). Compartilhar é só `replaceTrack` (sem renegociar). `setDisplayMediaRequestHandler` entrega a tela principal. Recado cifrado `tela` `{ligada, som}` avisa quem recebe; a imagem aparece em `#ch-tela-remota` (celular ou PC). App antigo do outro lado: sem canal de vídeo, vai só o som.
- Mesmo código em dois aparelhos: `AP` (número do aparelho, `voz.aparelho`, fora da cópia). Ao atender ou recusar, a página manda ao PRÓPRIO canal `atendidaAqui`/`recusadaAqui` `{de: meu id, cid, ap}`; os outros aparelhos encerram o toque daquele `cid` ("Atendida/Recusada no outro aparelho"). No Android, `Escuta.receber` trata isso com o app fechado e `Acao` (Recusar da notificação) também avisa. Quem liga, ao receber `recusou` ou `ocupado`, manda `cancelou`, para todos os aparelhos da pessoa pararem.
- PC na tela de configurações: escolha de microfone (`CFG.micPc`, deviceId exato, cai para o padrão se falhar) e de saída (`CFG.saidaPc`, setSinkId); esconde as opções do Android (`#cf-android`).
- Fluxo `voz-inteira-pc.yml` (windows-latest): compila a captura, monta o instalador e publica na release `voz-inteira-pc` (link fixo `releases/download/voz-inteira-pc/VozInteira-instalar.exe`). Sem assinatura de código: o Windows mostra o aviso do SmartScreen na primeira vez.
- Não testado aqui: nada do Windows de verdade (bandeja, notificação, atalhos, captura de som, foco ao tocar). A página foi testada no Chromium com o objeto Android falso de PC (`teste-pc.js`): dois aparelhos com o mesmo código, um atende e o outro para, tela chegando com imagem, só imagem quando o som falha.

## Toque no Windows (versão do PC, sem mudar o APK)

- Configurações → "Toque das ligações" (só aparece no PC): toque do próprio app (campainha sintetizada), Ring01–Ring10 de `%WINDIR%\Media` (só os que existem) ou arquivo próprio.
- "Escolher um arquivo de som meu" abre a janela do Windows (mp3, wav, ogg, opus, m4a, aac, flac, webm; até 30 MB). O app copia para `userData/toque-meu<ext>`; o nome fica em `escuta.json` (`toqueMeu`).
- O app serve os sons por `app://voz/som/windows/RingNN.wav` e `app://voz/som/meu`. A escolha fica em `CFG.toquePc` (localStorage). Se o arquivo falhar ao tocar, volta para o toque do app.
- "Ouvir o toque" liga e desliga a prévia; não funciona durante ligação; para ao sair das configurações ou quando chega chamada.

## Nome de usuário (versão 1.6)

- **Servidor de nomes:** `nomes/nomes.js`, um Cloudflare Worker com um Durable Object (classe `Nomes`, um só objeto "todos") que guarda tudo no SQLite dele, no plano grátis. Troquei o D1 por isso para o token precisar só do modelo pronto "Edit Cloudflare Workers" (o D1 pedia uma permissão a mais, montada à mão, e o painel da Cloudflare é ruim com TalkBack). `banco(ctx)` imita o jeito do D1 (prepare/bind/first/run/batch). Guarda só nome → {exibir, id do canal, pk da conversa, sk de assinatura}. Sem senha nem e-mail: o dono prova com assinatura ECDSA P-256 (`EU.assina`, gerada na primeira vez e levada na cópia de segurança).
  - `GET /nome/<nome>` procura pelo "esqueleto" (sem `._-`, `0→o`, `1` e `i→l`, `rn→m` etc.), então "bia costa", "@biacosta" e "Bía.Costa" acham o mesmo.
  - `POST /registrar` `{nome, exibir, id, pk, sk, quando, assinatura}` assina `voz-nomes-1\nregistrar\nnome\nexibir\nid\npk\nsk\nquando`. A mesma sk só tem um nome: trocar larga o anterior.
  - `POST /apagar` `{nome, quando, assinatura}` assina `voz-nomes-1\napagar\nnome\nquando`.
  - Nome largado fica reservado para a mesma sk por 30 dias. Nomes reservados (admin, suporte, vozinteira…) e parecidos com existentes são recusados.
  - Limites por endereço: 40 buscas a cada 10 min, 10 escritas por hora (tabela `limites`, no mesmo SQLite). Relógio do aparelho precisa estar a menos de 10 min da hora certa.
- **Publicar:** fluxo `voz-inteira-nomes.yml` (roda em push em `voz-inteira/nomes/**` ou à mão). Precisa só do segredo `CLOUDFLARE_API_TOKEN`, feito com o modelo "Edit Cloudflare Workers" (usa Workers Scripts Edit e Account Settings Read). Acha a conta, cria o subdomínio workers.dev se faltar e publica; as tabelas o objeto cria sozinho. O endereço sai no log e no resumo (`ENDERECO_DO_SERVIDOR_DE_NOMES=`).
- **No app:** `NOMES_PADRAO` em `web/index.html` tem o endereço (hoje `https://voz-inteira-nomes.vozinteira-5b829372.workers.dev/`, na conta Cloudflare dela) (vazio = recurso desligado; `?nomes=` troca para testes). Configurações → Nome de usuário (registrar, trocar, largar). Adicionar contato virou tela própria: procurar pelo nome ou colar código.
- **Pedido de contato:** ao adicionar pelo nome, o app manda `pedido` (cifrado: nome e usuário). Quem recebe vê "Pedidos de contato" no início: Aceitar (salva e manda `aceito`), Recusar, Bloquear. Se a pessoa já era contato, responde `aceito` sozinho.
- **Bloqueio:** `voz.bloqueados` (vai na cópia). Bloqueados são ignorados na página; `Android.regras({bloqueados, estranhos})` leva a lista ao serviço do Android (`Escuta`) e ao programa do Windows, que não tocam nem guardam pedido. Com "aceitar estranhos" desligado, o serviço responde `recusou` sozinho. Pedido com o app fechado vira notificação genérica (o conteúdo é cifrado).
- **Número de segurança:** SHA-256 de `voz-seguranca-1|` + as duas pk em ordem; 20 algarismos em 4 grupos de 5, com espaço entre os algarismos para o TalkBack ler um por um. "Conferimos" guarda a pk conferida; se a chave mudar, volta a "não conferido". "Buscar de novo pelo nome de usuário" atualiza id e pk de um contato.
- **Testar aqui:** em `nomes/`, `npx wrangler dev` (apague `.wrangler/` para zerar); a página com `?nomes=http://127.0.0.1:8787/`.

## Cópia no servidor e nome abandonado (versão 1.7)

- **Servidor:** colunas novas `visto` e `copia` (o objeto faz `ALTER TABLE` sozinho). `POST /guardar {nome, copia, quando, assinatura}` assina `voz-nomes-1\nguardar\nnome\n<sha256 hex da cópia>\nquando`; cópia vazia apaga; até 150 mil caracteres, formato `VOZCOPIA1.…`. `GET /copia/<nome>` devolve a cópia trancada (limite 10 por hora por endereço). `POST /vivo` assina `voz-nomes-1\nvivo\nnome\nquando` e atualiza `visto`. Trocar de nome leva a cópia junto; largar apaga.
- **Abandono:** nome sem `visto` (ou `atualizado`) há 180 dias pode ser registrado por outra chave; a cópia some junto. Para testar aqui: `npx wrangler dev --var ABANDONO_TESTE_MS:4000`.
- **App:** Cópia de segurança → "Cópia automática no servidor de nomes" (senha de pelo menos 14 letras; o texto explica o risco de quem souber o nome baixar a cópia trancada e tentar adivinhar a senha). Guarda `voz.copiaServidor = {sal, chave (PBKDF2 já derivada), marca, em, erro}`; `salvarTudo` agenda envio em 6 s se o conteúdo (eu, contatos, config, bloqueados) mudou. Mesmo formato da cópia em arquivo: `abrirCopia(copia, senha)` abre as duas. "Trazer a cópia do servidor": nome de usuário + senha, junta como a cópia de arquivo (`aplicarCopia`) e já deixa a cópia automática ligada.
- **Sinal de vida:** ao abrir o app, no máximo a cada 3 dias (`voz.vivoEm`). Se o servidor responder 403/404, o nome não é mais desta chave: o app limpa `EU.usuario`, desliga a cópia no servidor e avisa.

## TURN da Cloudflare (versão 1.8)

- O servidor de nomes também entrega senha de TURN: `GET /turn` → `{iceServers, ate}`. Ele pede à Cloudflare (`POST https://rtc.live.cloudflare.com/v1/turn/keys/<TURN_KEY_ID>/credentials/generate-ice-servers`, `Authorization: Bearer <TURN_KEY_API_TOKEN>`, `{"ttl":172800}`, o máximo de 48 h), guarda na memória por 1 hora e entrega a mesma para todos. Limite: 30 pedidos por hora por endereço. Sem chave, responde 404 e o app segue só com STUN.
- Chave: segredos do Worker `TURN_KEY_ID` e `TURN_KEY_API_TOKEN`. O fluxo `voz-inteira-nomes.yml` copia dos segredos do GitHub de mesmo nome (aceita também `TURN_API_ID` e `TURN_API_KEY`, os nomes que ela cadastrou); sem eles, tenta criar pela API (`POST /accounts/<conta>/calls/turn_keys`, precisa da permissão Realtime no token, que o token atual não tem). Criar à mão: painel, Realtime, TURN Server (`https://dash.cloudflare.com/?to=/:account/realtime/turn`).
- Custo: 1.000 GB grátis por mês de saída (TURN e SFU juntos), depois US$ 0,05 por GB. A 510 kbps, uma ligação inteira por TURN gasta uns 230 MB por hora por pessoa recebendo.
- App: `prepararTurn(ms)` pede junto com o microfone (espera no máximo 3 s) e guarda em `voz.turn` até faltar 6 h para vencer; `servidoresIce()` junta STUN + TURN. O caminho direto continua tendo preferência (política `all`); "Como está a ligação" diz quando o som passa por servidor no meio. Teste aqui: `wrangler dev --var TURN_KEY_ID:x --var TURN_KEY_API_TOKEN:y --var TURN_API_TESTE:http://127.0.0.1:8830` com um servidor falso.

## TURN mais firme (versão 2.2)

- Com o TURN ligado no servidor (`TURN respondeu 200` no resumo do fluxo de nomes), a ligação ainda tocava e não conectava. Duas mudanças: `juntarCaminhos` espera o primeiro caminho de reserva (`relay`) aparecer, até 8 s quando há TURN (3 s sem TURN), e registra quantos caminhos de cada tipo foram no recado (`caminhos: N locais, N pela internet, N pelo servidor de reserva`). E se a conexão falha antes de conectar, `tentarPelaReserva()` busca a senha do TURN de novo (`prepararTurn(ms, true)`), troca a conexão para `iceTransportPolicy: 'relay'` e refaz o caminho uma vez (dá 25 s); só depois encerra.
- O fluxo de nomes agora põe `::notice::TURN respondeu <código>` com os endereços (sem as senhas) nas anotações da execução, que a sessão do Claude consegue ler pela API.
- Não testado com duas redes de celular de verdade.
- Desde a 2.2 o fluxo `voz-inteira-apk.yml` põe o APK em `downloads/voz-inteira.apk` sozinho (só com a chave fixa) e escreve a impressão do certificado nas anotações. Certificado da chave fixa: SHA-256 `0315565991c5c3232fb0ce45a07efa18c131fe78d94e969f32cb98abfa15e470`.

## Volume e configurações na ligação (versão 1.9)

- `CFG.volume` (padrão 100, de 5 a 100): `$('som').volume`, só a voz da outra pessoa. Dois selects com a classe `vol-voz`: `ch-volume` na tela da ligação (rótulo "Volume da voz de <nome>") e `cf-volume` nas configurações; os dois andam juntos e vão na cópia (está no CFG). Só abaixa: subir acima de 100% pediria Web Audio no caminho do som, que no Android pode mexer na rota de áudio.
- "Configurações, sem desligar" (`b-config-ligacao`) abre `tela-config` com a ligação andando; `cf-em-ligacao` avisa. Voltar (botão ou o voltar do Android) leva à ligação, com foco no botão. Se a ligação acabar ali, a tela fica e o Voltar vai ao início.
- O que vale na hora: processamento do microfone e estéreo (`reabrirMicrofone`), saída (`Android.modoAudio`, mostra ou esconde o alto-falante, desliga o viva-voz), microfone do fone (`trocarMicrofone`). Qualidade: `ajustarEnvio` muda o `maxBitrate`; baixar vale na hora (medido: 64 kbps), mas o teto é o `maxaveragebitrate` do SDP do começo (`L.kbpsInicio`), então subir além dele só na próxima ligação. Renegociar para subir ficou para depois, se ela pedir.

## Instalar por cima no Windows (versão 2.1)

- O instalador é de um clique: não tem telas, instala em segundos e abre o programa. Para quem usa leitor de tela, parecia que "só abria o Voz Inteira".
- Dois problemas resolvidos: (1) a versão do programa ficava sempre 1.8.0, então não dava para saber se atualizou. Agora o fluxo põe a versão do Android + número da compilação (`npm pkg set version=2.1.<run>`); a página mostra a versão em Configurações (`Android.versao()`, nos dois) e avisa "Voz Inteira atualizado para a versão X" na primeira abertura depois de atualizar (`voz.versao`). (2) `pc/instalador.nsh` (`customInit`) mata o "Voz Inteira.exe" antes de instalar: o programa antigo fica perto do relógio e, se continuasse aberto, segurava os arquivos, e o novo, pela trava de instância única, só mostrava a janela do antigo.
- Não testado no Windows de verdade.

## Conversa por mensagem (versão 2.0)

- **Onde fica:** só nos aparelhos (`localStorage['voz.conversas']` = `{contatoId: [{id, eu, t, texto, estado enviando|enviada|entregue|falhou, lida}]}`, até 3000 por contato; se a memória encher, corta as longas pela metade) e na cópia de segurança (arquivo: tudo; servidor: corta por contato até caber em 148 mil letras; as conversas só disparam a cópia no servidor a cada 10 min).
- **Mandar:** recado `msg` `{v, tipo:'msg', de, cid: id da mensagem, pk, dados: cifrar(pk dele, {t, texto, id})}`, pelos dois caminhos ao mesmo tempo: ntfy (na hora, guarda 12 h) e `POST /caixa {para, msg, env}` do servidor de nomes (guarda 30 dias). Basta um dar certo para "Enviada". Cópia `msgMinha` trancada com a minha própria chave (`cifrar(EU.publica, {…, para})`, com `ap`) vai ao meu canal e à minha caixa, para o meu outro aparelho. Até 2000 letras (o ntfy aceita 4 KB no corpo).
- **Receber:** só de contatos com a mesma pk. Repetida (mesmo id) é ignorada. Confirma com `recebida` `{ids}` (cifrado, só pelo ntfy, juntando em 1,5 s) → "Entregue" do outro lado. Sem recibo de leitura.
- **Caixa postal** (`nomes/nomes.js`): tabela `caixa (seq, para, msg, env, quando, UNIQUE(para,msg))`; `GET /caixa/<canal>?desde=N` devolve até 200 por vez com `mais`. Não apaga ao entregar (celular e computador leem a mesma caixa; cada um guarda `voz.caixaDesde`); some com 30 dias ou quando passa de 2000 por caixa. Endereço = canal da pessoa (o mesmo segredo do ntfy). Limites por endereço: 300 escritas e 300 leituras por hora. O servidor vê quem manda para quem, quando e o tamanho; não vê o texto.
- A página lê a caixa ao abrir, ao voltar para a frente e a cada 5 min. Aparelho que nunca leu a caixa trata o que vier como histórico (marca lido e avisa quantas trouxe).
- **Android:** `Escuta` deixa passar mensagem do chat mesmo com mais de 2 min (o resto continua descartado). Com a página na frente ou em ligação, entrega na hora e a página chama `Android.notificarMensagem` (só avisa se `!visivel`, com o texto). Com a página fechada, guarda na fila e mostra "Mensagem de <nome>, abra para ler" (o serviço não tem a chave); se a página existe em segundo plano, chama `processarPendentes()` e ela troca o aviso por um com texto (mesmo número de notificação por contato, `setOnlyAlertOnce`). Canal "mensagens", importância alta, conteúdo privado na tela bloqueada. Tocar abre a conversa (`acao: 'conversa'`).
- **Windows:** `main.js` deixa passar o chat atrasado; `notificarMensagem` → aviso do Windows se a janela não estiver em foco; clicar abre a conversa.
- **Telas:** `tela-conversa` (lista de botões, mais nova por último; tocar abre opções: copiar, mandar de novo, apagar só daqui; "Mostrar mensagens anteriores" de 50 em 50), `b-novas` no início, contagem no nome do contato, `b-conversa` no contato, `b-ch-conversa` na ligação. Mensagem chegando com a conversa aberta é acrescentada sem redesenhar (o foco não pula) e lida em voz alta.
- **Testado aqui** (`teste-chat.js`, wrangler dev + ntfy falso + 3 páginas): mandar, entregue, resposta com conversa aberta, opções, outra pessoa fora e ntfy esquecido (veio pela caixa), segundo aparelho (histórico + cópia das minhas), cópia de segurança. **Não testado:** notificação real no Android e no Windows, página em segundo plano trocando o aviso, limites do ntfy.sh com muita mensagem.

## Testes aqui

Servidor de recados falso em Node no formato do ntfy e duas páginas no Chromium com microfone simulado (`--use-fake-device-for-media-stream`): liga, atende, mede (507 a 511 kbps, Opus estéreo 48 kHz, conexão direta), silencia, desliga, recusa. O que só o celular testa: toque com o app fechado, notificação, economia de bateria, modo de saída do som, microfone sem processamento de verdade.

## Dúvidas para conferir no celular

- Se o Chromium da WebView liga o modo de comunicação do Android sozinho ao abrir o microfone (isso pode baixar a qualidade da saída em alguns aparelhos). O app força o modo normal depois que conecta, quando a saída é "como música".
- Se o microfone sai mesmo sem processamento (alguns aparelhos aplicam efeitos próprios).
- Com o celular parado e a tela apagada (Doze), o Android corta a rede do app se ele não estiver liberado da economia de bateria. O app avisa e tem o botão para liberar.

## Publicar

- Cópia diária no repositório privado `elliphas/apps` (fluxo "Copiar do repositório original"; o trabalho é feito no original), com o segredo `VOZ_FRASE` cadastrado lá também. Os fluxos de APK só rodam por push nas pastas do app (o disparo manual só vale para fluxos que estão na `main`). Conferir o certificado no `chave.txt` dos dois lados. O Actions de lá precisou ser ligado à mão na primeira vez (aba Actions do repositório).

Suba `versionCode`/`versionName` em `app/build.gradle` (última: 1, 1.0). Push. O fluxo `voz-inteira-apk.yml` compila (item `voz-inteira-apk`). Baixe o APK e ponha em `downloads/voz-inteira.apk` para ela ter o link direto. Mesma limitação dos outros apps: chave de depuração nova a cada compilação; para atualizar, desinstalar antes. Ao desinstalar, o código da pessoa muda (identidade nova), e os contatos precisam trocar códigos de novo.

## Ideias para depois

- TURN (Cloudflare) para as redes que não conectam direto.
- Gravar a ligação.
- Mostrar e escolher o dispositivo de entrada (microfone USB, interface de áudio).
