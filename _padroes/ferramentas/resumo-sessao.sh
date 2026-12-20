#!/bin/bash
# Hook SessionStart: uma linha de situação (branch, último commit, o que está solto), para não gastar chamadas em git status/log.
# Também refaz, em segundo plano, o INDICE.md de cada app (ignorado pelo git) para a busca com Grep.
cd "${CLAUDE_PROJECT_DIR:-.}" || exit 0
git rev-parse --git-dir >/dev/null 2>&1 || exit 0
ramo=$(git branch --show-current 2>/dev/null)
ultimo=$(git log -1 --format='%h %s' 2>/dev/null | cut -c1-90)
soltos=$(git status --porcelain 2>/dev/null | sed -E 's/^...//; s/.* -> //' | grep '/' | cut -d/ -f1 | sort -u | tr '\n' ' ')
echo "Situação: branch $ramo; último commit: $ultimo; mudanças soltas em: ${soltos:-nenhuma}."
# alerta do status semanal (branch relatorios): só fala se houver algo a resolver
timeout 8 git fetch -q origin relatorios 2>/dev/null
status=$(git show origin/relatorios:status-apps.txt 2>/dev/null)
if [ -n "$status" ]; then
  data=$(printf '%s\n' "$status" | head -1 | grep -o -E '[0-9]{4}-[0-9]{2}-[0-9]{2}')
  falta=$(printf '%s\n' "$status" | grep 'FALTA COMPILAR' | cut -d: -f1 | tr '\n' ' ' | sed 's/ *$//')
  quebrou=$(printf '%s\n' "$status" | grep -E 'Último build: (failure|cancelled|timed_out)' | cut -d: -f1 | tr '\n' ' ' | sed 's/ *$//')
  [ -n "$falta$quebrou" ] && echo "Atenção (status de ${data:-data desconhecida}):${falta:+ falta compilar: $falta.}${quebrou:+ último build falhou: $quebrou.}"
fi
( for pasta in */; do [ -f "${pasta}CONTEXTO.md" ] && bash _padroes/ferramentas/indice.sh "${pasta%/}" >/dev/null 2>&1; done ) >/dev/null 2>&1 &
disown 2>/dev/null
exit 0
