#!/bin/bash
# Mede onde os tokens vão nas sessões recentes (estimativa: 4 caracteres = 1 token; imagem = 1500 tokens).
# Uso: medir-sessao.sh [quantas-sessões=10] [--salvar]   (--salvar grava em _padroes/medidas/AAAA-MM-DD.txt para comparar depois)
cd "$(dirname "$0")/../.." || exit 1
n=10; salvar=0
for a in "$@"; do case "$a" in --salvar) salvar=1 ;; *[!0-9]*|"") ;; *) n="$a" ;; esac; done
saida=$(python3 -I - "$n" <<'PY'
import json, sys, glob, os, collections
n = int(sys.argv[1])
arqs = sorted(glob.glob(os.path.expanduser("~/.claude/projects/*/*.jsonl")), key=os.path.getmtime)[-n:]
usos, tok, qtd = {}, collections.Counter(), collections.Counter()
imagens = negadas = chamadas = 0
for f in arqs:
    for l in open(f, errors="ignore"):
        try: d = json.loads(l)
        except Exception: continue
        m = d.get("message")
        if not isinstance(m, dict) or not isinstance(m.get("content"), list): continue
        for b in m["content"]:
            t = b.get("type")
            if t == "tool_use":
                usos[b["id"]] = b; chamadas += 1
            elif t == "tool_result":
                c = b.get("content"); texto = 0; img = 0
                if isinstance(c, str): texto = len(c)
                elif isinstance(c, list):
                    for x in c:
                        if x.get("type") == "image": img += 1
                        else: texto += len(x.get("text", ""))
                u = usos.get(b.get("tool_use_id")); nome = u["name"] if u else "?"
                if nome == "Bash" and u:
                    p = u["input"].get("command", "").split(); nome = "Bash " + (p[0] if p else "")
                tok[nome] += texto // 4 + img * 1500; qtd[nome] += 1; imagens += img
                if b.get("is_error") and "denied" in (c if isinstance(c, str) else json.dumps(c)).lower(): negadas += 1
total = sum(tok.values())
print(f"Sessões lidas: {len(arqs)}; chamadas de ferramenta: {chamadas}; tokens de resultado (estimativa): {total}")
print(f"Imagens: {imagens} (~{imagens*1500} tokens); permissões negadas: {negadas}")
print("Maiores consumidores (tokens, chamadas, ferramenta):")
for k, v in tok.most_common(8): print(f"  {v:>8}  {qtd[k]:>5}  {k}")
PY
)
echo "$saida"
if [ "$salvar" = 1 ]; then mkdir -p _padroes/medidas; f="_padroes/medidas/$(date +%F).txt"; { echo "Medido em $(date +%F)"; echo "$saida"; } > "$f"; echo "salvo em $f"; fi
