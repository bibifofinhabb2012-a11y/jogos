#!/bin/bash
# Prepara o Android SDK e o axe-core nas sessões na nuvem (qualquer conta). Idempotente: se já está tudo, só confere e sai.
set -euo pipefail

if [ "${CLAUDE_CODE_REMOTE:-}" != "true" ]; then
  exit 0
fi

# roda em segundo plano: a sessão abre na hora e o SDK fica pronto em instantes (até 5 min no máximo)
echo '{"async": true, "asyncTimeout": 300000}'

cd "${CLAUDE_PROJECT_DIR:-.}"

# deixa o ANDROID_HOME valendo na sessão
if [ -n "${CLAUDE_ENV_FILE:-}" ]; then
  echo 'export ANDROID_HOME=/opt/android-sdk' >> "$CLAUDE_ENV_FILE"
fi

# instala o SDK (platform 35, build-tools 35.0.0) e o axe-core; pula o que já existe
bash _padroes/instalar-sdk-android.sh
