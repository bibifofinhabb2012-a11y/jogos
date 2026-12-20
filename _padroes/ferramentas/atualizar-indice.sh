#!/bin/bash
# Hook Stop: refaz o INDICE.md dos apps que mudaram neste turno (arquivo ignorado pelo git, então não suja nada). Calado.
cd "${CLAUDE_PROJECT_DIR:-.}" || exit 0
git rev-parse --git-dir >/dev/null 2>&1 || exit 0
for pasta in $( { git status --porcelain 2>/dev/null | sed -E 's/^...//; s/.* -> //'; git rev-parse -q --verify '@{u}' >/dev/null 2>&1 && git diff --name-only '@{u}' HEAD 2>/dev/null; } | grep '/' | cut -d/ -f1 | sort -u); do
  [ -f "$pasta/CONTEXTO.md" ] && bash _padroes/ferramentas/indice.sh "$pasta" >/dev/null 2>&1
done
exit 0
