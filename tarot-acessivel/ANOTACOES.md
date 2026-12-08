# Ânima: anotações

Tarot virtual para quem atende com leitor de tela (TalkBack). Pedido: só as imagens das cartas com os nomes, sem significado nem palavra-chave; tiragens organizadas para virar uma imagem reta e alinhada que se manda ao consulente (as fotos de cartas físicas saíam tortas); baralhos próprios fotografados com ajuda de quem enxerga; embaralhar sacudindo o celular, com botão para parar e travar.

## Onde está cada coisa

- `web/index.html` (telas e estilo), `web/app.js` (toda a lógica), `web/dados.js` (nomes das cartas, modelos de baralho, desenho das tiragens). O app lê `web/` direto como assets, servido em https://tarot.local/.
- `web/rws/`: Rider-Waite-Smith (1909, Pamela Colman Smith, domínio público; ela morreu em 1951). Escaneamentos 350x600 do repositório metabismuth/tarot-json (MIT), vindos de data.totl.net. Atenção: são da edição U.S. Games de 1971 (há um "© 1971 U.S. Games" minúsculo no canto; as cores são dessa edição). Se ela quiser a versão sem dúvida de direito autoral, trocar pelos escaneamentos "Roses & Lilies" de 1909 do Wikimedia Commons (o Wikimedia devolveu 429 para esta máquina; dá para baixar pelo GitHub Actions). Os arquivos: m00–m21 maiores, w Paus, c Copas, s Espadas, p Ouros, 01–14 (11 Valete, 12 Cavaleiro, 13 Rainha, 14 Rei).
- `web/lenormand/` (versão 1.1): Petit Lenormand francês do fim do século XIX, BnF Gallica btv1b10529584r, pelo Wikimedia Commons (domínio público). l01–l36 na ordem tradicional (1 Cavalier … 36 Croix); frentes = imagens ímpares do escaneamento (01, 03 … 71), 516x760. Tem nome, número e um texto de significado em francês impressos na carta. Nomes em português = `CIGANO_36` (Monsieur = O Cigano, Dame = A Cigana).
- `web/lenormand-limpo/` (versão 1.2): o mesmo Lenormand com o texto de significado apagado e o número reescrito (Liberation Serif Bold), feito por `ferramentas/limpar_lenormand.py` a partir dos escaneamentos de 900 px (branch `imagens-candidatas`). Como apaga: acha a linha direita do quadro de naipe (coluna mais escura entre 42% e 62% da largura), a moldura direita e a de cima; o bloco de texto são as faixas de linhas com tinta seguidas (buraco < 3% da altura); apaga os pedaços pequenos de tinta escura e sem cor (as linhas longas da moldura ficam) e, numa segunda passada, marcas de lápis da biblioteca (mais claras, finas e altas); preenche com o papel em volta (convolução normalizada, sigma 14) e um pouco de grão. Conferido carta por carta; na 34 ficou um risco quase invisível junto da linha. O nome em francês embaixo (CAVALIER etc.) continua. É o padrão (`CFG.semTexto[baralho]`, liga e desliga na tela do baralho); `pastaSemTexto` em `EMBUTIDOS`.
- Baralhos embutidos em `EMBUTIDOS` (dados.js): id, pasta das imagens, proporção. Nomes mudados em `localStorage['tarot.nomesEmbutidos']` ({baralho: {carta: nome}}); a 1.0 usava `tarot.nomesRWS`, lido na primeira vez.
- Imagens do Wikimedia: fluxo `commons-imagens.yml` (o Commons dá 429 nesta máquina). `.github/commons/buscar.py` lista e baixa miniaturas de tudo que achar com o termo (`BUSCA`) na branch `imagens-candidatas`; `baixar.py` baixa em 900 px os baralhos escolhidos. Lá ficou também um Lenormand alemão (Ensslin & Laiblin, Reutlingen, btv1b105433047), sem texto, bonito, mas com cartas fora do padrão (gato, aperto de mãos; sem cruz nem coração).
- Java (`app/src/main/java/br/tarotacessivel/app/`):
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
- Java: o Maven Central devolveu 429 nesta máquina; dá para checar com `javac` contra `android.jar` e um FileProvider de mentira. O APK sai no Actions.

## Publicar

- Suba `versionCode`/`versionName` em `app/build.gradle` (última: 17, versão 1.16).
- Fluxo `tarot-acessivel-apk.yml` (item `tarot-acessivel-apk`), assinatura fixa pela frase `VOZ_FRASE` (sal próprio: `tarot-acessivel-assinatura-1`). Confira `chave.txt`: certificado SHA-256 `baa835fb06f887fd88ad42227299c8edbd10b84fdaf76d48b3539fa4096951b8` (se vier outro, a frase mudou: não publicar). APK em `downloads/tarot-acessivel.apk`: o próprio fluxo põe lá (só com o certificado de sempre), na branch onde rodou.

