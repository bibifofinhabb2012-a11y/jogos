---
name: copia-elliphas
description: Como funciona a cópia do repositório original (bibifofinhabb2012-a11y/jogos) no elliphas/apps e como forçar ou consertar essa cópia. Use só quando a pessoa falar do elliphas/apps ou da cópia.
---

# Cópia no `elliphas/apps`

- O `elliphas/apps` (privado, de outra pessoa) é uma cópia. O trabalho e o `origin` são o `bibifofinhabb2012-a11y/jogos` (público).
- O fluxo "Copiar do repositório original" (`.github/workflows/copiar-do-original.yml`, só roda lá) traz a `main` do original uma vez por dia, às 6h17 de Brasília. Quando a mesma linha mudou nos dois, vale a versão do original.
- Para copiar mudanças em `.github/workflows/`, o fluxo precisa do segredo `COPIA_TOKEN` no `elliphas/apps` (token da conta elliphas com Contents e Workflows em leitura e escrita). Sem ele, a cópia falha quando um fluxo muda; aí dá para copiar pela sessão do Claude, que envia direto.
- Copiar na hora: Actions do `elliphas/apps`, esse fluxo, "Run workflow".
- Os APKs chegam lá prontos em `downloads/`.
- Fluxos de APK só podem ser disparados à mão (`workflow_dispatch`) quando estão na `main`; nas outras branches, rodam com push na pasta do app.
- O fluxo `copia-atrasada.yml` (só no `elliphas/apps`, todo dia às 11h23 de Brasília) falha se algum commit do original estiver esperando há mais de 36 horas. Se ele falhar, rode o fluxo de cópia na mão. O `motivo-da-falha.yml` explica se foi a própria cópia que quebrou.
