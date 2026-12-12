#!/usr/bin/env python3
"""Gera lancador/ajuda.html a partir de app/src/main/assets/ajuda.md (a mesma ajuda do app).
Uso: python3 lancador/ferramentas/ajuda-html.py
Cada seção ("## Título") vira um <details> recolhido; o título é um <h2> dentro do <summary>."""
import html, pathlib, re

raiz = pathlib.Path(__file__).resolve().parent.parent
md = (raiz / "app/src/main/assets/ajuda.md").read_text(encoding="utf-8")

titulo = "Lançador Acessível: ajuda"
secoes, atual = [], None
for linha in md.split("\n"):
    if linha.startswith("# "):
        titulo = linha[2:].strip()
    elif linha.startswith("## "):
        atual = [linha[3:].strip(), []]
        secoes.append(atual)
    elif atual is not None and linha.strip():
        atual[1].append(linha.strip())

def ident(t):
    return re.sub(r"[^a-z0-9]+", "-", t.lower().encode("ascii", "ignore").decode() or "secao").strip("-") or "secao"

partes = []
for t, ls in secoes:
    corpo = "\n".join("<p>%s</p>" % html.escape(l) for l in ls)
    partes.append('<details id="%s">\n<summary><h2>%s</h2></summary>\n%s\n</details>' % (ident(t), html.escape(t), corpo))

saida = """<!DOCTYPE html>
<html lang="pt-BR">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>%(t)s</title>
<style>
body{font-family:system-ui,sans-serif;max-width:46rem;margin:0 auto;padding:1rem;line-height:1.5;font-size:1.1rem}
details{border:1px solid #888;border-radius:.6rem;margin:.5rem 0;padding:.2rem .8rem}
summary{cursor:pointer;min-height:2.75rem;display:flex;align-items:center}
summary h2{font-size:1.15rem;margin:0}
details[open]>summary{border-bottom:1px solid #888;margin-bottom:.5rem}
</style>
</head>
<body>
<main>
<h1>%(t)s</h1>
<p>Cada assunto abre e fecha. Gerado a partir da ajuda do próprio app.</p>
%(c)s
</main>
</body>
</html>
""" % {"t": html.escape(titulo), "c": "\n".join(partes)}

(raiz / "ajuda.html").write_text(saida, encoding="utf-8")
print("ajuda.html:", len(secoes), "seções")