## Não testado em aparelho

- Sensibilidade do balanço, das batidinhas nas costas e do virar (limiares chutados), câmera de vários fabricantes, corte automático em fotos reais, tamanho do base64 passando pela ponte em tiragens grandes (Mesa Real deu ~3,5 MB).

## Pedidos que não dá para atender

- Oráculo Wicca da Editora Pensamento (Lo Scarabeo): baralho moderno, com direito autoral; não entra no app nem no repositório (público). Caminho: fotografar o baralho físico no próprio app.

## Ideias para depois

- Endireitar a foto inclinada (perspectiva) sozinho.
- Verso das cartas e animação de virar; tirar com a carta virada para baixo e revelar uma a uma.
- Posições com nome nas tiragens próprias.

## Versão 1.3 — Fotografar sem ajuda

Para quem não tem quem fotografe. Na tela do baralho próprio, botão "Fotografar sem ajuda" (tela `sozinha`). Também há o modelo "Começar vazio" em `MODELOS.semnomes` (baralho sem cartas; os nomes vão entrando conforme fotografa).

- `Sozinha.java`: CameraX (prévia em superfície invisível + ImageAnalysis 1920x1440). A cada quadro, grade de ~200 px; fundo = mediana da borda; carta = maior componente que difere do fundo (distância YUV > 45); cantos pelos extremos de x+y e x−y. Estados enviados a `window.guiaCarta` a cada 250 ms: nada, longe (área < 0.2), perto (encosta em 3 lados ou área > 0.82), cortada (lados), centro (desvio > 0.13), torta (preenchimento < 0.62), ok. Ok e parado por 900 ms → tira sozinha (estado "foto"), endireita pela perspectiva dos cantos e salva `cache/solo/foto.jpg` (servida em `/solo/foto.jpg`) → `window.soloFoto`. A análise pausa até `soloContinuar`.
- Na página: bipe com pan estéreo para o lado onde mover (cima da imagem = longe de quem segura), bipe agudo rápido quando ok, fala com intervalo mínimo de 1,8 s e repetição a cada 6 s.
- `Gemini.java`: se há chave nos Ajustes (`CFG.chave`, `CFG.modelo`, padrão `gemini-4-hydrogen`), manda a foto e a lista de nomes do baralho; resposta JSON {nome, lista, giro, legivel, problema} → `window.cartaLida`. Sem chave, a pessoa escolhe na lista ou escreve. Botão "Colar a chave copiada" usa `Ponte.colar`.
- Guardar: `Ponte.guardarSolo(baralho, carta, giro)` → `Fotos.guardarSolo` → `fotoPronta` com `info.solo`; a página volta para a câmera.
- A câmera é solta em `onStop` e reaberta em `telaVoltou`.
- Não testado em aparelho até a publicação da 1.3: os limiares de detecção vieram de testes com imagens sintéticas. Precisa de contraste (carta clara em pano escuro liso).

## Versão 1.4 — Método europeu e carrossel de montes

- Tiragens especiais em `TIRAGENS` (dados.js): `europeu` e `montes`. O `pos` delas é montado em `montarTiragem()` a partir dos campos da tela de escolha (`#e-menores`, `#e-montes`). As preferências ficam em `CFG.menores`, `qtdMontes`, `porMonte`, `marca`, `sortearCristais`, `nomeCristal` e `formato`.
- Uma posição pode ter `grupo: 'maior' | 'menor'`. Quem classifica é `grupoDaCarta`: no RWS, pelo id (`m..`); nos baralhos próprios, pelo nome (naipe → menor; nome de arcano maior, aceitando número na frente e os nomes alternativos de `MAIORES_OUTROS_NOMES` → maior). O Lenormand não tem grupo.
- O monte é um só. `tirar(k)` pega a k-ésima carta entre as `elegiveis()` do grupo da vez. `problemaDaTiragem` recusa baralhos sem maiores ou sem menores.
- Montes: posição com `monte: m` (uma linha por monte na imagem comum). `leitura.tiragem.montes` = {n, marca, cristais, titulo, formato '45' | '11', nomeCristal}. Os cristais (`CRISTAIS`) são desenhados em canvas (`desenharCristal`), sem imagem.
- Carrossel: `desenharCapa` (pilhas viradas, com o verso desenhado ou a foto da carta "Verso" do baralho próprio, que fica fora do monte por `ehVerso`) e `desenharMonteAberto`. São imagens de 1080x1350 ou 1080x1080.
- Java (Ponte): `carrosselComecar` / `carrosselParte(b64, nome)` gravam em `cache/carrossel`. `carrosselMandar(texto)` usa ACTION_SEND_MULTIPLE. `carrosselGuardar` grava na galeria da última para a capa, uma por segundo, para a capa ser a mais nova.

