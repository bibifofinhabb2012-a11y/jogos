# Brinca — contexto
- **O que faz:** busca, navegação pelos resultados e player (só áudio ou vídeo) do Pornhub, acessível por TalkBack. Só para maiores de 18; tudo local, sem conta.
- **Tecnologia:** Java nativo (`br.brinca.app`), telas nativas; o site roda em páginas WebView escondidas, lidas e controladas por JS em `web/` (assets).
- **Integra com:** nada (app isolado). Auto-update por `downloads/brinca.json`.
- **Arquivos principais:** `MainActivity.java` (telas e player), `Site.java` (lê os resultados), `Nav.java` (WebView, bloqueio de hosts, cookie de idade), `Reproducao.java` (serviço de som em segundo plano), `web/site.json`, `web/extrair.js`, `web/controle.js`.
- **Fluxo:** `brinca-apk.yml` (item `brinca-apk`), `downloads/brinca.apk`.
- **Detalhe:** `ANOTACOES.md`.

## Estado Atual
Versão 0.1 escrita e compilada com javac; JS testado só com página de mentira. NADA foi testado no site real nem no aparelho (a sessão não alcança o site).

## Próximo Passo
Compilar sob ordem, testar no Poco e voltar com o "Copiar relatório" (Ajustes) se algo falhar. Ajustar seletores em `web/extrair.js` e `web/controle.js` conforme o site real.
