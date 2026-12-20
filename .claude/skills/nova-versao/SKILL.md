---
name: nova-versao
description: Lança versão nova de um app Android do repositório (sobe versão, confere novidades, testa, envia, link do fluxo). Use só quando a pessoa mandar compilar ou lançar.
---

# Versão nova de um app

Só vale com ordem direta ("compile", "lance"). Sem ela: commits com `[skip ci]`, só na branch de trabalho.

1. Rode `bash _padroes/ferramentas/nova-versao.sh <app> [versionName]`. Ele sobe `versionCode` e `versionName` em `<app>/app/build.gradle`, copia o HTML do Meu Bebê para `assets/index.html`, e lista o que falta (novidades, `CONTEXTO.md`, `downloads/<app>.json`). Não comita nem compila.
2. Resolva o que ele listou como FALTA: escreva `<app>/novidades.txt` e o "Estado Atual" do `CONTEXTO.md` (leia só o `CONTEXTO.md` e o Resumo do `ANOTACOES.md`).
3. Teste o que der aqui antes: Android com `javac` e os jars da sessão; páginas com Playwright; bot com `npm test`; C++ com `--roteiro`.
4. Rode `bash _padroes/ferramentas/fecha.sh <app> "mensagem"` e depois `bash _padroes/ferramentas/compila-app.sh <app> --ordem-direta`. Ele confere versão, novidades e `CONTEXTO.md`, envia só a pasta do app para a `main` (sem `[skip ci]`, que dispara o build) e imprime o link da execução do GitHub Actions. Mande o link. Já gere também a página `diag <app>` (skill `diag`, versão nova) e mande o link dela junto, para a lista de conferência estar pronta quando o APK chegar no celular. Se perguntarem se deu certo, rode `bash _padroes/ferramentas/build-status.sh <app>`.

Casos especiais:
- APK assinado pela frase `VOZ_FRASE`: confira `chave.txt` no artefato do Voz Inteira antes de publicar. Link direto em `downloads/<app>.apk`.
- Atendente: o bot (`atendente-programa.yml`) e o APK (`atendente-apk.yml`) são dois fluxos; os dois contam como compilar.
- Se a versão veio de uma ideia do `CADERNO.md`, passe-a para "Feitas" com a versão.