## Versão 1.5 — Templo de Afrodite

- `TIRAGENS` ganha `afrodite` (tiragem especial, como europeu e montes). `tiragemAfrodite(t, k, nome1, nome2)` monta o `pos` em H: coluna da esquerda (pessoa 1: pensamento, coração, atração sexual), coluna da direita (pessoa 2: pensamento, coração, desejo), síntese no meio na altura do coração; k = 1 ou 2 cartas por posição (`CFG.porPosicao`, campos `#e-por-posicao`, `#e-pessoa1`, `#e-pessoa2`). Ordem: pessoa 1, pessoa 2, síntese.
- Posição pode ter `papel` (falado na mesa por `papelDaPosicao` e escrito na legenda de texto) e `curto` (linha a mais no rótulo da imagem, só na primeira carta da posição; aparece quando nomes ou números estão ligados).

## Versão 1.6 — Material em PDF para o consulente

- Código em `web/material.js` (carregado depois do `app.js`, usa as funções dele). Telas `materiais`, `material`, `pagina`, `escolher-tiragem` no `index.html`.
- Dados em `localStorage['tarot.materiais']`: `{id, nome, criado, mudado, estilo, paginas}`. Tipos de página: `capa`, `tiragem` (guarda uma cópia da leitura, não depende do histórico), `carta` (baralhoId, id, nome, inv, posição, papel) e `texto`. Sem limite de páginas; texto que não cabe continua em outra folha.
- Cada página é desenhada em canvas (A4 1654x2339, celular 1080x1920, quadrado 1600x1600). A tiragem reaproveita `desenharTiragem` com o CFG trocado por um instante (sem título, data e assinatura; fundo transparente `FUNDOS._pdf`).
- O PDF é escrito à mão em JS (`montarPdf`): uma imagem JPEG por folha e, por cima, o texto invisível (modo 3, Helvetica WinAnsi), para leitor de tela, busca e cópia. Vai ao Java em pedaços base64 (`pdfComecar`, `pdfParte`, `pdfFim('mandar'|'guardar')`, resposta em `window.pdfPronto`). Guardar: Download/Ânima.
- Fontes em `web/fontes/` (woff2 só com letras latinas, licença OFL junto de cada uma), carregadas com FontFace antes de desenhar. Créditos em "Como usar e créditos".
- No texto: `#` vira subtítulo, `- ` vira item com bolinha.

## Versão 1.7 — Marca d'água

- `marcaDagua(ctx, W, H, corTexto, corFundo)` no `app.js`: a assinatura dos Ajustes repetida na diagonal por cima de tudo, letra na cor do texto com contorno na cor do fundo (aparece no fundo e em cima das cartas). `CFG.marca`: `nenhuma`, `discreta` (padrão, 10% de opacidade, espaçada), `forte` (20%, mais junta). Sem assinatura, não desenha nada.
- Entra no fim de `desenharTiragem`, `desenharCapa`, `desenharMonteAberto` e de cada folha do PDF (`material.js`). No PDF, a tiragem é desenhada com assinatura vazia, então não sai marca dobrada. A camada de texto do PDF não leva a marca, para o leitor de tela não repetir o @.

## Versão 1.8 — O app passa a se chamar Ânima

- Pedido dela: o nome do app agora é "Ânima". Mudou o que aparece: nome no Android (`app_name`), título da página, avisos falados, pastas onde guarda (Imagens/Ânima e Download/Ânima; o que já estava em "Tarot Acessível" fica lá) e os dados do PDF.
- Não mudou, de propósito: pacote `br.tarotacessivel.app` e o nome no certificado (mudar qualquer um impede de instalar por cima), a pasta `tarot-acessivel/` no repositório, o fluxo `tarot-acessivel-apk.yml` e o link `downloads/tarot-acessivel.apk`.
- Baralhos exportados antes continuam abrindo (o .zip não leva o nome do app).

## Versão 1.9 — Perfis, abertura, aparência, gestos e link da mesa

