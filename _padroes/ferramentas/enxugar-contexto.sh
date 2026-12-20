#!/bin/bash
# Mantém o "Estado Atual" do CONTEXTO.md curto: o que passa do limite (as linhas mais antigas, que ficam embaixo) vai para HISTORICO.md.
# Também move do "Próximo Passo" as linhas soltas que começam com "Testar a X.Y" ou "Compilar a X.Y" de versão MENOR que a atual
# (versionName do app/build.gradle): são passos de versões já superadas. Linhas numeradas ou de lista nunca são movidas.
# Nada se perde, só muda de arquivo. Linhas de lista ("- ") ficam onde estão. Idempotente.
# Uso: enxugar-contexto.sh <app> [limite-em-caracteres=3500]
cd "$(dirname "$0")/../.." || exit 1
app="${1%/}"; limite="${2:-3500}"
[ -f "$app/CONTEXTO.md" ] || { echo "enxugar: $app/CONTEXTO.md não existe" >&2; exit 1; }
python3 -I - "$app" "$limite" "$(date +%F)" <<'PY'
import sys, re
app, limite, hoje = sys.argv[1], int(sys.argv[2]), sys.argv[3]
p = f"{app}/CONTEXTO.md"
linhas = open(p, encoding="utf-8").read().split("\n")
ini = next((i for i, l in enumerate(linhas) if re.match(r"##\s+Estado Atual", l)), None)
if ini is None: sys.exit(0)
fim = next((i for i in range(ini + 1, len(linhas)) if linhas[i].startswith("## ")), len(linhas))
soma, mantidas, corte = 0, 0, None
for i in range(ini + 1, fim):
    l = linhas[i]
    if not l.strip() or l.startswith("- "): continue
    if corte is None and mantidas >= 2 and soma + len(l) > limite: corte = i
    if corte is None: soma += len(l); mantidas += 1
if corte is None: sys.exit(0)
mover = [linhas[i] for i in range(corte, fim) if linhas[i].strip() and not linhas[i].startswith("- ")]
ficam = [linhas[i] for i in range(corte, fim) if not (linhas[i].strip() and not linhas[i].startswith("- "))]
novo = linhas[:corte] + ficam + linhas[fim:]
saida, vazio = [], False
for l in novo:                       # junta linhas em branco repetidas
    if not l.strip():
        if vazio: continue
        vazio = True
    else: vazio = False
    saida.append(l)
open(p, "w", encoding="utf-8").write("\n".join(saida))
h = f"{app}/HISTORICO.md"
try: antigo = open(h, encoding="utf-8").read().rstrip("\n")
except FileNotFoundError: antigo = f"# Histórico de {app}"
open(h, "w", encoding="utf-8").write(antigo + f"\n\n## Arquivado do CONTEXTO.md em {hoje}\n\n" + "\n\n".join(mover) + "\n")
print(f"enxugar: {len(mover)} linhas do Estado Atual de {app} foram para {app}/HISTORICO.md ({sum(map(len, mover))} caracteres a menos no CONTEXTO.md).")
PY
python3 -I - "$app" "$(date +%F)" <<'PY'
import sys, re
app, hoje = sys.argv[1], sys.argv[2]
try:
    g = open(f"{app}/app/build.gradle", encoding="utf-8").read()
    atual = tuple(int(x) for x in re.search(r"versionName\s+['\"]([\d.]+)['\"]", g).group(1).split("."))
except Exception:
    sys.exit(0)
p = f"{app}/CONTEXTO.md"
linhas = open(p, encoding="utf-8").read().split("\n")
ini = next((i for i, l in enumerate(linhas) if re.match(r"##\s+Pr[óo]ximo Passo", l)), None)
if ini is None: sys.exit(0)
fim = next((i for i in range(ini + 1, len(linhas)) if linhas[i].startswith("## ")), len(linhas))
velhas = []
for i in range(ini + 1, fim):
    m = re.match(r"(?:\*\*)?(?:Testar|Compilar)(?: e testar)? a (\d+(?:\.\d+)+)\b", linhas[i])
    if m and tuple(int(x) for x in m.group(1).split(".")) < atual: velhas.append(i)
if not velhas: sys.exit(0)
mover = [linhas[i] for i in velhas]
novo = [l for i, l in enumerate(linhas) if i not in set(velhas)]
saida, vazio = [], False
for l in novo:
    if not l.strip():
        if vazio: continue
        vazio = True
    else: vazio = False
    saida.append(l)
open(p, "w", encoding="utf-8").write("\n".join(saida))
h = f"{app}/HISTORICO.md"
try: antigo = open(h, encoding="utf-8").read().rstrip("\n")
except FileNotFoundError: antigo = f"# Histórico de {app}"
open(h, "w", encoding="utf-8").write(antigo + f"\n\n## Próximos passos de versões superadas, arquivados em {hoje}\n\n" + "\n\n".join(mover) + "\n")
print(f"enxugar: {len(mover)} passos de versões antigas saíram do Próximo Passo de {app} (estão em {app}/HISTORICO.md).")
PY
