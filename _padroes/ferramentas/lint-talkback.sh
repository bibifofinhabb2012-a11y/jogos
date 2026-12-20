#!/bin/bash
# Triagem estática de TalkBack em app Android feito com views nativas (Java/XML). É heurística: aponta o que merece olhar, não prova nada.
# Procura: ImageButton/ImageView sem descrição, View ou TextView clicável sem rótulo ou papel, descrição vazia,
# clicável escondido do leitor de tela, e <ImageButton>/<ImageView> em XML sem android:contentDescription.
# Uso: lint-talkback.sh <app>. Sempre sai com 0 (informativo); o revisor continua sendo quem julga o que a heurística não vê.
cd "$(dirname "$0")/../.." || exit 1
app="${1%/}"; [ -d "$app/app/src/main" ] || { echo "lint-talkback: $app não tem app/src/main" >&2; exit 1; }
python3 -I - "$app" <<'PY'
import sys, re, glob, os
app = sys.argv[1]
ach = []
for f in glob.glob(f"{app}/app/src/main/java/**/*.java", recursive=True):
    L = open(f, encoding="utf-8", errors="ignore").read().split("\n")
    texto = "\n".join(L)
    for i, l in enumerate(L, 1):
        m = re.search(r"(\w+)\s*=\s*new\s+(ImageButton|ImageView|TextView|View)\s*\(", l) or re.search(r"(ImageButton|ImageView|TextView|View)\s+(\w+)\s*=\s*new\s+\1\s*\(", l)
        if not m: continue
        if m.re.pattern.startswith("(\\w+)"): var, tipo = m.group(1), m.group(2)
        else: tipo, var = m.group(1), m.group(2)
        resto = "\n".join(L[i-1:])
        clicavel = re.search(rf"\b{var}\.(setOnClickListener|setClickable\(true\))", resto)
        rotulo = re.search(rf"\b{var}\.(setContentDescription|setAccessibilityDelegate)|ViewCompat\.setAccessibilityDelegate\(\s*{var}\b|setRoleDescription", resto)
        if tipo == "ImageButton" and not rotulo: ach.append((f, i, f"ImageButton '{var}' sem setContentDescription: o TalkBack não sabe o que ele faz."))
        elif tipo == "ImageView" and clicavel and not rotulo: ach.append((f, i, f"ImageView clicável '{var}' sem setContentDescription."))
        elif tipo in ("View", "TextView") and clicavel and not rotulo: ach.append((f, i, f"{tipo} clicável '{var}' sem descrição nem papel: o TalkBack lê como texto comum, sem dizer que é botão."))
        if re.search(rf"\b{var}\.setImportantForAccessibility\(\s*View\.IMPORTANT_FOR_ACCESSIBILITY_NO\b", resto) and clicavel:
            ach.append((f, i, f"'{var}' é clicável mas está escondido do leitor de tela."))
    for i, l in enumerate(L, 1):
        if re.search(r"setContentDescription\(\s*\"\s*\"\s*\)", l): ach.append((f, i, "setContentDescription vazio: o elemento fica mudo para o TalkBack (se for enfeite, use setImportantForAccessibility NO)."))
for f in glob.glob(f"{app}/app/src/main/res/layout*/*.xml"):
    t = open(f, encoding="utf-8", errors="ignore").read()
    for m in re.finditer(r"<(ImageButton|ImageView)\b[^>]*>", t, re.S):
        tag = m.group(0)
        if "contentDescription" not in tag and 'importantForAccessibility="no"' not in tag:
            ach.append((f, t[:m.start()].count("\n") + 1, f"<{m.group(1)}> sem android:contentDescription."))
if not ach: print(f"lint-talkback: nada suspeito em {app} (a heurística só enxerga o óbvio)."); sys.exit(0)
for f, i, msg in sorted(ach)[:60]: print(f"{f.replace(app + '/', '')}:{i}: {msg}")
print(f"lint-talkback: {len(ach)} pontos para olhar em {app}" + (" (mostrei 60)." if len(ach) > 60 else "."))
PY
