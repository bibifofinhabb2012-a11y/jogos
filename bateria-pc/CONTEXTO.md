# Bateria PC — contexto
- **O que é:** estúdio de bateria eletrônica para estudar tocando em cima de músicas, acessível com NVDA. Reaper + OSARA + SWS, depois script "Sessão de bateria" e app de estudo.
- **Equipamento:** bateria eletrônica com módulo (saída MIDI DIN, saída P10, fone P2), interface M-Audio Fast Track Pro (2 entradas combo, MIDI in/out, fone P10), fone Fifine USB para o NVDA. Modelo do módulo: aguardando foto.
- **PC alvo:** Windows com NVDA, C: com pouco espaço: tudo em outro disco (padrão: D:, e a pasta %APPDATA%\REAPER do C: vira junção para D:\bateria-pc\reaper-config), pasta `bateria-pc`.
- **Arquivos:** `instalar.ps1` (idempotente: Reaper em `<Base>\reaper`, OSARA e SWS no REAPER do `%APPDATA%`, ASIO4ALL via winget, relatório na área de transferência).

## Estado Atual
- Módulo da bateria: marca Seven (foto vista), sem modelo nem mapa MIDI no painel. Solução: `reaper/aprender-pads.lua` (fala a peça, grava a nota MIDI que chegou, salva `bateria-mapa.txt` na pasta de recursos do Reaper). Lógica testada com Reaper simulado; no Reaper de verdade não testado (MIDI_GetRecentInputEvent, gfx, osara_outputMessage).
- O instalador baixa os scripts de `reaper/` da branch `claude/friendly-tesla-cr3340` (trocar a URL para `main` quando a branch for mesclada) e os registra no `reaper-kb.ini` (formato da linha SCR não testado; se não aparecer na lista de ações, carregar o .lua manualmente em Ações, Carregar script).
- Instalador agora baixa 3 kits SFZ CC0 da Karoryfer (Big Rusty, Unruly, Swirly; uns 2,2 GB) em `<Base>\kits`. `-SemKits` pula. Links do GitHub conferidos (HTTP 200); extração com Expand-Archive não testada no Windows.
- Objetivo confirmado: usar o módulo só como MIDI e tocar com kits externos; importador SFZ no Reaper (um ReaSamplOmatic5000 por região) é o próximo código.
- `instalar.ps1` escrito, sem teste no Windows. Pontos incertos: instalação silenciosa (`/S`) do OSARA e do SWS; se falhar, ele abre o instalador normal e explica no relatório.
- Falta o driver oficial da Fast Track Pro (download manual no site da M-Audio).
- Ideia do som: NVDA no Fifine USB, Reaper no ASIO da Fast Track, fone da Fast Track no P10 (adaptador P2 para P10).

- Instalador já rodado no PC: Reaper, OSARA e SWS ok em `D:\bateria-pc`, configuração redirecionada para o D. ASIO4ALL não instalou (só reserva). Os 3 kits e o script aprender pads foram adicionados depois; a pessoa ainda precisa rodar o instalador de novo para recebê-los.
- Pendências da pessoa: instalar o driver M-Audio Fast Track Pro, ativar a entrada MIDI da Fast Track nas preferências do Reaper, rodar "Bateria: aprender pads" e contar o resultado.
- Objetivo confirmado: módulo só como MIDI, sons de kits externos (SFZ) montados por script no Reaper.

## Próximo Passo
- Rodar o instalador no PC e conferir o relatório.
- Olhar a estrutura dos .sfz dos kits e decidir como o Reaper carrega (muitas regiões por peça).
- Script de Reaper "Sessão de bateria" (faixas, música, gravação, fala).
- Depois: app de estudo (metrônomo com retorno adiantado/atrasado).
