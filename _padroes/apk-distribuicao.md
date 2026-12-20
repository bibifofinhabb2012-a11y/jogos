# Peso do repositório e distribuição dos APKs

Medido em 20/12/2026: `.git` com 3,98 GiB (pacote de 1,18 GiB) em 1.191 commits. Cada build de app grava o APK (uns 50 MB) em `downloads/` e o histórico guarda todas as versões antigas. Isso deixa mais lento qualquer clone ou busca, inclusive o início de uma sessão na nuvem.

## Por que não dá para trocar já (descoberta)
- Os apps instalados montam sozinhos o endereço `.../raw/main/downloads/<app>.apk` e leem só `downloads/<app>.json` (sem campo `url`). Se o APK sair de `downloads/`, **os apps já instalados deixam de se atualizar**, e só uma instalação manual conserta.
- Quase todos os apps usam `HttpURLConnection`, e 9 pontos chamam `setInstanceFollowRedirects(true)`, então seguir o redirecionamento de uma Release do GitHub provavelmente funciona. Não foi testado.

## Plano seguro em duas fases (precisa da sua ordem para cada uma)
1. **Fase 1, junto da próxima versão de cada app:** o atualizador passa a ler `url` do json e, se não houver, usa o endereço antigo. Nenhum APK sai de `downloads/` ainda.
2. **Fase 2, só quando todos os apps instalados já estiverem na versão da fase 1:** o fluxo de build publica o APK numa Release do GitHub (uma por app, ativo substituído a cada versão), grava `url` e `sha256` no json e para de commitar o APK. A página de download manual passa a apontar para a Release.
3. **Opcional, separado e destrutivo:** reduzir o histórico existente (`git filter-repo` com força no `origin`). Reescreve a história e invalida clones e branches; só com ordem direta e depois de combinar uma data.

## Enquanto isso
Nada muda. O fluxo semanal e o `status-apps.sh` seguem normais.
