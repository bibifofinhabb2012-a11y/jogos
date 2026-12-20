#!/bin/bash
# Registra um bug solto no BUGS.md do app, com a versão atual e a data. Se o bug já está lá, diz isso (e marca "Voltou em" se ele estava corrigido).
# Uso: bug.sh <app> "descrição do bug"
cd "$(dirname "$0")/../.." || exit 1
app="${1%/}"; texto="$2"
[ -d "$app" ] && [ -n "$texto" ] || { echo "uso: bug.sh <app> \"descrição\"" >&2; exit 1; }
ver=$(grep -E -o "versionName[[:space:]]+['\"][^'\"]+['\"]" "$app/app/build.gradle" 2>/dev/null | sed -E "s/.*['\"]([^'\"]+)['\"]/\1/")
mkdir -p "$app/diagnosticos"
python3 -I - "$app" "$texto" "${ver:-sem versão}" "$(date +%F)" <<'PY'
import sys, re
app, texto, ver, hoje = sys.argv[1:5]
p = f"{app}/diagnosticos/BUGS.md"
try: bugs = open(p, encoding="utf-8").read()
except FileNotFoundError: bugs = f"# Bugs de {app}\n\nUm item por seção. Campos: descrição, versão em que apareceu, corrigido em, voltou em.\nRelatórios por versão em `diagnosticos/<versão>.md`.\n"
secoes = re.split(r"(?m)^(?=## )", bugs)
norm = lambda x: re.sub(r"\W+", " ", x.lower()).strip()
chave = norm(texto)[:40]
for k, s in enumerate(secoes):
    if k and chave and chave in norm(s):
        if re.search(r"Corrigido em:\*\*\s*(?!—)\S", s) and "Voltou em:** —" in s:
            secoes[k] = s.replace("Voltou em:** —", f"Voltou em:** {ver}")
            open(p, "w", encoding="utf-8").write("".join(secoes)); print(f"bug: já estava como corrigido; marquei 'Voltou em {ver}'.")
        else: print("bug: esse bug já está registrado e continua aberto.")
        sys.exit(0)
titulo = re.split(r"[.:\n]", texto)[0][:80].strip() or texto[:80]
secoes.append(f"\n## {titulo}\n- **Descrição:** {texto}\n- **Apareceu em:** {ver} (relatado em {hoje})\n- **Corrigido em:** —\n- **Voltou em:** —\n")
open(p, "w", encoding="utf-8").write("".join(secoes).rstrip("\n") + "\n")
print(f"bug: registrado em {p} (versão {ver}).")
PY
