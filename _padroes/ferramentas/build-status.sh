#!/bin/bash
# Diz se o build de um app terminou, falhou ou ainda roda, e se falhou traz o motivo escrito pelo fluxo motivo-da-falha.
# Uso: build-status.sh <app>   (olha todos os fluxos .github/workflows/<app>-*.yml, na main). Precisa de gh.
cd "$(dirname "$0")/../.." || exit 1
app="${1%/}"; [ -n "$app" ] || { echo "uso: build-status.sh <app>" >&2; exit 1; }
command -v gh >/dev/null || { echo "build-status: gh não está instalado aqui." >&2; exit 1; }
repo=$(git remote get-url origin | sed -E 's#^.*github\.com[:/]##; s#\.git$##')
achou=0
for wf in .github/workflows/$app-*.yml; do
  [ -f "$wf" ] || continue; achou=1
  linha=$(gh api "repos/$repo/actions/workflows/$(basename "$wf")/runs?per_page=1&branch=main" --jq '.workflow_runs[0] | [.status, (.conclusion // ""), .created_at, .head_sha, .html_url] | @tsv' 2>/dev/null)
  [ -n "$linha" ] || { echo "$(basename "$wf"): sem execução na main."; continue; }
  IFS=$'\t' read -r st conc quando sha url <<< "$linha"
  case "$st/$conc" in
    completed/success) echo "$(basename "$wf"): terminou bem em ${quando:0:16}. $url" ;;
    completed/*) echo "$(basename "$wf"): FALHOU ($conc) em ${quando:0:16}. $url"
       gh api "repos/$repo/commits/$sha/comments" --jq '[.[] | select(.user.login=="github-actions[bot]")] | last | .body // empty' 2>/dev/null | head -12 ;;
    *) echo "$(basename "$wf"): ainda rodando ($st), começou em ${quando:0:16}. $url" ;;
  esac
done
[ "$achou" = 1 ] || { echo "build-status: não há fluxo .github/workflows/$app-*.yml."; exit 1; }
