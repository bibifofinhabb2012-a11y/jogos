#!/bin/bash
# Junta as partes e confere o hash. Uso: bash juntar.sh
cd "$(dirname "$0")" || exit 1
cat vozes-coisas-de-cego-1.2.apk.parte* > vozes-coisas-de-cego-1.2.apk
sha256sum -c SHA256.txt
