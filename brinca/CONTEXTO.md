# Brinca — contexto
- **O que faz:** busca, resultados e player (só áudio ou vídeo) de Pornhub, XVideos e xHamster, mais download do áudio (m4a em Música/Brinca) e tela Baixados. Acessível por TalkBack. Só para maiores de 18; tudo local, sem conta.
- **Tecnologia:** Java nativo (`br.brinca.app`), telas nativas. A busca lê o site numa WebView escondida (JS em `web/`); o som e o vídeo tocam por ExoPlayer a partir do endereço de mídia achado na página.
- **Integra com:** nada (app isolado). Auto-update por `downloads/brinca.json`.
- **Arquivos principais:** `MainActivity.java` (telas e player), `Site.java` (lê os resultados), `Nav.java` (WebView, bloqueio de hosts, cookie de idade), `Tocador.java` (player nativo, ExoPlayer), `Reproducao.java` (serviço de som em segundo plano e notificação), `Hls.java` (acha o endereço de mídia e baixa), `Audio.java` (tira o som e lista os baixados), `Baixador.java` (serviço de download), `web/site.json` (sites), `web/extrair-<site>.js`, `web/comum.js`.
- **Fluxo:** `brinca-apk.yml` (item `brinca-apk`), `downloads/brinca.apk`.
- **Detalhe:** `ANOTACOES.md`. Corrigir seletor de site: editar `web/`, rodar `python3 brinca/ferramentas/publicar-web.py`, commit e push de `downloads/brinca-web/` na main (não compila APK; os apps pegam ao abrir).

## Estado Atual
Versão 0.4 na branch de trabalho (sem build); a 0.3.1 foi compilada (atualização automática ao abrir, Silenciar já corrigido, Fechar e apagar a busca) e a 0.3 foi testada no Poco: os três sites tocam. Novo na 0.4: aviso antes de tocar no alto-falante, gestos no player, seletores atualizáveis sem recompilar (`Remoto.java`, `downloads/brinca-web/`). Bug achado: "Silenciar já" zerava o volume e o botão Tocar não o devolvia (voltava a tocar mudo); corrigido na 0.3.1 (chacoalhar continua saindo do app, por escolha dela). Novo: atualização automática ao abrir (antes só havia o botão manual em Ajustes, por isso nada atualizava sozinho); botão "Fechar o app e apagar a busca" (mata o processo, apaga buscas, cookies e cache; mantém favoritos e baixados).

## Próximo Passo
Compilar a 0.3.1 sob ordem. Depois: baixar em paralelo, seletores atualizáveis sem recompilar, continuar de onde parou, playlists, aviso antes de tocar sem fone.
