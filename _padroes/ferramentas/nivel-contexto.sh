#!/bin/bash
# Mede o tamanho real da conversa (soma de entrada + cache da última resposta) e avisa quando passa de um nível.
# Hook UserPromptSubmit: lê o JSON do hook no stdin; sem aviso novo, não imprime nada (não gasta token).
# Uso manual: nivel-contexto.sh --mostrar [arquivo.jsonl]   (sem arquivo, usa a sessão mais recente deste projeto)
# Ajuste por variável: CONTEXTO_LIMITE (tokens, padrão 200000), CONTEXTO_NIVEIS (porcentagens "60 80 90").
# padrão: o tamanho escolhido com /autocompact (autoCompactWindow em ~/.claude/settings.json, por modelo ou geral), senão 200000
escolhido=$(python3 -I -c 'import json,os
try:
    d=json.load(open(os.path.expanduser("~/.claude/settings.json")))
    v=[d.get("autoCompactWindow")]+[m.get("autoCompactWindow") for m in (d.get("modelSettings") or {}).values() if isinstance(m,dict)]
    print(int(max([x for x in v if isinstance(x,int)] or [0])))
except Exception: print(0)' 2>/dev/null)
[ "${escolhido:-0}" -gt 0 ] 2>/dev/null || escolhido=200000
limite="${CONTEXTO_LIMITE:-${CLAUDE_CODE_AUTO_COMPACT_WINDOW:-$escolhido}}"; niveis="${CONTEXTO_NIVEIS:-60 80 90}"
estado="${CONTEXTO_ESTADO:-/tmp}"
modo=hook; arq=""
if [ "$1" = "--mostrar" ]; then modo=mostrar; arq="$2"; fi
sid=manual
if [ "$modo" = hook ]; then
  entrada=$(cat 2>/dev/null)
  eval "$(printf '%s' "$entrada" | python3 -I -c 'import json,sys,shlex
try: d=json.load(sys.stdin)
except Exception: d={}
print("arq=%s sid=%s" % (shlex.quote(d.get("transcript_path") or ""), shlex.quote(d.get("session_id") or "x")))')"
fi
if [ -z "$arq" ]; then
  pasta="$HOME/.claude/projects/$(printf '%s' "${CLAUDE_PROJECT_DIR:-$PWD}" | sed 's#[/.]#-#g')"
  arq=$(ls -t "$pasta"/*.jsonl 2>/dev/null | head -1)
fi
[ -f "$arq" ] || { [ "$modo" = mostrar ] && echo "Sem arquivo de sessão para medir."; exit 0; }
usado=$(python3 -I - "$arq" <<'PY'
import json, sys
ultimo = 0
for l in open(sys.argv[1], errors="ignore"):
    try: d = json.loads(l)
    except Exception: continue
    if d.get("isSidechain"): continue
    m = d.get("message")
    u = m.get("usage") if isinstance(m, dict) else None
    if isinstance(u, dict) and d.get("type") == "assistant":
        ultimo = (u.get("input_tokens") or 0) + (u.get("cache_creation_input_tokens") or 0) + (u.get("cache_read_input_tokens") or 0)
print(ultimo)
PY
)
[ "${usado:-0}" -gt 0 ] 2>/dev/null || exit 0
pct=$((usado * 100 / limite))
if [ "$modo" = mostrar ]; then echo "Contexto: $((usado / 1000)) mil de $((limite / 1000)) mil tokens ($pct%)."; exit 0; fi
nivel=0; i=0
for n in $niveis; do i=$((i + 1)); [ "$pct" -ge "$n" ] && nivel=$i; done
arqnivel="$estado/nivel-contexto-$sid"
anterior=$(cat "$arqnivel" 2>/dev/null || echo 0)
printf '%s' "$nivel" > "$arqnivel" 2>/dev/null
# só avisa quando sobe de nível; se a conversa encolheu (compactou), o nível baixa e volta a poder avisar
[ "$nivel" -gt "$anterior" ] || exit 0
total=$(echo $niveis | wc -w)
fecha="Antes de avisar, feche sozinho o trabalho: para cada app com mudança ainda não enviada, atualize o Estado Atual / Próximo Passo do CONTEXTO.md e rode bash _padroes/ferramentas/fecha.sh <app> \"mensagem\" (só na branch de trabalho, nunca na main). Se não houver mudança pendente, pule o fechamento."
if [ "$nivel" -ge "$total" ]; then acao="URGENTE: a conversa está quase no limite. $fecha Depois diga que fechou e que é hora de rodar /compact agora (ou /clear se o trabalho acabou)."
elif [ "$nivel" -ge 2 ]; then acao="$fecha Depois diga que fechou e que é hora de compactar a conversa (/compact), ou de rodar /clear se o trabalho estiver fechado."
else acao="Diga que está chegando perto do nível de compactar e sugira fechar o que está em andamento com fecha <app>."; fi
python3 -I - "$pct" "$usado" "$limite" "$acao" <<'PY'
import json, sys
pct, usado, limite, acao = sys.argv[1:5]
txt = "Medidor de contexto: a conversa está em %s%% do limite (%d mil de %d mil tokens). %s Seja breve, em uma frase, e siga o pedido da pessoa. Quem digita /compact e /clear é a pessoa; você não consegue." % (pct, int(usado)//1000, int(limite)//1000, acao)
print(json.dumps({"hookSpecificOutput": {"hookEventName": "UserPromptSubmit", "additionalContext": txt}}))
PY
