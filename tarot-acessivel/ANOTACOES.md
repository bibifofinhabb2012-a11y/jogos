# Ânima: anotações

## Resumo (memória rápida)
- **O que é:** tarot virtual (nome mudou de "Tarot Acessível" para "Ânima" na 1.8; pasta, pacote e fluxo seguem com o nome antigo). Tiragens viram imagem reta e alinhada para mandar ao consulente; baralhos próprios por foto; embaralhar sacudindo. Link da mesa para o consulente (Cloudflare Worker `anima-mesa`).
- **Tecnologia:** fonte em `tarot-acessivel/web/`, lida direto como assets. Perfis de oraculista, abertura e aparência em `web/anima.js`. Desde a 1.29, Ajustes é um menu de categorias. PC em `tarot-acessivel/pc/` (Electron); versão Tauri em teste em `pc-tauri/` (separada até ser aprovada).
- **Versão atual:** 1.45 (Mesa, Carta, Perfis, Baralho e Material: botões soltos viraram "Ações"/"Adicionar" num popup `<dialog>`; corrigido bug de `dialogoAberto` não zerar na hora ao fechar um popup à mão, travando o botão Voltar logo em seguida). Antes dela, a 1.44 (telas de Ajustes e Nova consulta recolhidas em `<details>`/popup; checkbox e slider dourados; "Mostrar as imagens já abertas" corrigido e ligado por padrão). Antes dela, a 1.43 (tira `<main>` e `role="status"` que o TalkBack falava em inglês; texto do contador de oráculos da tela Nova consulta unificado). Antes dela, a 1.42 (Consultar e Jogar agora, mesa da consulta, arquivo do consulente com recados) (visual comum em `web/visual.css` e `visual.js`; imagens de roda com peças em `roda-comum.js`) (a lista por versão está em `HISTORICO.md` e `CONTEXTO.md`; as seções abaixo vão até a 1.29). **Sinastria** (1.37, melhorada na 1.39): `web/sinastria*.js` (motor, textos, temas, imagens, tela e PDF); **Mapa astral**: `web/mapa*.js`. APK no fluxo `tarot-acessivel-apk.yml` (`tarot-acessivel-apk`), assinado por `VOZ_FRASE` (`downloads/tarot-acessivel.apk`); PC `anima-pc.yml`; mesa `anima-mesa.yml`.
- **Runas e I Ching (código de 13/12/2026, ainda sem versão publicada):** `web/runas.js` e `web/runas-dados.js` (baralhos `runas` e `runas-novo`, `significadoDaCarta`, `naoInverteCarta`), imagens em `web/runas/` e `web/runas-novo/` geradas por `ferramentas/gerar_runas.py` a partir de `RUNAS-RASCUNHO.md`. `textoPosicao` em `app.js` junta o significado da runa ao nome (fala e lista da mesa). I Ching em `web/iching.js` e `web/iching-dados.js`; a tela `iching` liga o sensor no modo embaralhar e `window.sacudida` repassa a `icSacudida`.
- **Convenções entre apps:** `../CONVENCOES.md`.

Tarot virtual para quem atende com leitor de tela (TalkBack). Pedido: só as imagens das cartas com os nomes, sem significado nem palavra-chave; tiragens organizadas para virar uma imagem reta e alinhada que se manda ao consulente (as fotos de cartas físicas saíam tortas); baralhos próprios fotografados com ajuda de quem enxerga; embaralhar sacudindo o celular, com botão para parar e travar.

## Histórico por versão

O que mudou em cada versão está em `tarot-acessivel/HISTORICO.md` (fora deste arquivo, para economizar contexto). Não leia inteiro: ache a versão ou o assunto com `grep -n '^## ' tarot-acessivel/HISTORICO.md` e leia só essa seção (`offset` e `limit`). Os fatos de hoje estão neste arquivo e no Resumo; o histórico só explica o porquê.

## Onde está cada coisa

