---
name: novo-app
description: Cria um app novo no repositório (pasta, CONTEXTO.md, fluxo de build, teste de acessibilidade, lista dos hooks). Use só quando a pessoa pedir um app novo.
---

# App novo

Antes, leia `CONVENCOES.md` (§1 a §6). Esta skill é a exceção à regra de não ler outros apps: leia só a lista de arquivos (`git ls-files <modelo>`) e os arquivos de configuração do app modelo.

## Escolha o modelo
- Página em WebView (HTML/JS lido como assets): copie a estrutura do `figurinhas/`.
- Java nativo (views nativas, sem WebView): copie a do `dobi/`.
- Troque pacote (`br.<app>.app`), nome, ícone e `applicationId`. Não copie histórico, `ANOTACOES.md` nem `downloads/`.

## Lista de passos
1. Pasta `<app>/` com `app/build.gradle` (`versionCode 1`, `versionName`), `build.gradle`, `settings.gradle`, `gradle.properties`, `gradlew`, `novidades.txt`, `ferramentas/chave_assinatura.py` (assinatura pela `VOZ_FRASE`) e, se for página, `web/index.html` com `viewport-fit=cover` e região `#status` com `aria-live`.
2. `CONTEXTO.md` curto (o que faz, tecnologia, arquivos principais, fluxo, Estado Atual, Próximo Passo) e `ANOTACOES.md` com Resumo no topo.
3. Fluxo `.github/workflows/<app>-apk.yml`, copiado do app modelo, com o nome do item `<app>-apk`. Acrescente o nome dele em `motivo-da-falha.yml`. O app deve gravar `downloads/<app>.json` como os outros.
4. Página em WebView: uma linha em `_padroes/a11y/apps.js` (`entrada`, `modo`, `seletor` ou `raiz`, `rigido`) e o nome do app na lista `for app in ...` de `.claude/hooks/testar-apps.sh`. Java nativo: o nome na lista `for app in lancador dobi atendente` do mesmo arquivo.
5. Mapa de pastas do `CLAUDE.md` e, se for o caso, `_padroes/automacoes.md`.
6. Leia `_padroes/acessibilidade.md`: rótulo em todo controle, anúncio de cada ação, foco no lugar certo, barras do sistema transparentes (`CONVENCOES.md` §2), sem suposição de gênero nos textos.
7. Teste o que der aqui: `javac` com o `android.jar` (Java) ou `node _padroes/a11y/rodar.js <app>` (página). Rode `fecha.sh`.

Nunca compile nem envie para a `main` sem ordem direta. Diga ao fim o que não foi testado.
