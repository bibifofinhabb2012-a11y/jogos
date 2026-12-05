# Cena Falada: anotações

Gravador e editor de vídeo para quem usa leitor de tela. Pedido dela: "um gravador e editor de vídeo totalmente acessível", para gravar vídeos em geral e mandar para amigos.

## Como funciona

- Interface em `web/index.html` (o app lê `web/` direto como assets, servido em https://cena.local/). Ponte Java em `window.Android` (`Ponte.java`).
- Projeto = lista de clipes; clipe = {uri, ini, fim (ms da fonte), volume (0–200), textos[], desc}. Nada mexe no arquivo original: cortar só muda ini/fim; "tirar trecho" divide em dois clipes da mesma fonte. Desfazer: pilha de cópias do projeto em memória (40).
- Dados em `localStorage`: `cena.projetos`, `cena.config` (chave do Gemini fica só aí).
- Gravações em `getExternalFilesDir()/gravacoes/`; vídeos da galeria por content:// com permissão persistente. Exportados em Filmes/Cena Falada (MediaStore).

## Java

- `Gravador`: CameraX (VideoCapture + ImageAnalysis RGBA 640x480, sem Preview). Análise a cada 400 ms: rostos (ML Kit, modo rápido), luz, inclinação (acelerômetro), manda `window.guia(json)`. Se o aparelho não aguentar os dois casos de uso juntos, grava sem guia (`window.semGuia`). Rotação do vídeo segue o giro do celular até começar a gravar. Tela fica acesa durante a gravação; o bind é no ciclo de vida da Activity, então apagar a tela para a gravação (o arquivo fica).
- Direções do guia: câmera da frente, do ponto de vista da pessoa (imagem não espelhada: rosto à esquerda da imagem = pessoa para a própria direita); câmera de trás, para onde virar o celular.
- `Analise`: sem internet (ML Kit pelo Google Play Services: modelos baixados uma vez pelo Play Services, fora do APK; com os modelos embutidos o APK tinha 86 MB, agora 8). Rostos (ML Kit preciso, sorriso, olhos), texto (ML Kit latino), luz, cor predominante, nitidez (laplaciano em 96x96).
- `Descritor`: momento, clipe inteiro (linha do tempo) e câmera. IA = Gemini `generateContent` (`/v1beta/models/MODELO:generateContent`, `inline_data` JPEG, resposta em `candidates[0].content.parts[].text`), modelo padrão `gemini-4-hydrogen` (grátis); opções `gemini-3.5-flash-lite`, `gemini-3.8-flash`. Clipe com IA: até 24 quadros de 512 px; sem IA: 1 quadro a cada 2 s (até 60), juntando quadros parecidos.
- `Tocador`: ExoPlayer com ClippingConfiguration (tempos relativos ao clipe), posição guardada a cada 100 ms; `trecho(a,b)` para no fim.
- `Exportador`: Media3 Transformer. Sequência de clipes (Presentation para o tamanho final + OverlayEffect com `TextoNaTela`), volume por `ChannelMixingAudioProcessor` (1 ou 2 canais → 2), música em sequência com `setIsLooping(true)`. H.264 + AAC. `TextoNaTela` desenha o próprio bitmap (quebra de linha, centralizado, contorno e fundo) e mede o tempo a partir do primeiro quadro que o clipe desenha, para não depender da contagem de tempo da biblioteca.
- Versão 1.1, efeitos por clipe (`c.efeitos`: filtro, brilho, contraste, zoom, velocidade, entrada, saida), em `Efeitos` e no `Exportador`. Ordem do vídeo: zoom (`Crop`) → `Fundo` → filtros → Presentation → textos e `Escurecer` (overlay preto com alpha) → velocidade por último, para textos e fades contarem no tempo original do clipe. Som: fade (`GainProcessor`) → volume → velocidade. No editor só velocidade e volume se ouvem (`setPlaybackParameters`).
- `Fundo` (troca de fundo): ML Kit selfie segmentation (`segmentation-selfie` embutido, único jeito; ele traz `libxeno_native.so` e o APK passou de 6 para uns 45 MB) num `ByteBufferGlEffect`. Máscara em 256 px, mistura no shader. Modos: desfocar, imagem (foto ou cor, já cortada no tamanho do clipe) e transparente (só alpha = pessoa) para vídeo de fundo: o vídeo vai numa segunda sequência da composição (camada de baixo, `setIsLooping`, sem som). Fundo é do projeto (`P.fundo`); cada clipe pode desligar (`c.fundo === false`).
- `Biblioteca`: busca no Pixabay (`/api/`, `/api/videos/`, `lang=pt`) e no Pexels (`/v1/search`, `/v1/videos/search`, cabeçalho Authorization só com a chave), 12 resultados; a IA descreve as miniaturas numa chamada só (linhas "n: descrição"). Baixa para `filesDir/fundos`. Imagem por IA: `POST /v1beta/interactions` com `response_format` imagem, modelo `gemini-nano-banana-2.1`; a imagem é procurada em qualquer `data` com tipo imagem na resposta (formato não conferido em aparelho). Geração de imagem não tem plano grátis no Gemini: avisado na tela.
- Versão 1.2, lives. `AoVivo`: RootEncoder 2.8.2 (JitPack) `MultiStream` com Camera2Source e MicrophoneSource, um cliente RTMP por rede (YouTube, Twitch, Facebook, outro), todas com o mesmo codificador. 480p 1,2 Mbps, 720p 2,5, 1080p 4,5; `BitrateAdapter` baixa a taxa com congestionamento; `reTry(5000)` até 30 vezes; cópia local com `startRecord` vira projeto. Atenção: `MultiStream.stopStream(tipo, i)` nunca para o codificador (confere `isStreaming` antes de desconectar), por isso no fim chamamos também `stopStream()` da base. Antes de entrar ao vivo o guia usa o `Gravador` (CameraX); ao entrar, ele fecha e a câmera passa ao RootEncoder (900 ms de folga). Guia durante a live: `takePhoto` a cada 600 ms + ML Kit. `ServicoLive`: serviço em primeiro plano (câmera|microfone), wake lock e Wi-Fi lock, para a live seguir com a tela apagada.
- Servidores padrão (editáveis em Configurações): YouTube `rtmps://a.rtmps.youtube.com:443/live2` (não confirmado nas páginas do Google, que mandam copiar do YouTube Studio), Twitch `rtmps://ingest.global-contribute.live-video.net:443/app` (exemplo da documentação da Twitch), Facebook `rtmps://live-api-s.facebook.com:443/rtmp/` (o mais usado; a documentação da Meta não cita um fixo). URL = servidor + "/" + chave.
- `Comentarios`: Twitch por IRC com TLS (`irc.chat.twitch.tv:6697`), login anônimo `justinfan` (funciona, mas não é documentado pela Twitch). YouTube pela Data API com chave: `channels?forHandle` → `search?eventType=live` (100 unidades) → `videos?part=liveStreamingDetails` (activeLiveChatId, concurrentViewers) → `liveChat/messages` a cada ≥6 s (5 unidades; cota de 10 mil por dia dá umas 3 horas). Facebook: sem leitura (exige app revisado pela Meta). `Voz`: TextToSpeech do app, com uso de acessibilidade.
- Versão 1.3, ajustes da câmera. Gravação (CameraX): `Gravador.opcoes()` lê lanterna, força (`getMaxTorchStrengthLevel`), zoom, compensação de exposição em EV, estabilização (`Recorder.getVideoCapabilities().isStabilizationSupported`) e 60 qps; `ajustar(nome, valor)` guarda e reaplica a cada vez que liga (zoom, exposição, foco por `FocusMeteringAction`, balanço de branco por `Camera2CameraControl`). Estabilização, 60 qps e espelhar entram no `VideoCapture.Builder`: mudar reabre a câmera (`configurarCamera` antes de `abrirCamera`); se o bind falhar com eles, volta sem. Live (Camera2Source): lanterna, zoom, exposição (passo lido das características da câmera), foco automático ou travado, balanço de branco, estabilização. Lanterna automática: liga quando a luz medida no guia fica abaixo de 40 e não desliga sozinha. Luz da tela: sobreposição branca sem toque e brilho da janela no máximo. Temporizador só na página. O painel `#ajustes-camera` é um só e muda de tela (gravar ou live). HDR, modo noturno e retrato ficaram de fora: as extensões do CameraX não valem para vídeo, e HDR complicaria a exportação.
- Versão 1.4, controle Bluetooth. `MainActivity.dispatchKeyEvent` entrega à página (`window.botaoControle(codigo)`) só as teclas que ela pediu com `capturarControle` (nas telas de gravar e live): volume +/−, câmera, botão de fone, tocar/pausar e as aprendidas (`aprenderBotao` → `window.botaoAprendido`). Ignora repetição e toques a menos de 600 ms (controles que mandam dois códigos). Fora dessas telas, as teclas seguem normais.
- Versão 1.5, bipes. Os avisos durante a gravação e a live passaram de vibração para bipes (Web Audio na página; padrão "bipes", quem tinha "vibracao" foi migrado uma vez). Com fone (`temFone`, `window.foneMudou` por AudioDeviceCallback), bipes de direção a cada 650 ms: pan = (x − 0,5)·2,4, que é o lado para onde ir nas duas câmeras (mesma lógica do texto do guia); altura 660 Hz · 2^((0,47 − y)·2,2), agudo = subir; borda do quadro: onda quadrada a cada 260 ms; centro: duas notas subindo uma vez; sem rosto: duas notas descendo a cada 2,5 s. Com direção ativa, os alertas de "fora" e "sem rosto" não tocam em dobro. Sem fone, os bipes saem no alto-falante e entram no vídeo (avisado na tela).

## Não testado em aparelho (conferir quando ela usar)

- CameraX gravando + analisando junto em celulares mais simples.
- Texto na tela no tempo certo depois de cortes.
- Exportação com clipes de tamanhos diferentes e música curta repetindo.
- 1.4: se o TalkBack deixa o app receber o botão de volume do controle (o atalho dele é os dois volumes juntos).
- 1.2: live inteira (troca de câmera Gravador → RootEncoder, rotação em pé, câmera da frente espelhada ou não no guia, RTMPS em cada rede, chat).
- 1.1: tudo de efeitos e fundo. Principais riscos: velocidade junto com a troca de fundo, vídeo de fundo (composição com duas camadas de vídeo), formato da resposta da geração de imagem, rapidez da segmentação na exportação.

## Testes aqui

- O Android SDK pode ser instalado nesta máquina (cmdline-tools em /opt/android; `sdkmanager "platforms;android-35" "build-tools;35.0.0"`) e `./gradlew assembleDebug` compila. Gradle baixa o resto.
- Página: Playwright com `window.Android` simulado (script do teste na sessão: grava, corta, divide, tira trecho, textos, desfazer, descrever, exportar).

## Publicar

- Fluxo `cena-falada-apk.yml` (item `cena-falada-apk`), assinatura fixa pelo segredo `VOZ_FRASE` (mesma frase, script com outro sal: `ferramentas/chave_assinatura.py`). Conferir `chave.txt` no artefato.
- Certificado da chave fixa (SHA-256): `b65a439106b19132a7a82d1212e03dc91a01edd19ee88b26e9ee102efb2d890d`. Se vier outro, a frase mudou: não publicar.
- APK em `downloads/cena-falada.apk`, link direto pela branch.

## Ideias para depois

- Ouvir a emenda entre dois clipes; tocar o projeto inteiro antes de exportar.
- Narração gravada por cima; fotos no meio do vídeo; transições que misturam dois clipes (hoje é escurecer e clarear).
- Revisão automática do vídeo pronto (tela preta, som estourado).
