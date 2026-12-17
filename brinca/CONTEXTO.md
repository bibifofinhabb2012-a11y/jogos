# Brinca — contexto
- **O que faz:** busca, resultados e player (só áudio ou vídeo) de Pornhub, XVideos e xHamster, mais download do áudio (m4a em Música/Brinca) e tela Baixados. Acessível por TalkBack. Só para maiores de 18; tudo local, sem conta.
- **Tecnologia:** Java nativo (`br.brinca.app`), telas nativas; o site roda em páginas WebView escondidas, lidas e controladas por JS em `web/` (assets).
- **Integra com:** nada (app isolado). Auto-update por `downloads/brinca.json`.
- **Arquivos principais:** `MainActivity.java` (telas e player), `Site.java` (lê os resultados), `Nav.java` (WebView, bloqueio de hosts, cookie de idade), `Reproducao.java` (serviço de som em segundo plano), `Hls.java` (baixa o vídeo pelo menor stream), `Audio.java` (tira o som e lista os baixados), `Baixador.java` (serviço de download), `web/site.json` (sites), `web/extrair-<site>.js`, `web/comum.js`, `web/controle.js`.
- **Fluxo:** `brinca-apk.yml` (item `brinca-apk`), `downloads/brinca.apk`.
- **Detalhe:** `ANOTACOES.md`.

## Estado Atual
Versão 0.2 escrita e compilada com javac (branch de trabalho, sem build). Testado aqui no site real: leitura dos resultados dos 3 sites (30, 29 e 46 itens) e o download (Pornhub .ts, XVideos mp4, xHamster fMP4; todos com som AAC). NÃO testado: extração do som com MediaExtractor/MediaMuxer, MediaStore, MediaPlayer, o player no WebView e o TalkBack (só no aparelho).

## Próximo Passo
Compilar sob ordem e testar no Poco; voltar com "Copiar relatório" se algo falhar. Depois: baixar pedaços em paralelo (Pornhub levou 86 s para 15 min), fone/volume, atualizar seletores sem recompilar.
