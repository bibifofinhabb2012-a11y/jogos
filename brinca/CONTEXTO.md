# Brinca — contexto
- **O que faz:** busca, resultados e player (só áudio ou vídeo) de Pornhub, XVideos e xHamster, mais download do áudio (m4a em Música/Brinca) e tela Baixados. Acessível por TalkBack. Só para maiores de 18; tudo local, sem conta.
- **Tecnologia:** Java nativo (`br.brinca.app`), telas nativas. A busca lê o site numa WebView escondida (JS em `web/`); o som e o vídeo tocam por ExoPlayer a partir do endereço de mídia achado na página.
- **Integra com:** nada (app isolado). Auto-update por `downloads/brinca.json`.
- **Arquivos principais:** `MainActivity.java` (telas e player), `Site.java` (lê os resultados), `Nav.java` (WebView, bloqueio de hosts, cookie de idade), `Tocador.java` (player nativo, ExoPlayer), `Reproducao.java` (serviço de som em segundo plano e notificação), `Hls.java` (acha o endereço de mídia e baixa), `Audio.java` (tira o som e lista os baixados), `Baixador.java` (serviço de download), `web/site.json` (sites), `web/extrair-<site>.js`, `web/comum.js`.
- **Fluxo:** `brinca-apk.yml` (item `brinca-apk`), `downloads/brinca.apk`.
- **Detalhe:** `ANOTACOES.md`. Corrigir seletor de site: editar `web/`, rodar `python3 brinca/ferramentas/publicar-web.py`, commit e push de `downloads/brinca-web/` na main (não compila APK; os apps pegam ao abrir).

## Estado Atual
Versão 0.4 compilada e publicada na main (versionCode 5; `downloads/brinca.apk` e `downloads/brinca.json` já nela), a 0.3.1 e a 0.3 também já foram compiladas antes. A 0.3 foi testada no Poco: os três sites tocam. Na 0.3.1: atualização automática ao abrir, "Silenciar já" corrigido (zerava o volume e o botão Tocar não devolvia), botão "Fechar o app e apagar a busca". Na 0.4: aviso antes de tocar no alto-falante sem fone, gestos no player, seletores atualizáveis sem recompilar (`Remoto.java`, `downloads/brinca-web/`).

## Próximo Passo
Implementado (não compilado nem testado): "Tocar link copiado" na tela de busca (toca um link de vídeo direto da área de transferência, sem passar pela busca) e Ajustes > Adicionar site (cadastra nome/endereço/cookie de um site pra facilitar os links colados dele; não cria busca nesse site, só toca link). Código em `Nav.java`, `Dados.java`, `MainActivity.java`. Falta: compilar, testar no Poco (link de um dos 3 sites de fábrica, link de site não cadastrado, cadastrar e apagar um site). Depois disso: testar a 0.4 (aviso do alto-falante, gestos, seletores atualizáveis), baixar em paralelo, continuar de onde parou, playlists.