- `web/anima.js` (carregado depois de app.js e material.js) tem quase tudo de novo; `web/sinos.js` faz as tigelas eletrônicas (OfflineAudioContext: parciais inarmônicas em pares desafinados que batem, mais a baqueta), usado também pela página do consulente.
- **Perfis de oraculista**: lista em `localStorage['anima.perfis']` ([{id, nome, criado, senha?}]), em uso em `anima.perfil`. As chaves `tarot.cfg`, `tarot.historico`, `tarot.leitura` e `tarot.materiais` ganham `@ID` para todo perfil menos o `p1` (que usa as chaves antigas: quem já tinha dados não perde nada). Os montes e os baralhos são comuns a todos. Trocar de perfil recarrega a página (`Android.recarregar`). Arquivos de cada perfil (artes, som) em `files/perfis/ID/` (`Perfis.java`), servidos em `https://tarot.local/perfil/ID/arquivo`. Exportar: .zip com `perfil.json` e os arquivos; o importar de baralho reconhece o `perfil.json` e chama `window.perfilImportado` (o baralhoImportado recebe o erro `perfil`, calado). Na importação/cópia, os endereços `perfil/ANTIGO/` no cfg são trocados. A chave do Gemini não vai no .zip. Senha de 4 números: só para ninguém entrar sem querer (fica no localStorage).
- **Nome de quem atende** (`CFG.oraculista`, por perfil): embaixo da imagem ("Leitura de ...", `oraculistaImagem`) e na capa e no rodapé do PDF (`oraculistaPdf`); a tiragem dentro do PDF não repete.
- **Abertura**: lua crescente com estrela de 8 pontas (SVG feito no `logoSvg`, na cor de destaque do tema), anéis dourados, "Ânima", "Bem-vindo(a) ao Ânima, NOME". Tudo `aria-hidden`; quem usa leitor de tela ouve a fala. `CFG.abertura` completa/som/nada; toque pula. Sons: `tigela-eletronica`, `sino-eletronico`, `tigela-nepal` (sonocrea, CC BY 4.0, Freesound 848194), `tingsha` (steffcaffrey, CC0, Freesound 435074), `meu` (gravado até 10 s em AAC ou escolhido, até 20 MB; toca no máximo 10 s), `nenhum`. `setMediaPlaybackRequiresUserGesture(false)` deixa tocar sem toque.
- **Aparência e artes** (tela própria, pelos Ajustes): 6 temas (variáveis CSS), letras de título e texto, tamanho, botões brilho/liso/contorno, desenhos nos botões (máscara SVG por `data-icone`), céu com estrelas, animações todas/só o baralho/nenhuma (o "remover animações" do Android desliga), modo simples. Artes: logo, fundo, verso RWS, verso Lenormand, cada uma padrão/encomendada/celular/nenhuma, com "Arte por" que aparece nos créditos. Artes encomendadas: arquivo em `web/artes/` e linha em `ARTES_ENCOMENDADAS` (dados.js).
- **Embaralhar** (até a 1.10; na 1.11 mudou, veja abaixo): `Sacudir` em modo `embaralhar` chamava `sacudida` (no máximo a cada 140 ms), `parouDeMexer` (meio segundo parado) e `giroDoPulso` (giroscópio: ~43° para um lado e ~29° de volta em até 1,2 s; corta o monte, 2 vibrações). Sacudidas durante o giro são ignoradas. Na mesa, modo `mesa`: um tranco forte (1,3 × limiar) depois de 250 ms calmo, sem outro pico entre 220 e 650 ms, chama `puxao` (tira a próxima; espera 1 s até o próximo). `CFG.gestos` desliga giro e puxão. Monte desenhado no canvas `emb-canvas` com o verso (arte, foto "Verso" do baralho próprio ou o verso desenhado), abrindo em riffle enquanto mexe, cortando, cadeado ao travar. Na mesa, a última carta tirada aparece virando.
- **Link da mesa para o consulente**: servidor em `mesa/` (Cloudflare Worker `anima-mesa` + Durable Object com SQLite, um por mesa), fluxo `anima-mesa.yml` com o segredo `CLOUDFLARE_API_TOKEN` (o mesmo do Voz Inteira), endereço `https://anima-mesa.vozinteira-5b829372.workers.dev` (escrito em `SERVIDOR_MESA`, anima.js). O app cria a mesa (`POST /api/mesa`, 1/7/30 dias; guarda `{id, segredo, url, expira}` em `leitura.link`), manda o estado a cada mudança da mesa (`PUT .../estado` com o segredo), sobe o "meu som", o logo próprio e as fotos de baralho próprio (reduzidas a 700 px). Cartas dos baralhos do app: o servidor busca no raw.githubusercontent da `main`. A página `/m/ID` abre com "Entrar na mesa" (o navegador só deixa tocar som depois de um toque), toca o sino do perfil e recebe as mudanças por WebSocket (com reserva de consulta a cada 4 s); cada carta nova é anunciada numa região `aria-live`. O alarme do Durable Object apaga tudo no vencimento; "Apagar o link" apaga na hora.

