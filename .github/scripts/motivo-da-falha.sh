#!/bin/bash
# Escreve em texto curto o motivo de uma execução do GitHub Actions ter falhado, sem precisar abrir o log.
# Uso: bash .github/scripts/motivo-da-falha.sh <id da execução>     (precisa de GH_TOKEN e GITHUB_REPOSITORY)
# Uso de teste: bash .github/scripts/motivo-da-falha.sh --extrair < log.txt
set -u

# Lê um log no stdin e devolve as linhas que explicam o erro (com o que vem logo depois) ou, sem elas, o fim do log.
extrair() {
  local log; log=$(sed -E 's/^[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9:.]+Z //; s/\x1b\[[0-9;]*m//g' | tr -d '\r')
  local achou
  achou=$(printf '%s\n' "$log" | grep -n -E '##\[error\]|What went wrong|FAILURE: Build failed|^error:|: error:|Error:|npm ERR!|FAILED|Traceback|Exception|fatal:|No such file|not found|cannot find|Could not' | head -40)
  if [ -n "$achou" ]; then
    # primeira linha de erro + 3 linhas seguintes, depois as demais só em uma linha
    local n; n=$(printf '%s\n' "$achou" | head -1 | cut -d: -f1)
    printf '%s\n' "$log" | sed -n "${n},$((n+6))p"
    printf '%s\n' "$achou" | sed -n '2,12p' | cut -d: -f2- | cut -c1-200
  else
    printf '%s\n' "$log" | tail -25
  fi | cut -c1-300 | head -30
}

if [ "${1:-}" = "--extrair" ]; then extrair; exit 0; fi

run="${1:?id da execução}"
repo="${GITHUB_REPOSITORY:?}"
info=$(gh api "repos/$repo/actions/runs/$run") || { echo "Não consegui ler a execução $run."; exit 0; }
echo "$(printf '%s' "$info" | jq -r '.name') falhou."
echo "Commit: $(printf '%s' "$info" | jq -r '.head_sha[0:7] + " em " + .head_branch + " — " + (.head_commit.message | split("\n")[0])')"
echo "Execução: $(printf '%s' "$info" | jq -r '.html_url')"
echo
jobs=$(gh api "repos/$repo/actions/runs/$run/jobs?per_page=100" --jq '.jobs[] | select(.conclusion=="failure") | [.id, .name] | @tsv')
if [ -z "$jobs" ]; then echo "Nenhuma etapa marcada como falha (pode ter sido cancelada ou ter expirado)."; exit 0; fi
while IFS=$'\t' read -r id nome; do
  passo=$(gh api "repos/$repo/actions/jobs/$id" --jq '[.steps[] | select(.conclusion=="failure") | .name] | join(", ")')
  echo "Tarefa: $nome"
  echo "Etapa que falhou: ${passo:-não identificada}"
  echo "Motivo, do log:"
  gh api "repos/$repo/actions/jobs/$id/logs" 2>/dev/null | extrair | sed 's/^/  /'
  echo
done <<< "$jobs"
