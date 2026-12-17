# Brinca — contexto
- **O que faz:** busca, resultados e player (só áudio ou vídeo) de Pornhub, XVideos e xHamster, mais download do áudio (m4a em Música/Brinca) e tela Baixados. Acessível por TalkBack. Só para maiores de 18; tudo local, sem conta.
- **Tecnologia:** Java nativo (`br.brinca.app`), telas nativas. A busca lê o site numa WebView escondida (JS em `web/`); o som e o vídeo tocam por ExoPlayer a partir do endereço de mídia achado na página.
- **Integra com:** nada (app isolado). Auto-update por `downloads/brinca.json`.
- **Arquivos principais:** `MainActivity.java` (telas e player), `Site.java` (lê os resultados), `Nav.java` (WebView, bloqueio de hosts, cookie de idade), `Tocador.java` (player nativo, ExoPlayer), `Reproducao.java` (serviço de som em segundo plano e notificação), `Hls.java` (acha o endereço de mídia e baixa), `Audio.java` (tira o som e lista os baixados), `Baixador.java` (serviço de download), `web/site.json` (sites), `web/extrair-<site>.js`, `web/comum.js`.
- **Fluxo:** `brinca-apk.yml` (item `brinca-apk`), `downloads/brinca.apk`.
- **Detalhe:** `ANOTACOES.md`.

## Estado Atual
Versão 0.3 escrita e compilada com javac (branch de trabalho, sem build). O relatório do 0.2 no Poco (Android 17) mostrou: busca, download e gravação do .m4a funcionam; o player pela WebView do site NÃO tocava (vídeo com duração 0, o site não carregava a mídia). O 0.3 troca por player nativo (ExoPlayer). NÃO testado: o player nativo, o vídeo na tela, o TalkBack.

## Próximo Passo
Compilar sob ordem e testar no Poco os três sites, só áudio e com vídeo, tela apagada e fone. Depois: baixar em paralelo, seletores atualizáveis sem recompilar, continuar de onde parou, playlists.
