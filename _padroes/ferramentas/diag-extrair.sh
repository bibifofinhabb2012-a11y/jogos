#!/bin/bash
# Junta o que a skill diag precisa de um app, sem ler os arquivos inteiros: versão, novidades, pendências do último relatório e bugs corrigidos.
# Uso: diag-extrair.sh <app>
cd "$(dirname "$0")/../.." || exit 1
app="${1%/}"; d="$app/diagnosticos"
[ -d "$app" ] || { echo "diag-extrair: pasta '$app' não existe" >&2; exit 1; }
echo "## Versão atual"; grep -E "versionName" "$app/app/build.gradle" 2>/dev/null | head -1
echo; echo "## Novidades (novidades.txt)"; head -20 "$app/novidades.txt" 2>/dev/null || echo "(sem novidades.txt)"
ultimo=$(ls "$d"/*.md 2>/dev/null | grep -v BUGS.md | sort -V | tail -1)
echo; echo "## Pendências do último relatório (${ultimo:-nenhum})"
[ -n "$ultimo" ] && grep -n -i -E 'não testad|com problema|problema|falh|quebr|nota:? *[0-3]\b' "$ultimo" | cut -c1-200 | head -40
echo; echo "## Bugs já corrigidos (conferir se voltaram)"
[ -f "$d/BUGS.md" ] && awk '/^## /{t=$0} /Corrigido em:\*\*/ && $0 !~ /Corrigido em:\*\* *—/ {print t " -> " $0}' "$d/BUGS.md" | cut -c1-220
