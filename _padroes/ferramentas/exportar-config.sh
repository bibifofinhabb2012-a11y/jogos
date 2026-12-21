#!/bin/bash
# Junta CLAUDE.md, .claude (skills, hooks, settings), _padroes e fluxos de motivo-da-falha num zip.
# Uso: bash _padroes/ferramentas/exportar-config.sh [saida.zip]
saida="${1:-/tmp/claude-0/s/562205958795/scratchpad/config-claude.zip}"
rm -f "$saida"
zip -qr "$saida" CLAUDE.md .claude _padroes -x '_padroes/cache/*' '_padroes/medidas/*' '*.apk' 2>&1 | head -3
echo "$saida"; unzip -l "$saida" | tail -1