## Versão 1.10 — Adicionar baralho de 3 jeitos, câmera na tela, tiragem padrão e praticar

- Código novo em `web/praticar.js` (carregado por último; troca algumas funções do app.js por versões que chamam a original).
- **Chave ID da IA**: o texto dos Ajustes não cita mais outros apps; botão "Obter a chave ID da IA" abre https://aistudio.google.com/apikey no navegador (a WebView manda todo endereço de fora para o navegador).
- **Adicionar um baralho** (`tela-novo-baralho`): três jeitos (`CFG.jeitoBaralho`): `ia` (abre direto o fotografar sem ajuda visual; sem chave, mostra Obter e Colar a chave), `visivel` (abre a câmera na tela) e `vazio` (baralho sem cartas; na tela do baralho: câmera na tela, sem ajuda visual, foto da galeria para uma carta nova, ou só o nome).
- **Câmera na tela**: `Sozinha.abrir(true)` liga uma `Preview` do CameraX num `PreviewView` (dependência `camera-view`) que fica por baixo da WebView na `MainActivity` (FrameLayout preto; a WebView fica transparente enquanto a câmera aparece). A página manda onde está o visor (`soloVisor(topo, altura)` em fração da altura; de novo a cada rolagem) e o Android põe a imagem bem ali (FILL_CENTER). No modo visível a foto não sai sozinha (`automatico = false`): só no botão Fotografar (`soloTirar`). A análise continua: a moldura fica verde quando a carta está inteira; bipes desligados; dicas faladas opcionais (`CFG.dicasCamera`). Tocar no visor chama `soloFoco(x, y)` (FocusMeteringAction). Ler o nome com a IA é opcional (`CFG.iaNaCamera`). A foto é a do quadro da análise (1920x1440), endireitada pelos cantos quando acha a carta.
- **Tiragem padrão de cada baralho**: baralhos próprios guardam `tiragem` no `baralho.json`; os do app em `CFG.tiragemBaralho` (o Lenormand começa com Cinco cartas). Escolhe-se ao criar (o modelo cigano sugere Cinco cartas) e na tela do baralho; na Nova tiragem, escolher o baralho já escolhe a tiragem dele.
- **Praticar** (item na lista de tiragens, `praticar: true`): tiragem de estudo (qualquer tiragem de posições fixas; `leitura.praticar`, não entra no histórico, sem consulente e sem link) ou quiz (`tela-quiz`): pelo número (qual é a carta número N), pelo nome (qual o número de X), pela imagem (para quem enxerga) ou misturado; 5, 10, 20 perguntas ou sem fim; 4 respostas, som de acerto e erro, placar. Número da carta: Lenormand do app pelo id, arcanos maiores do RWS (0 a 21); baralhos próprios pelo número no começo do nome ou pelo nome do cigano / dos maiores.

## Versão 1.11 — Gestos novos, sons de cartas de verdade e animação mais realista

- Pedido depois de testar no celular: cortar se confundia com embaralhar e o puxão na mesa não era claro. `Sacudir.java` refeito, sem giroscópio:
  - **Embaralhar** (modo `embaralhar`): balançar de um lado para o outro. Cada troca de sentido forte (acelerômetro linear, eixo X ou Y, limiar 7 / 4,8 / 3 conforme a sensibilidade) chama `sacudida(forca, intervalo)`; `intervalo` é o tempo desde a última ida ou volta (menor = mais rápido). Rápido e forte mistura mais cartas por vez, o riffle gravado toca mais rápido e mais curto, a animação também. `parouDeMexer` depois de meio segundo quieto (som de ajeitar o monte).
  - **Cortar**: duas batidinhas nas costas, com o celular quieto 300 ms antes. Batida = salto do eixo Z entre leituras seguidas do acelerômetro bruto (limiar 4,5 / 3,2 / 2,2), bem maior que X e Y; a segunda entre 120 e 600 ms depois. Chama `batidinhas()`. O JS espera 260 ms e ignora se houve toque na tela perto disso (o toque duplo do TalkBack também balança o celular). Botão Cortar continua.
  - **Mesa** (modo `mesa`): virar de tela para baixo (gravidade Z < −6,5 por 180 ms) chama `virouParaBaixo` (vibração curtinha); voltar (Z > 3 por 150 ms) chama `virouCarta`, que tira a próxima. Pausa de 0,9 s entre viradas.
