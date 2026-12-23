#!/usr/bin/env bash
# Roda todos os testes da página do Linear Video (sem aparelho) e para no primeiro que falhar, dizendo qual e o motivo.
# Fica de fora só o teste pesado de desempenho (medir-desempenho.js). Pode rodar de qualquer pasta, quantas vezes quiser.
#   bash cena-falada/ferramentas/testar-tudo.sh
# A varredura da página roda em três partes (telas, abas, faixas), cada uma em menos de 100 s.
# Saída: 0 se tudo passou; 1 no primeiro erro (a saída daquele teste aparece inteira).
set -u
AQUI="$(cd "$(dirname "$0")" && pwd)"
RAIZ="$(cd "$AQUI/../.." && pwd)"
LOG="$(mktemp)"
trap 'rm -f "$LOG"' EXIT
inicio=$(date +%s)
n=0

rodar() {
  local nome="$1"; shift
  local t0=$(date +%s)
  if "$@" >"$LOG" 2>&1; then
    n=$((n + 1))
    echo "ok: $nome ($(( $(date +%s) - t0 )) s): $(grep -m1 -E 'passaram|falhas|conferidas' "$LOG")"
  else
    echo "FALHOU: $nome ($(( $(date +%s) - t0 )) s). Saída do teste:"
    cat "$LOG"
    echo "Parei no primeiro erro, depois de $n testes certos."
    exit 1
  fi
}

rodar "funções puras (módulos)"    node "$AQUI/testar-modulos.js"
rodar "ações por item"             node "$AQUI/testar-acoes.js"
rodar "partes (cenas, fotos, trechos)" node "$AQUI/testar-partes.js"
rodar "roda de ações" node "$AQUI/testar-roda.js"
rodar "prévia, linha do tempo e tela limpa" node "$AQUI/testar-visual.js"
rodar "modo enxuto" node "$AQUI/testar-enxuto.js"
rodar "melhorias (desfazer, solo, várias cenas, estúdio)" node "$AQUI/testar-melhorias.js"
rodar "faixas"                     node "$AQUI/testar-faixas.js"
rodar "apagar e desfazer"          node "$AQUI/testar-apagar-desfazer.js"
rodar "lista de projetos"          node "$AQUI/testar-lista-projetos.js"
rodar "projeto de exemplo"           node "$AQUI/testar-exemplo.js"
rodar "guia de criação"            node "$AQUI/testar-guia.js"
rodar "quatro abas e diagnóstico"  node "$AQUI/testar-quatro-abas.js"
rodar "listas longas"              node "$AQUI/testar-listas-longas.js"
rodar "escolher fotos com descrição" node "$AQUI/testar-escolher-fotos.js"
rodar "varredura: telas"           node "$AQUI/testar-pagina.js" telas
rodar "varredura: abas"            node "$AQUI/testar-pagina.js" abas
rodar "varredura: faixas"          node "$AQUI/testar-pagina.js" faixas
rodar "acessibilidade (a11y)"      node "$RAIZ/_padroes/a11y/rodar.js" cena-falada

echo "Tudo certo: $n testes passaram em $(( $(date +%s) - inicio )) s."