- `web/index.html` (telas e estilo), `web/app.js` (toda a lógica), `web/dados.js` (nomes das cartas, modelos de baralho, desenho das tiragens). O app lê `web/` direto como assets, servido em https://tarot.local/.
- `web/rws/`: Rider-Waite-Smith (1909, Pamela Colman Smith, domínio público; ela morreu em 1951). Escaneamentos 350x600 do repositório metabismuth/tarot-json (MIT), vindos de data.totl.net. Atenção: são da edição U.S. Games de 1971 (há um "© 1971 U.S. Games" minúsculo no canto; as cores são dessa edição). Se ela quiser a versão sem dúvida de direito autoral, trocar pelos escaneamentos "Roses & Lilies" de 1909 do Wikimedia Commons (o Wikimedia devolveu 429 para esta máquina; dá para baixar pelo GitHub Actions). Os arquivos: m00–m21 maiores, w Paus, c Copas, s Espadas, p Ouros, 01–14 (11 Valete, 12 Cavaleiro, 13 Rainha, 14 Rei).
- `web/lenormand/` (versão 1.1): Petit Lenormand francês do fim do século XIX, BnF Gallica btv1b10529584r, pelo Wikimedia Commons (domínio público). l01–l36 na ordem tradicional (1 Cavalier … 36 Croix); frentes = imagens ímpares do escaneamento (01, 03 … 71), 516x760. Tem nome, número e um texto de significado em francês impressos na carta. Nomes em português = `CIGANO_36` (Monsieur = O Cigano, Dame = A Cigana).
- `web/lenormand-limpo/` (versão 1.2): o mesmo Lenormand com o texto de significado apagado e o número reescrito (Liberation Serif Bold), feito por `ferramentas/limpar_lenormand.py` a partir dos escaneamentos de 900 px (branch `imagens-candidatas`). Como apaga: acha a linha direita do quadro de naipe (coluna mais escura entre 42% e 62% da largura), a moldura direita e a de cima; o bloco de texto são as faixas de linhas com tinta seguidas (buraco < 3% da altura); apaga os pedaços pequenos de tinta escura e sem cor (as linhas longas da moldura ficam) e, numa segunda passada, marcas de lápis da biblioteca (mais claras, finas e altas); preenche com o papel em volta (convolução normalizada, sigma 14) e um pouco de grão. Conferido carta por carta; na 34 ficou um risco quase invisível junto da linha. O nome em francês embaixo (CAVALIER etc.) continua. É o padrão (`CFG.semTexto[baralho]`, liga e desliga na tela do baralho); `pastaSemTexto` em `EMBUTIDOS`.
- `web/sibilla/` (19/12/2026): Sibilla Italiana de 52 cartas, arte própria da dona (gerada por ela, sem direitos de terceiros), vinda de um PDF de 52 páginas (1024x1536) e reduzida para 512x768 JPEG q82 (6,2 MB). `s01`–`s52` em ordem: Copas, Paus, Espadas, Ouros, de Ás a Rei (nomes em `SIBILLA_52`, dados.js; o nome impresso na carta em italiano, depois valor e naipe). As cartas 11 e 12 se chamam as duas "L'Amante" (Valete e Dama de Copas), por isso o valor entra no nome. O canto da carta 11 traz "F" em vez de "J" (detalhe da arte). `sibilla` também está em `PASTAS` de `mesa/mesa.js` (o link da mesa só mostra a Sibilla depois de publicar o Worker e de as imagens estarem na `main`).
- Baralhos embutidos em `EMBUTIDOS` (dados.js): id, pasta das imagens, proporção. Nomes mudados em `localStorage['tarot.nomesEmbutidos']` ({baralho: {carta: nome}}); a 1.0 usava `tarot.nomesRWS`, lido na primeira vez.
- Imagens do Wikimedia: fluxo `commons-imagens.yml` (o Commons dá 429 nesta máquina). `.github/commons/buscar.py` lista e baixa miniaturas de tudo que achar com o termo (`BUSCA`) na branch `imagens-candidatas`; `baixar.py` baixa em 900 px os baralhos escolhidos. Lá ficou também um Lenormand alemão (Ensslin & Laiblin, Reutlingen, btv1b105433047), sem texto, bonito, mas com cartas fora do padrão (gato, aperto de mãos; sem cruz nem coração).
- Java (`app/src/main/java/br/tarotacessivel/app/`):
  - `Cofre` (1.50): bloqueio do diário (hash PBKDF2 por perfil, contagem de erros, `BiometricPrompt`). `Copia.diarioFazer`/`diarioLer`/`diarioConteudo`: cópia só do diário em `.json`. Página: `web/diario-bloqueio.js` e `web/diario-juntar.js`.
  - `MainActivity`: WebView, serve `/meus/ID/CARTA.jpg` de `files/baralhos/`, câmera (`ACTION_IMAGE_CAPTURE` com FileProvider; o app não pede a permissão CAMERA de propósito, porque declarar a permissão obriga a pedir para usar a câmera de outro app), galeria (várias fotos), abrir .zip, recebe .zip por compartilhar/abrir com.
  - `Sacudir`: acelerômetro linear (ou o comum menos a gravidade). Acima do limiar (sensibilidade 1/2/3 = 7/4,5/2,6 m/s²), no máximo a cada 140 ms, chama `window.sacudida(forca)`.
  - `Fotos`: abre com giro do EXIF, guarda `CARTA-orig.jpg` (até 1600 px) e `CARTA.jpg` (até 1100 px). `ajustar` refaz a partir da original: giro, corte em % ou `auto` (cor do fundo = mediana das bordas; carta = maior faixa de linhas/colunas com mais de 35% de pixels diferentes). Fotos da galeria entram na ordem natural do nome do arquivo.
  - `Baralhos`: `baralho.json` ({nome, criado, prox, cartas: [{id, nome, ajuste}]}), as fotos existentes são descobertas listando a pasta. Exporta .zip (sem as originais) para compartilhar ou para Download; importa com novo id.
  - `Ponte`: `window.Android`. Imagem da tiragem chega em base64 JPEG: `mandarImagem` (compartilhar, com a lista das cartas como texto opcional) e `guardarImagem` (Imagens/Ânima).