- **Vibração em ritmo**: `Ponte.vibrarRitmo("pausa,toque,...")` (waveform). Embaralhar: tiquinhos de 8 ms, mais juntos quanto mais rápido; cortar: dois baques; virar: um.
- **Sons**: `CFG.somCartas` = `gravado` (padrão) ou `feito` (Ajustes, Tipo do som das cartas). Gravados em `web/sons/cartas-*.mp3` (Freesound: riffles de SilverDubloons CC0 817570/71/73/74; cortar e ajeitar, trechos de HogantheLogan CC0 466789; virar, egomassive CC BY 3.0 536782, de F4ngy). Riffle alterna esquerda e direita a cada ida e volta; o anterior some quando o próximo começa. Feito pelo app: estalos das duas metades, um de cada lado, cada vez mais juntos, e as metades se juntando; corte com deslizar e dois baques. Se o gravado ainda não carregou, toca o feito.
- **Animação** (`desenharMonte` em `anima.js`): cada balanço é um riffle inteiro (abre em duas metades curvadas, cartas caem intercaladas no meio, as metades se juntam), com a duração do intervalo. Corte: metade de cima vai para a direita e desce, a de baixo passa por cima, o monte volta ao centro.

## Versão 1.12 — Menos fala de "status" e menos calor

- Testado num POCO X7 Pro: gestos e câmera funcionaram; TalkBack dizia o aviso e a palavra "status" no fim de cada tela, e o celular esquentava um pouco.
- **Avisos**: `#avisos` virou só a faixa visível (`aria-hidden`). O leitor de tela ouve `#fala` (aria-live polite) e `#alerta` (assertive), escondidos e sem `role` (era `status` e `alert`, que o TalkBack anuncia). Os dois se esvaziam 2,5 s + 60 ms por letra depois, para não serem achados ao passar o dedo.
- **Calor**: das 70 estrelas do fundo só 1 em 6 pisca (`i.pisca`); o brilho do botão principal anda com `transform` (antes `left`, que redesenhava a tela a cada quadro) e passa a cada 9 s; a WebView pausa (`web.onPause`) com o app escondido; o acelerômetro lê a 200 por segundo no embaralhar (era o máximo do sensor) e em `SENSOR_DELAY_UI` na mesa.

## Versão 1.13 — Atualizar pelo próprio app

- O fluxo do APK, além de `downloads/tarot-acessivel.apk`, escreve `downloads/tarot-acessivel.json` (`versionCode`, `versionName`, `tamanho`, `sha256`) no mesmo commit. Vale o da `main` do repositório público (`raw.githubusercontent.com/bibifofinhabb2012-a11y/jogos/main/downloads/`): só há versão nova para o app depois de juntar na main.
- `Atualizar.java`: `verificar()` lê o json e compara com o `versionCode` instalado; `baixar()` pede uma vez a permissão de instalar apps (`REQUEST_INSTALL_PACKAGES`, abre o Ajuste do Android), baixa para o cache, confere tamanho, sha256 e se a assinatura é a mesma do app instalado, e abre o instalador do Android (`ACTION_VIEW` com o FileProvider), que pergunta se quer atualizar. Os dados ficam.
- Página: `web/atualizar.js`. Ajustes, "Atualização do app": Procurar atualização, Baixar e instalar, e "Avisar ao abrir" (padrão ligado: procura calado 6 s depois de abrir, no máximo uma vez a cada 20 h, e mostra no início o botão "Atualizar o Ânima para a versão X").
- Até a 1.12 o app não tem o botão: a 1.13 ainda se instala pelo link. A primeira atualização pelo botão será da 1.13 para a seguinte.
- Compilada a pedido ("compile e junta na main e copie no eliphas app").

## Versão 1.14 — Gestos à escolha, ajustes de 5 em 5, sons mais altos e chamada com o consulente

