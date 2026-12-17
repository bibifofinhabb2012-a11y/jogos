# Brinca

## Resumo (memória rápida)
- **O que é:** app Android acessível para buscar e ouvir/ver vídeos de Pornhub, XVideos e xHamster. Telas: busca (com botão de site), resultados, player, baixados, favoritos, ajustes.
- **Como funciona:** duas WebViews escondidas (`Site` lê resultados com `web/extrair.js`; o player usa `web/controle.js` sobre o `<video>` da página). A interface é toda nativa.
- **Privacidade:** sem conta, sem envio; histórico e favoritos só em `SharedPreferences`; notificação discreta ("Brinca") por padrão; chacoalhar ou "Silenciar já" pausa e vai para o fundo.
- **Bloqueio:** só os hosts do site em uso (`web/site.json`) carregam; o resto é barrado e listado no relatório. Ajuste "Bloquear anúncios" desliga isso se algum vídeo não tocar.
- **Idade:** confirmação própria na primeira abertura; o cookie de maioridade do site é posto pelo app (`Nav.marcarMaioridade`) e o JS clica no aviso se aparecer.
- **Versão atual:** 0.2 (0.1 compilada). APK `downloads/brinca.apk`, assinado por `VOZ_FRASE`.

## Sites e seletores (conferidos no site real em 17/12/2026)
- **Pornhub:** `li.pcVideoListItem`, `.duration`; visualizações não vêm na lista. Vídeo: só HLS (240p a 1080p, som junto, sem faixa só de áudio), mp4 vem vazio sem login. Tem um `<video>` de anúncio (`pre_videos`) que o `controle.js` ignora.
- **XVideos:** `div.thumb-block[data-eid]`, página começa em 0 (`p=`). Vídeo: `setVideoUrlLow('...mp4')` (mp4 direto) e `setVideoHLS`.
- **xHamster:** os blocos só são desenhados ao rolar, então `extrair-xh.js` lê `window.initials.searchResult.videoThumbProps`. Vídeo: m3u8 com `_TPL_` e `multi=...` (escolhe a menor altura), pedaços fMP4 com `EXT-X-MAP`.
- **Download (`Hls.java`):** acha o mp4 ou os m3u8 na página, escolhe a menor banda, baixa em ordem (AES-128 suportado), `Audio.extrair` copia a faixa AAC para .m4a sem recodificar, `Audio.salvar` põe em Música/Brinca (MediaStore no Android 10+).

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
