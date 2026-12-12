---
name: nova-versao
description: Passo a passo para lançar uma versão nova de um app Android do repositório (subir versão, novidades, testar, enviar, link do fluxo). Use só quando a pessoa mandar compilar ou lançar uma versão.
---

# Versão nova de um app

Só vale com ordem direta ("compile", "lance"). Sem ela: commits com `[skip ci]`, só na branch de trabalho.

1. Leia o `CONTEXTO.md` do app e o Resumo do `ANOTACOES.md`.
2. Suba `versionCode` e `versionName` em `<app>/app/build.gradle`.
3. Atualize as novidades (`<app>/novidades.txt`, quando existir) e o "Estado Atual" do `CONTEXTO.md`.
4. Apps que se atualizam sozinhos leem `downloads/<app>.json` (versionCode, versionName, url, sha256, novidades): o fluxo escreve; confira se o app tem esse json.
5. Teste o que der aqui antes: Android com `javac` e os jars da sessão; páginas com Playwright; bot com `npm test`; C++ com `--roteiro`.
6. Meu Bebê: copie `meu-bebe/web/meu-bebe.html` para `meu-bebe/app/src/main/assets/index.html`.
7. Commit sem `[skip ci]`, push na `main`, e mande o link da execução do GitHub Actions (item `<app>-apk`).
8. APK assinado pela frase `VOZ_FRASE` (confira `chave.txt` no artefato do Voz Inteira antes de publicar); link direto em `downloads/<app>.apk`.
9. Atendente: o bot (`atendente-programa.yml`) e o APK (`atendente-apk.yml`) são dois fluxos; os dois contam como compilar.
10. Se a versão veio de uma ideia do `CADERNO.md`, passe-a para "Feitas" com a versão.
