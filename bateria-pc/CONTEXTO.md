# Bateria PC — contexto
- **O que é:** estúdio de bateria eletrônica para estudar tocando em cima de músicas, acessível com NVDA. Reaper + OSARA + SWS, depois script "Sessão de bateria" e app de estudo.
- **Equipamento:** bateria eletrônica com módulo (saída MIDI DIN, saída P10, fone P2), interface M-Audio Fast Track Pro (2 entradas combo, MIDI in/out, fone P10), fone Fifine USB para o NVDA. Modelo do módulo: aguardando foto.
- **PC alvo:** Windows com NVDA, C: com pouco espaço: tudo em outro disco (padrão: D:, e a pasta %APPDATA%\REAPER do C: vira junção para D:\bateria-pc\reaper-config), pasta `bateria-pc`.
- **Arquivos:** `instalar.ps1` (idempotente: Reaper em `<Base>\reaper`, OSARA e SWS no REAPER do `%APPDATA%`, ASIO4ALL via winget, relatório na área de transferência).

## Estado Atual
- Instalador agora baixa 3 kits SFZ CC0 da Karoryfer (Big Rusty, Unruly, Swirly; uns 2,2 GB) em `<Base>\kits`. `-SemKits` pula. Links do GitHub conferidos (HTTP 200); extração com Expand-Archive não testada no Windows.
- Objetivo confirmado: usar o módulo só como MIDI e tocar com kits externos; importador SFZ no Reaper (um ReaSamplOmatic5000 por região) é o próximo código.
- `instalar.ps1` escrito, sem teste no Windows. Pontos incertos: instalação silenciosa (`/S`) do OSARA e do SWS; se falhar, ele abre o instalador normal e explica no relatório.
- Falta o driver oficial da Fast Track Pro (download manual no site da M-Audio).
- Ideia do som: NVDA no Fifine USB, Reaper no ASIO da Fast Track, fone da Fast Track no P10 (adaptador P2 para P10).

## Próximo Passo
- Rodar o instalador no PC e conferir o relatório.
- Receber a foto do módulo e achar o mapa de notas MIDI dos pads.
- Script de Reaper "Sessão de bateria" (faixas, música, gravação, fala).
- Depois: app de estudo (metrônomo com retorno adiantado/atrasado).