## Como funciona

- Monte por baralho em `localStorage['tarot.monte.ID']` ({ordem, inv}): a ordem continua entre tiragens, como um baralho de verdade; as cartas da mesa ficam guardadas por cima e voltam assim na tiragem seguinte.
- Cada sacudida: 1 a 3 embaralhadas riffle (modelo Gilbert-Shannon-Reeds: corte binomial, cartas caem de cada monte na proporção do tamanho), meia chance de overhand. Sorteio com `crypto.getRandomValues`. Com invertidas, metade das embaralhadas gira o monte da direita (inverte a orientação dessas cartas). Sons feitos na hora (estalos filtrados, batida grave ao travar, deslize ao tirar), vibração.
- Parar de embaralhar trava: sensor desligado, sacudidas ignoradas. Depois: cortar (25% a 75%), mesa, ou voltar a embaralhar.
- Mesa: próxima carta, pelo número do monte (1 = de cima), todas, extra (linha nova embaixo), devolver a última. Tiragem em andamento em `tarot.leitura`; histórico em `tarot.historico` (até 300), gravado a cada carta.
- Tiragens: posições em "casas" (x, y; uma casa = carta + nome embaixo), `r: 90` carta deitada, `sobre` a carta que ela cruza (o nome vai embaixo da cruzada). Tiragens próprias (grade) em `tarot.minhasTiragens`.
- Imagem: `desenharTiragem` num canvas; carta de largura 240/320/420 px (reduz para caber em ~3000 px), foto inteira dentro do retângulo (sem esticar), invertida girada 180°, título (tiragem, cliente, data), assinatura opcional, 7 cores de fundo.
- Nomes do Rider-Waite-Smith editáveis (`tarot.nomesRWS`).

## Testes aqui

- Página: `python3 -m http.server` em `web/` e Playwright; sem `window.Android` a página usa uma ponte de mentira (baralhos no localStorage, `window.__teste` guarda as imagens mandadas).
- Servidor da mesa: em `mesa/`, copie `../web/sinos.js` para `sinos.txt` e `../web/sons/*.mp3` para `sons/` (o fluxo faz isso; estão no .gitignore), `npm install` e `npx wrangler dev --port 8787`. Na página do app, `window.__servidorMesa = 'http://127.0.0.1:8787'` antes de carregar troca o endereço.
- Diário (1.50): `node tarot-acessivel/ferramentas/testar_diario.js` (junção em Node e a tela no Chromium).
- Java: com `sdk.dir=/opt/android-sdk` em `tarot-acessivel/local.properties` (arquivo ignorado pelo git), `./gradlew --no-daemon :app:compileDebugJavaWithJavac` compila o app inteiro aqui (o androidx já está em cache). Se o Maven devolver 429 e o cache faltar, dá para checar com `javac` contra `android.jar` e stubs. O APK sai no Actions.

## Publicar

- Suba `versionCode`/`versionName` em `app/build.gradle` (última: 30, versão 1.29).
- Fluxo `tarot-acessivel-apk.yml` (item `tarot-acessivel-apk`), assinatura fixa pela frase `VOZ_FRASE` (sal próprio: `tarot-acessivel-assinatura-1`). Confira `chave.txt`: certificado SHA-256 `baa835fb06f887fd88ad42227299c8edbd10b84fdaf76d48b3539fa4096951b8` (se vier outro, a frase mudou: não publicar). APK em `downloads/tarot-acessivel.apk`: o próprio fluxo põe lá (só com o certificado de sempre), na branch onde rodou.

## Não testado em aparelho

