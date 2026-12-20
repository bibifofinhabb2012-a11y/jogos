#!/bin/bash
# Grava o relatório de diagnóstico colado pela pessoa e atualiza o BUGS.md: bug novo para cada item "Com problema", e "Voltou em" para bug já corrigido que reapareceu.
# Uso: diag-gravar.sh <app> <versão> <arquivo-com-o-relatório>. Não comita e não mexe no CONTEXTO.md (isso é com o Claude; o resumo impresso ajuda).
cd "$(dirname "$0")/../.." || exit 1
app="${1%/}"; ver="$2"; rel="$3"
[ -d "$app" ] && [ -n "$ver" ] && [ -f "$rel" ] || { echo "uso: diag-gravar.sh <app> <versão> <arquivo-do-relatório>" >&2; exit 1; }
mkdir -p "$app/diagnosticos"
cp "$rel" "$app/diagnosticos/$ver.md"
python3 -I - "$app" "$ver" <<'PY'
import sys, re
app, ver = sys.argv[1], sys.argv[2]
txt = open(f"{app}/diagnosticos/{ver}.md", encoding="utf-8").read()
def grupo(nome):
    m = re.search(rf"^## {nome} \(\d+\)\n(.*?)(?=^## |\Z)", txt, re.S | re.M)
    return [l[2:] for l in m.group(1).splitlines() if l.startswith("- ")] if m else []
def limpa(i):  # "17. [Área] texto | Nota: ..." -> (texto, nota)
    i = re.sub(r"^\d+\.\s*(\[[^\]]*\]\s*)?", "", i); t, _, nota = i.partition(" | Nota: "); return t.strip(), nota.strip()
bugs_p = f"{app}/diagnosticos/BUGS.md"
try: bugs = open(bugs_p, encoding="utf-8").read()
except FileNotFoundError: bugs = f"# Bugs de {app}\n\nUm item por seção. Campos: descrição, versão em que apareceu, corrigido em, voltou em.\nRelatórios por versão em `diagnosticos/<versão>.md`.\n"
secoes = re.split(r"(?m)^(?=## )", bugs)
def acha(texto):
    chave = re.sub(r"\W+", " ", texto.lower()).strip()[:40]
    for k, s in enumerate(secoes):
        if k and chave and chave in re.sub(r"\W+", " ", s.lower()): return k
    return None
novos = voltaram = conhecidos = 0
for item in grupo("Com problema"):
    texto, nota = limpa(item); k = acha(texto)
    if k is None:
        titulo = re.split(r"[.:]", texto)[0][:80].strip() or texto[:80]
        secoes.append(f"\n## {titulo}\n- **Descrição:** {texto}{(' Nota: ' + nota) if nota else ''}\n- **Apareceu em:** {ver}\n- **Corrigido em:** —\n- **Voltou em:** —\n")
        novos += 1
    else:
        s = secoes[k]
        if re.search(r"Corrigido em:\*\*\s*(?!—)\S", s) and "Voltou em:** —" in s:
            secoes[k] = s.replace("Voltou em:** —", f"Voltou em:** {ver}"); voltaram += 1
        else: conhecidos += 1
open(bugs_p, "w", encoding="utf-8").write("".join(secoes).rstrip("\n") + "\n")
nt = len(grupo("Não testado"))
print(f"diag-gravar: relatório salvo em {app}/diagnosticos/{ver}.md. {len(grupo('Funcionou'))} funcionaram, {len(grupo('Com problema'))} com problema ({novos} bugs novos, {voltaram} voltaram, {conhecidos} já conhecidos), {nt} não testados.")
PY
