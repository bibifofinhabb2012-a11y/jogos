#!/usr/bin/env python3
"""Prepara os roteiros ScriptVox para o APK montado localmente.

Uso: python3 -I roteiros.py <pasta com os arquivos> <app/src/main/assets/roteiros>

Os roteiros e textos têm autoria de outras pessoas e este repositório é público: a pasta de saída está
no .gitignore. Sem ela o app funciona do mesmo jeito, só não traz roteiros prontos.
"""
import re
import shutil
import sys
import unicodedata
from pathlib import Path

# trecho do nome do .pro: id, título, trecho do nome dos arquivos que ele lê
ROTEIROS = [
    ("assalto_ao_mestre_arsenal", "arsenal", "Assalto ao Mestre Arsenal", ["assalto.ct0"]),
    ("aventura_x-com", "xcom", "Aventura X-Com", ["x-com.rpg"]),
    ("labirinto", "labirinto", "Labirinto, a fuga árdua", []),
    ("cdz", "cdz", "Combate CDZ", []),
    ("pedra_papel_tesoura", "pedrapapel", "Pedra, papel ou tesoura", []),
    ("raciomat", "raciomat", "Raciocínio matemático", []),
]


def limpo(p):
    n = re.sub(r"^[0-9a-f]{8}-", "", p.name)
    return "".join(c for c in unicodedata.normalize("NFD", n.lower()) if not unicodedata.combining(c))


def main():
    de, para = Path(sys.argv[1]), Path(sys.argv[2])
    arquivos = {limpo(p): p for p in de.iterdir() if p.is_file()}
    if para.exists():
        shutil.rmtree(para)
    para.mkdir(parents=True)
    indice = []
    for trecho, ident, titulo, extras in ROTEIROS:
        achados = [n for n in arquivos if n.startswith(trecho) and n.endswith(".pro")]
        if not achados:
            sys.exit(f"Faltou o roteiro {trecho}.pro")
        for e in extras:
            if e not in arquivos:
                sys.exit(f"Faltou o arquivo {e}")
        pasta = para / ident
        pasta.mkdir()
        for n in [achados[0], *extras]:
            shutil.copyfile(arquivos[n], pasta / n)
        indice.append(f"{ident};{achados[0]};{titulo}")
    (para / "indice.txt").write_text("\n".join(indice) + "\n", encoding="utf-8")
    print("ok,", len(indice), "roteiros")


main()
