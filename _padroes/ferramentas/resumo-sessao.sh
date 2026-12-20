#!/bin/bash
# Hook SessionStart: uma linha de situação (branch, último commit, o que está solto), para não gastar chamadas em git status/log.
cd "${CLAUDE_PROJECT_DIR:-.}" || exit 0
git rev-parse --git-dir >/dev/null 2>&1 || exit 0
ramo=$(git branch --show-current 2>/dev/null)
ultimo=$(git log -1 --format='%h %s' 2>/dev/null | cut -c1-90)
soltos=$(git status --porcelain 2>/dev/null | sed -E 's/^...//; s/.* -> //' | grep '/' | cut -d/ -f1 | sort -u | tr '\n' ' ')
echo "Situação: branch $ramo; último commit: $ultimo; mudanças soltas em: ${soltos:-nenhuma}."
exit 0