- **Gestos à escolha** (`web/gestos.js`, `Sacudir.configurar(json)` via `Ponte.sacudirConfig`): cada ação tem o seu gesto e a sua sensibilidade (5 a 100, de 5 em 5; `CFG.gestoEmbaralhar/gestoCortar/gestoTirar`, `CFG.sensEmbaralhar/sensCortar/sensTirar`). Embaralhar: `lado` (padrão), `qualquer` (o eixo que mais mexeu), `girar` (giroscópio, trocas de sentido do pulso), `nenhum`. Cortar: `batidas2` (padrão), `batidas3`, `girar` (chave ~45° e volta em 1,2 s; 60° com sensibilidade 0, 30° com 100), `inclinar` (ponta de cima ~50° e volta em 1,5 s), `nenhum`. Tirar na mesa: `virar` (padrão), `batidas2`, `batidas3`, `puxao` (o da 1.9 de volta), `inclinar`, `girar`, `nenhum`. Embaralhar e cortar não podem ser o mesmo gesto (os Ajustes recusam). Sem giroscópio, as opções de girar somem. A "Força da sacudida" antiga (1/2/3) vira 25/50/80. As chamadas para a página continuam com os nomes da 1.11 (`batidinhas` = cortar, `virouCarta` = tirar). Limiar do embaralhar: 10·0,25^(s/100) m/s² (5 com 50). Batidas: 6·0,3^(s/100). Virar: Z < −(9 − 5·s/100).
- **Vibração** (`CFG.vibracao`, 5 a 100, padrão 70): `Ponte.vibracaoIntensidade`; com controle de força no aparelho, muda a força (amplitude); sem, encurta os toques.
- **Volume**: `CFG.volumeCartas` (5 a 100, padrão 100) nos sons das cartas, com reforço de 1,8× e um limitador (DynamicsCompressor) para não estourar; o som de abertura também passa por um reforço de 1,7× com limitador (`saidaAbertura`; `tocarSino` ganhou o 4º parâmetro, destino). O volume de abertura anda de 5 em 5.
- **Chamada com o consulente** (`web/chamada.js`, `mesa/cliente.html`): na mesa, com o link ativo, "Ligar para o consulente" com câmera nenhuma, de trás ou da frente. WebRTC direto do app para cada navegador (até 6), com STUN do Google e da Cloudflare e o TURN do Voz Inteira (`GET https://voz-inteira-nomes.<sub>.workers.dev/turn`, CORS aberto). Sinais pelo WebSocket da mesa: o app conecta com `?papel=oraculista&s=segredo` (uma conexão por vez); o servidor avisa `{pessoas}`, `{chegou}`, `{saiu}` e passa `{para, sinal}` / `{de, sinal}` (até 30 KB). Sinais: `chamando` → cliente escolhe atender com microfone ou só ouvindo → `atender` → `oferta`/`resposta`/`ice` → `desligou`, `mic`, `fim`. O app avisa quem entra e sai. Java: `onPermissionRequest` libera microfone e câmera só para `tarot.local` (pedindo ao Android antes), `MODIFY_AUDIO_SETTINGS`, e durante a chamada (`Ponte.chamadaAtiva`) a WebView não pausa e o modo de áudio volta a normal a cada 1,5 s (senão o som iria para o auricular).
- Correção: o caminho até o Durable Object perdia o `?` da URL (`url.search`).
- Testado aqui de ponta a ponta com `wrangler dev` e dois navegadores com microfone e câmera falsos. Não testado: celular de verdade, TURN, várias pessoas ao mesmo tempo.
- O servidor da mesa só muda quando o fluxo `anima-mesa.yml` roda (push em `mesa/`): publicar junto com a compilação.
- **Cuidados pedidos depois** (ainda na 1.14): a conexão de quem atende (`?papel=oraculista`) fica aberta sempre que a mesa com link está na tela, não só na chamada: o app diz quantas pessoas estão com a mesa aberta (`#m-link-vendo`) e fala quando alguém abre ou fecha. Cada `atender` vira uma pergunta "Deixar entrar?" (uma de cada vez, `CH.aprovando`); recusa ou chamada cheia mandam `recusado` (`cheia: true`) e a página do consulente explica. Limite `CFG.chamadaMax` (padrão 1, até 6). A página do consulente avisa, na porta, na sala e no convite, que a leitura é particular e não deve ser gravada, transmitida nem repassada.
- **Caminho da atualização mudável**: o json pode ter `"apk"` (endereço https do APK) e `"proximo"` (endereço https do json a usar daqui em diante, guardado no celular em `SharedPreferences` "atualizar"). Para mudar de lugar: publicar o json no lugar novo e, no json antigo, pôr `"proximo"` apontando para ele, e deixar o antigo no ar até todos os celulares terem aberto o app uma vez. A assinatura continua conferida.

## Versão 1.15 — "Consulente" e Como usar em tópicos

