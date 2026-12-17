#!/usr/bin/env python3
"""Publica os arquivos de leitura dos sites (brinca/web/site.json, comum.js, extrair-*.js) em downloads/brinca-web/,
de onde o app os baixa ao abrir (Remoto.java). Sobe a versão sozinho quando algum arquivo mudou.
Uso, na raiz do repositório:  python3 brinca/ferramentas/publicar-web.py
Depois: commit e push na main (downloads/ não dispara compilação). O app embutido também leva o versao.json (brinca/web/versao.json)."""
import glob, hashlib, json, os, shutil, sys

raiz = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
web = os.path.join(raiz, "brinca", "web")
dest = os.path.join(raiz, "downloads", "brinca-web")
nomes = ["site.json", "comum.js"] + sorted(os.path.basename(f) for f in glob.glob(os.path.join(web, "extrair-*.js")))
os.makedirs(dest, exist_ok=True)

def sha(caminho):
    return hashlib.sha256(open(caminho, "rb").read()).hexdigest()

novos = {n: sha(os.path.join(web, n)) for n in nomes}
antigo = {}
v = 0
try:
    m = json.load(open(os.path.join(dest, "versao.json"), encoding="utf-8"))
    antigo, v = m.get("arquivos", {}), int(m.get("v", 0))
except Exception:
    pass
if novos != antigo:
    v += 1
for n in nomes:
    shutil.copyfile(os.path.join(web, n), os.path.join(dest, n))
for f in os.listdir(dest):                      # tira o que não existe mais
    if f != "versao.json" and f not in nomes:
        os.remove(os.path.join(dest, f))
m = {"v": v, "arquivos": novos}
for caminho in (os.path.join(dest, "versao.json"), os.path.join(web, "versao.json")):
    json.dump(m, open(caminho, "w", encoding="utf-8"), indent=1)
print("brinca-web versão", v, "(mudou)" if novos != antigo else "(igual)")
