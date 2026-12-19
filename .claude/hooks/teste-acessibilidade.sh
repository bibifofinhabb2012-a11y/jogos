#!/bin/bash
# Hook Stop: ao fim do turno, se a página do Ânima (tarot-acessivel/web) ou o próprio teste mudou desde a última
# vez que passou, roda o teste de acessibilidade e, se falhar, devolve o relatório ao Claude (uma vez por parada).
# Sem Playwright ou sem Node, sai calado: nunca trava a sessão.
cd "${CLAUDE_PROJECT_DIR:-.}" || exit 0
entrada=$(cat 2>/dev/null)
command -v node >/dev/null || exit 0
export NODE_PATH="$(npm root -g 2>/dev/null)${NODE_PATH:+:$NODE_PATH}"
node -e "require('playwright')" 2>/dev/null || exit 0
marca="${TMPDIR:-/tmp}/anima-a11y-ok-$(printf '%s' "$PWD" | cksum | cut -d' ' -f1)"
alvos="tarot-acessivel/web tarot-acessivel/ferramentas/testar_acessibilidade.js _padroes/a11y/auditar.js"
if [ -f "$marca" ]; then
  mudou=$(find $alvos -type f -newer "$marca" 2>/dev/null | head -1)
else
  mudou=$(git status --porcelain -- $alvos 2>/dev/null | head -1)
fi
if [ -z "$mudou" ]; then touch "$marca"; exit 0; fi
saida=$(timeout 90 node tarot-acessivel/ferramentas/testar_acessibilidade.js 2>&1); codigo=$?
if [ "$codigo" = "0" ]; then touch "$marca"; exit 0; fi
# já bloqueou uma vez neste turno: não insiste (evita laço)
if printf '%s' "$entrada" | grep -q '"stop_hook_active"[[:space:]]*:[[:space:]]*true'; then exit 0; fi
resumo=$(printf '%s' "$saida" | head -40)
python3 - "$resumo" <<'PY'
import json, sys
print(json.dumps({"decision": "block", "reason": "O teste de acessibilidade do Ânima falhou depois das suas mudanças em tarot-acessivel/web. Conserte ou explique por que a falha é esperada, e rode de novo: node tarot-acessivel/ferramentas/testar_acessibilidade.js\n\n" + sys.argv[1]}))
PY
exit 0
