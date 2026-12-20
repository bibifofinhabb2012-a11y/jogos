#!/bin/bash
# Hook Stop: se o turno mexeu em arquivos de um app (mudanças soltas ou o último commit) e o CONTEXTO.md desse app
# não entrou na mesma mudança (só conta o que ainda não foi enviado), lembra de atualizar "Estado Atual / Próximo Passo". Avisa uma vez por parada.
cd "${CLAUDE_PROJECT_DIR:-.}" || exit 0
entrada=$(cat 2>/dev/null)
if printf '%s' "$entrada" | grep -q '"stop_hook_active"[[:space:]]*:[[:space:]]*true'; then exit 0; fi
git rev-parse --git-dir >/dev/null 2>&1 || exit 0
mudados=$( { git status --porcelain 2>/dev/null | sed -E 's/^...//; s/.* -> //'; if git rev-parse -q --verify '@{u}' >/dev/null 2>&1; then git diff --name-only '@{u}' HEAD 2>/dev/null; else git diff --name-only HEAD~1 HEAD 2>/dev/null; fi; } | sort -u)
[ -z "$mudados" ] && exit 0
faltam=""
for pasta in $(printf '%s\n' "$mudados" | grep '/' | cut -d/ -f1 | sort -u); do
  case "$pasta" in .github|.claude|_padroes|downloads|.git) continue ;; esac
  [ -f "$pasta/CONTEXTO.md" ] || continue
  codigo=$(printf '%s\n' "$mudados" | grep "^$pasta/" | grep -v -E '\.md$|/diagnosticos/|RELATORIO_A11Y' | head -1)
  [ -z "$codigo" ] && continue
  # mudança pequena (menos de 15 linhas e sem arquivo novo) não precisa de CONTEXTO.md
  linhas=$( { git diff --numstat HEAD -- "$pasta" 2>/dev/null; git rev-parse -q --verify '@{u}' >/dev/null 2>&1 && git diff --numstat '@{u}' HEAD -- "$pasta" 2>/dev/null; } | awk '{s+=$1+$2} END{print s+0}')
  novos=$(git status --porcelain -- "$pasta" 2>/dev/null | grep -c '^??')
  [ "$linhas" -lt 15 ] && [ "$novos" -eq 0 ] && continue
  printf '%s\n' "$mudados" | grep -qx "$pasta/CONTEXTO.md" || faltam="$faltam $pasta"
done
[ -z "$faltam" ] && exit 0
python3 - "$faltam" <<'PY'
import json, sys
pastas = sys.argv[1].split()
print(json.dumps({"decision": "block", "reason": "Você mexeu em " + ", ".join(pastas) + " e o CONTEXTO.md " + ("dessa pasta" if len(pastas) == 1 else "de cada pasta") + " não entrou na mesma mudança. Atualize 'Estado Atual / Próximo Passo' (curto) e feche com: bash _padroes/ferramentas/fecha.sh <pasta> \"mensagem\" (comita com [skip ci] e envia), ou diga em uma linha que não precisa."}))
PY
exit 0
