# Brinca

## Resumo (memória rápida)
- **O que é:** app Android acessível para buscar e ouvir/ver vídeos de Pornhub, XVideos e xHamster. Telas: busca (com botão de site), resultados, player, baixados, favoritos, ajustes.
- **Como funciona:** uma WebView escondida lê os resultados (`Site`, `web/extrair-<site>.js`). O player é nativo (`Tocador`, ExoPlayer): `Hls.achar` lê a página do vídeo, acha o mp4 ou a lista HLS e o app toca esse endereço, em só áudio (menor qualidade, faixa de vídeo desligada) ou com vídeo (qualidade média, SurfaceView). A interface é toda nativa.
- **Por que não a página do site:** no 0.2 o `<video>` do site não carregava a mídia na WebView (duração 0) e `play()` era interrompido. O download já resolvia o endereço certo, então o 0.3 usa o mesmo.
- **Privacidade:** sem conta, sem envio; histórico e favoritos só em `SharedPreferences`; notificação discreta ("Brinca") por padrão; chacoalhar ou "Silenciar já" pausa e vai para o fundo.
- **Bloqueio:** só os hosts do site em uso (`web/site.json`) carregam; o resto é barrado e listado no relatório. Ajuste "Bloquear anúncios" desliga isso se algum vídeo não tocar.
- **Idade:** confirmação própria na primeira abertura; o cookie de maioridade do site é posto pelo app (`Nav.marcarMaioridade`) e o JS clica no aviso se aparecer.
- **Versão atual:** 0.3.1 (0.3 testada no Poco: três sites tocam, tela apagada ok; achado: Silenciar já deixava mudo). APK `downloads/brinca.apk`, assinado por `VOZ_FRASE`.

## Seletores atualizáveis (0.4)
- Os arquivos `web/site.json`, `comum.js` e `extrair-*.js` (e o padrão do mp4 direto, no `site.json`) são copiados por `ferramentas/publicar-web.py` para `downloads/brinca-web/` com `versao.json` (versão e SHA-256). `Remoto.java` baixa ao abrir (e em Ajustes) se a versão de lá for maior que a do app e a guardada, confere o SHA, guarda em `files/web/` e `Nav.recarregar` relê. App novo (versionCode diferente) descarta o guardado. Ajustes tem "Voltar aos seletores de fábrica".
- Não está nos seletores (é Java): o jeito de escolher a qualidade e baixar os pedaços (`Hls.java`).
- Cuidado: `downloads/` fica fora do filtro do fluxo, então publicar seletores não compila APK.

## Aviso do alto-falante e gestos (0.4)
- `temFone()` olha as saídas de áudio (cabo, USB, Bluetooth, aparelho auditivo, BLE). Pergunta ao abrir o player e ao tocar depois de pausa; botões da notificação e do fone não perguntam. O "sim" vale até aparecer um fone.
- Gestos: `areaGestos()` no player (toque duplo, deslizar, segurar). Com TalkBack a área age por ações e toque duplo; os gestos de deslizar do próprio TalkBack não chegam à área.

## Atualização automática
- `Atualizar.java` (igual ao Figurinhas). No 0.3 e antes só existia o botão manual em Ajustes; a verificação ao abrir foi acrescentada no 0.3.1 (`MainActivity.procurarAtualizacao`, `decidirInstalacao`, botão na busca).
- Instala sozinho só se o Android 12+ aceitar sem perguntar (o app foi instalado por ele mesmo, não pelo Chrome) e nada estiver tocando. A primeira atualização depois de baixar o APK pelo navegador sempre pede confirmação (e a permissão "instalar apps desta fonte"); as seguintes são silenciosas.

## Sites e seletores (conferidos no site real em 17/12/2026)
- **Pornhub:** `li.pcVideoListItem`, `.duration`; visualizações não vêm na lista. Vídeo: só HLS (240p a 1080p, som junto, sem faixa só de áudio), mp4 vem vazio sem login. Tem um `<video>` de anúncio (`pre_videos`) que o `controle.js` ignora.
- **XVideos:** `div.thumb-block[data-eid]`, página começa em 0 (`p=`). Vídeo: `setVideoUrlLow('...mp4')` (mp4 direto) e `setVideoHLS`.
- **xHamster:** os blocos só são desenhados ao rolar, então `extrair-xh.js` lê `window.initials.searchResult.videoThumbProps`. Vídeo: m3u8 com `_TPL_` e `multi=...` (escolhe a menor altura), pedaços fMP4 com `EXT-X-MAP`.
- **Download (`Hls.java`):** acha o mp4 ou os m3u8 na página, escolhe a menor banda, baixa em ordem (AES-128 suportado), `Audio.extrair` copia a faixa AAC para .m4a sem recodificar, `Audio.salvar` põe em Música/Brinca (MediaStore no Android 10+).

## Para conferir no aparelho (0.3)
- O ExoPlayer tocar o HLS .ts do Pornhub, o mp4 do XVideos e o fMP4 com AV1 do xHamster (com a faixa de vídeo desligada) e funcionar com a tela apagada.
- Referer: o Pornhub entrega os pedaços só com Referer? (o download funcionou com ele).
- No modo com vídeo, a imagem aparecer na SurfaceView; ao mudar de só áudio para vídeo no meio, continua na qualidade baixa até abrir de novo.

## Do 0.2 (conferido pelo relatório)
- Busca em 2,8 s com 30 resultados; download de 13,5 MB em 7,3 s e .m4a de 7,8 MB gravado em Música/Brinca pelo MediaStore: ok no Android 17.

## Para conferir no aparelho (0.2)
- `MediaExtractor` abrir o .ts do Pornhub e o fMP4 com AV1 do xHamster e achar a faixa de áudio; `MediaMuxer` gravar o m4a (testado só com ffmpeg: a cópia da faixa funciona).
- Se o MediaStore deixa listar e apagar os baixados depois de atualizar o app.
- Velocidade do Pornhub (86 s para 15 min): baixar em paralelo se incomodar.
- Se `controle.js` escolhe o `<video>` certo no WebView de verdade (xHamster ainda não testado com vídeo carregado).

## Para conferir no aparelho (0.1)
- Seletores de resultados (`li.pcVideoListItem`, `a[href*=viewkey]`, `.duration`, `.views`) no site real e na versão móvel.
- Se o `<video>` toca sem toque do usuário na WebView e se continua com a tela apagada (serviço de primeiro plano + `MediaSession`).
- Se o site entrega o vídeo em HLS/mp4 que a WebView toca, ou se exige captcha/verificação de idade por região.
- Se o bloqueio por lista de hosts quebra algum servidor de vídeo (aparece em "Endereços bloqueados" no relatório).
- Foco do TalkBack depois de refazer a tela do player (hoje refaz tudo a cada mudança).

## Ideias adiadas
- PIN ou biometria ao abrir; extrator nativo (ExoPlayer) para áudio sem WebView; outros sites.
