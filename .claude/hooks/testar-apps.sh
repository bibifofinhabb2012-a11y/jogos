#!/bin/bash
# Hook Stop: ao fim do turno, testa os apps cujo código mudou desde a última checagem (Meu Bebê, Estúdio Subliminal e Voz Inteira ficam fora de propósito).
#  - Scripts de _padroes/ferramentas e hooks: testes-ferramentas.sh se algo neles mudou.
#  - Ânima: teste próprio com cenários de estado (tarot-acessivel/ferramentas/testar_acessibilidade.js) se algo em tarot-acessivel/web mudou.
#  - Linear Video, Orfeu, Figurinhas (WebView): auditoria de acessibilidade (_padroes/a11y/rodar.js) se algo em <app>/web ou em _padroes/a11y mudou.
#  - Lançador, Dobi, Atendente (Java): compila com o android.jar e só acusa erro NOVO (ignora o que já falhava antes, como R e Shizuku).
#  - Atendente e Dobi (bot em Node): npm test se algo em <app>/bot/src ou /test mudou.
# Se falhar, devolve o motivo ao Claude uma vez por parada. Sem Node/javac/SDK, pula calado: nunca trava a sessão.
cd "${CLAUDE_PROJECT_DIR:-.}" || exit 0
entrada=$(cat 2>/dev/null)
git rev-parse --git-dir >/dev/null 2>&1 || exit 0
ja_bloqueou=0; printf '%s' "$entrada" | grep -q '"stop_hook_active"[[:space:]]*:[[:space:]]*true' && ja_bloqueou=1
marcas="${TMPDIR:-/tmp}/testar-apps-$(printf '%s' "$PWD" | cksum | cut -d' ' -f1)"; mkdir -p "$marcas"
head_atual=$(git rev-parse HEAD 2>/dev/null)
export NODE_PATH="$(npm root -g 2>/dev/null)${NODE_PATH:+:$NODE_PATH}"
J=$(ls "${ANDROID_HOME:-/opt/android-sdk}"/platforms/android-*/android.jar 2>/dev/null | sort -V | tail -1)
falhas=""

mudou() { # $1 = id da marca, resto = caminhos; verdadeiro se mudou desde a última checagem
  local id="$1"; shift; local base; base=$(cat "$marcas/$id" 2>/dev/null)
  if [ -z "$base" ]; then echo "$head_atual" > "$marcas/$id"; base="$head_atual"; fi
  [ -n "$(git diff --name-only "$base" -- "$@" 2>/dev/null | head -1)$(git ls-files --others --exclude-standard -- "$@" 2>/dev/null | head -1)" ]
}
passou() { echo "$head_atual" > "$marcas/$1"; }
chaves() { awk '/error:/{e=$0; sub(/:[0-9]+:/,":",e); getline a; getline b; getline c; if (c ~ /symbol:/) e=e " " c; print e}' | sort -u; }

# Os próprios scripts de ferramentas e hooks (repositório temporário, não toca no seu)
if mudou "ferramentas" _padroes/ferramentas .claude/hooks; then
  saida=$(timeout 100 bash _padroes/ferramentas/testes-ferramentas.sh 2>&1); cod=$?
  if [ "$cod" = 0 ]; then passou "ferramentas"; else falhas="$falhas\n== ferramentas (testes dos scripts) ==\n$(printf '%s' "$saida" | head -20)"; fi
fi

if [ -d tarot-acessivel/web ] && command -v node >/dev/null && node -e "require('playwright')" 2>/dev/null \
   && mudou "anima" tarot-acessivel/web tarot-acessivel/ferramentas/testar_acessibilidade.js _padroes/a11y/auditar.js; then
  saida=$(timeout 90 node tarot-acessivel/ferramentas/testar_acessibilidade.js 2>&1); cod=$?
  if [ "$cod" = 0 ]; then passou "anima"; else falhas="$falhas\n== Ânima (acessibilidade, código $cod) ==\n$(printf '%s' "$saida" | head -30)"; fi
fi

for app in cena-falada orfeu figurinhas radio-uv5r; do
  [ -d "$app/web" ] && mudou "web-$app" "$app/web" _padroes/a11y || continue
  command -v node >/dev/null && node -e "require('playwright')" 2>/dev/null || continue
  saida=$(timeout 90 node _padroes/a11y/rodar.js "$app" 2>&1); cod=$?
  if [ "$cod" = 0 ]; then passou "web-$app"; else falhas="$falhas\n== $app (acessibilidade, código $cod) ==\n$(printf '%s' "$saida" | head -25)"; fi
done

if [ -n "$J" ] && command -v javac >/dev/null; then
  for app in lancador dobi atendente voz-dosvox recado-falado argus poco-de-bolso; do
    src="$app/app/src/main/java"; [ -d "$src" ] && mudou "java-$app" "$src" || continue
    base=$(cat "$marcas/java-$app"); tmp=$(mktemp -d)
    novos=$(timeout 60 javac -proc:none -nowarn -Xmaxerrs 2000 -cp "$J" -d "$tmp/a" $(find "$src" -name '*.java') 2>&1 | grep -v '^Picked up' | chaves)
    if [ -n "$novos" ]; then
      git worktree add -q --detach "$tmp/b" "$base" 2>/dev/null && antigos=$(cd "$tmp/b" && timeout 60 javac -proc:none -nowarn -Xmaxerrs 2000 -cp "$J" -d "$tmp/o" $(find "$src" -name '*.java') 2>&1 | grep -v '^Picked up' | chaves)
      git worktree remove --force "$tmp/b" 2>/dev/null
      so_novos=$(comm -23 <(printf '%s\n' "$novos") <(printf '%s\n' "$antigos"))
    fi
    rm -rf "$tmp"
    if [ -z "$so_novos" ]; then passou "java-$app"; else falhas="$falhas\n== $app (erro novo ao compilar o Java) ==\n$(printf '%s' "$so_novos" | head -15)"; fi
    so_novos=""
  done
fi

for app in atendente dobi; do
  [ -d "$app/bot/node_modules" ] && mudou "bot-$app" "$app/bot/src" "$app/bot/test" || continue
  saida=$(cd "$app/bot" && timeout 90 npm test 2>&1); cod=$?
  # dependência que falta nesta máquina (ex.: express) não é falha do código: pula
  if [ "$cod" = 0 ] || printf '%s' "$saida" | grep -q -E 'ERR_MODULE_NOT_FOUND|Cannot find (module|package)'; then passou "bot-$app"; else falhas="$falhas\n== $app/bot (npm test, código $cod) ==\n$(printf '%s' "$saida" | grep -E 'not ok|fail|Error|expected|actual' | head -15)"; fi
done

[ -z "$falhas" ] && exit 0
[ "$ja_bloqueou" = 1 ] && exit 0
python3 - "$(printf '%b' "$falhas")" <<'PY'
import json, sys
print(json.dumps({"decision": "block", "reason": "O teste automático falhou depois das suas mudanças. Conserte ou explique em uma linha por que a falha é esperada.\n" + sys.argv[1]}))
PY
exit 0