- Bloqueio do diário e cópia só do diário (1.50, preparada): `Cofre.java` (hash e contagem de erros), `BiometricPrompt`, voltar do segundo plano depois de 2 minutos, gravar o `.json` em Download, mandar e escolher arquivo. Detalhe em `HISTORICO.md`, versão 1.50.
- Sensibilidade do balanço, das batidinhas nas costas e do virar (limiares chutados), câmera de vários fabricantes, corte automático em fotos reais, tamanho do base64 passando pela ponte em tiragens grandes (Mesa Real deu ~3,5 MB).

## Pedidos que não dá para atender

- Oráculo Wicca da Editora Pensamento (Lo Scarabeo): baralho moderno, com direito autoral; não entra no app nem no repositório (público). Caminho: fotografar o baralho físico no próprio app.

## Ideias para depois

- Endireitar a foto inclinada (perspectiva) sozinho.
- Verso das cartas e animação de virar; tirar com a carta virada para baixo e revelar uma a uma.
- Posições com nome nas tiragens próprias.

## Ânima para Windows em Tauri (em teste, separado do Electron)
- Pasta `pc-tauri/`. A janela é do WebView2 do Windows (o motor do Edge), a página é a mesma `web/`, servida pelo Rust em `http://anima.localhost/`. O `window.Android` é o MESMO `pc/ponte/android.js` do Electron: `pc-tauri/construir.mjs` junta ele com esbuild em `gerado/ponte.js` (posto como script de início da página), trocando `electron`, `fs`, `crypto`, `adm-zip` e `./rede` pelos arquivos de `pc-tauri/ponte/`. Então mudança na ponte vale para as duas versões.
- O caminho página → Rust: POST em `/__op/NOME` (`ponte/canal.js`), corpo = 4 bytes com o tamanho do JSON dos argumentos + JSON + bytes. `sinc()` é XMLHttpRequest síncrono (a ponte responde na hora, como a Ponte.java); `assinc()` é fetch (escolher arquivo, internet). No Rust, `src-tauri/src/ops.rs` (arquivos, zip, hash, internet com ureq/native-tls) e `wifi.rs` (celular pelo Wi-Fi: UDP 47831 e TCP 47830, o mesmo protocolo do Electron) não dependem do Tauri; `main.rs` tem a janela, o menu, o `ipc` (o que era o ipcMain do Electron) e `sistema.rs` o NVDA (nvdaControllerClient.dll por libloading), leitor de tela, manter acordado, abrir links e pastas, área de transferência.
- Eventos do Rust para a página: `webview.eval("window.__pcEvento(canal, arg)")` (o `ipcRenderer.on` de `ponte/electron.js`) e `window.__pcProgresso(id, feito, total)` no download.
- Atalhos: no WebView2 as teclas vão para a página; os atalhos do navegador estão desligados (`browser_accelerator_keys(false)`) e quem atende Ctrl+N, Ctrl+Enter, Alt+Home etc. é `ponte/entrada.js`, chamando `window.__menu`. O menu da janela só mostra as teclas depois do tab.
- Dados na mesma pasta do Electron (`%APPDATA%\Anima`): baralhos e perfis valem para as duas. Os ajustes (localStorage) não, porque a origem mudou (anima://app → http://anima.localhost): passar com cópia de segurança.
- Programa "Anima Tauri" (pasta, atalho, exe e regra de firewall com esse nome), instalador NSIS perMachine com `src-tauri/instalador.nsh`. Atualização: `downloads/anima-pc-tauri.json` (o `INI.json` que o `pc:inicio` devolve) e o instalador roda com `/S /R` (silencioso e abre de novo).
- Fluxo `anima-pc-tauri.yml` (item `anima-windows-tauri`); na main publica na release `anima-pc-tauri` (pré-lançamento), link fixo `https://github.com/bibifofinhabb2012-a11y/jogos/releases/download/anima-pc-tauri/Anima-Tauri-instalar.exe`. Novidades em `pc-tauri/novidades.txt`.
- Testar aqui: `cd pc-tauri && npm install && node construir.mjs`; checar o Rust para Windows com `cd src-tauri && cargo check --target x86_64-pc-windows-msvc` (precisa de `rustup target add x86_64-pc-windows-msvc`). A pasta `pc-tauri/teste/` é um servidor comum com o mesmo `ops.rs` e `wifi.rs` (`cargo build` lá, e `anima-teste BASE WEB PDFJS PORTA`) para abrir a página no Chromium do Playwright com `addInitScript(gerado/ponte.js)` e `--host-resolver-rules=MAP anima.localhost 127.0.0.1`. O tiny_http do teste às vezes trava ao carregar a página (é do servidor de teste: com um Node na frente não acontece).
- Quando ficar aprovada: trocar `productName` para "Anima", a release e o json para os da versão Electron, e tirar o Electron.