- Pedido: nada de "cliente" nos textos do app; o certo é "consulente". Trocados todos os textos visíveis e falados (e comentários e anotações). Os nomes internos (`leitura.cliente`, `e-cliente`, `m-cliente`, `pg-cliente`, `mesa/cliente.html`, `papel = 'cliente'` no servidor) ficaram, para não quebrar tiragens, materiais e links já existentes. Daqui em diante, escrever sempre "consulente".
- Compilada a pedido ("compile e junta na main e copie no eliphas app").
- **Como usar em tópicos** (`web/ajuda.js`): cada `h3` da tela vira um botão dentro do título (`aria-expanded`, `aria-controls`), e o texto até o próximo título fica escondido até abrir. Botão "Abrir todos os tópicos" / "Fechar todos". Ao entrar na tela, tudo começa fechado. O "+" e o "−" são só desenho (`content: '+' / ''`, o leitor de tela não lê). O tópico "Uma tiragem" foi dividido em: Uma tiragem; Embaralhar e cortar; Tirar as cartas com gestos; Mudar os gestos, a vibração e o volume; Chamada com o consulente. Para um tópico novo, basta um `<h3>` seguido dos parágrafos na tela `tela-como`.

## Versão 1.16 — Economia de bateria e tela mais limpa

- Pedido: pacote de bateria (testado num Poco X7 Pro, que esquentava um pouco) e tela com menos texto para quem enxerga (comentário de uma pessoa que enxerga). Compilada a pedido.
- **Tela mais limpa** (`web/economia.js`): parágrafos com a classe `explica` ganham antes deles um botão "Explicação" (`aria-expanded`, `aria-controls`). Com `body.enxuto`, o texto some e só o botão aparece; ao trocar de tela, fecham de novo. `enxuto` vale quando o TalkBack está desligado (`Ponte.leitorDeTela()` = `AccessibilityManager.isTouchExplorationEnabled()`; o Java avisa mudanças em `window.leitorMudou(bool)`). Com o TalkBack ligado, nada muda para quem ouve. Aparência, "Textos de explicação na tela": automático / sempre mostrar / sempre no botão (`CFG.explicacoes`). Para uma explicação nova ficar escondível, basta pôr `class="explica"` no parágrafo. Textos de estado (`at-estado`, `m-link-estado`, `hist-vazio`...) não são `explica`: continuam sempre na tela.
- **Economizar bateria** (Ajustes, Bateria; `CFG.economia`, ligado de fábrica): `Ponte.telaEconomica(true)` pede ao Android o modo de tela a 60 Hz (`preferredDisplayModeId` com a mesma resolução; o Poco tem 120 Hz); `body.economia` para as estrelas piscando e o brilho dos botões; o laço do monte desenha no máximo 60 vezes por segundo; vídeo da chamada 640×360 a 15 quadros (sem economia, 960×540 a 20).
- **Motor de som dorme**: `ctxAudio()` agenda `audio.suspend()` 20 s depois do último uso; o próximo som acorda. Ligado em silêncio, o AudioContext mantém a saída de som aberta.
- **Sensor da mesa** só fica ligado enquanto falta carta: completa a tiragem, desliga; ao desfazer, religa (`window.aoAtualizarMesa` em `economia.js`, e a condição em `PREPARAR.mesa`).
- **Vibração com efeitos prontos** (Android 11+, `Sacudir.vibrarEfeito(nome, n, espaco)` com `VibrationEffect.Composition`): `tique` (embaralhar, n toques), `corte` (2 cliques), `carta` (tirar), `travar` (baque, Android 12+), `virou` (tique leve). Respeita a força da vibração (escala 0–1). Sem suporte, devolve false e o JS usa o ritmo antigo (`vibrarFx` em `app.js`).
- **Aviso fixo na chamada** (`ChamadaServico.java`, serviço em primeiro plano do tipo microphone|camera, só com as permissões que o app já tem): liga quando a chamada começa e desliga ao acabar. Sem ele, o HyperOS (Xiaomi/Poco) pode fechar o app com a tela apagada e cortar a chamada. Manifesto: `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`, `FOREGROUND_SERVICE_CAMERA`. Não pede permissão de notificação: sem ela o aviso não aparece na gaveta, mas o serviço funciona.
- Tema novo **Noite profunda** (fundo preto puro: em tela AMOLED, preto gasta quase nada).
- Ajustes: a parte "Atualização do app" estava entre a chave do Gemini e o "Modelo" do Gemini; foi para depois do Modelo.
- Testada no Poco X7 Pro (dezembro de 2026): sem problemas. Ainda em aberto: se o HyperOS respeita o pedido de 60 Hz (se não, o laço do monte já limita); se as batidinhas a 200 leituras por segundo podem baixar (não mexi, para não perder precisão sem testar).
