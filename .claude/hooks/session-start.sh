#!/bin/bash
# Prepara o Android SDK e o axe-core nas sessões na nuvem (qualquer conta). Idempotente: se já está tudo, só confere e sai.
set -euo pipefail

if [ "${CLAUDE_CODE_REMOTE:-}" != "true" ]; then
  exit 0
fi

cd "${CLAUDE_PROJECT_DIR:-.}"

# instala o SDK (platform 35, build-tools 35.0.0) e o axe-core; pula o que já existe
bash _padroes/instalar-sdk-android.sh

# deixa o ANDROID_HOME valendo na sessão
if [ -n "${CLAUDE_ENV_FILE:-}" ]; then
  echo 'export ANDROID_HOME=/opt/android-sdk' >> "$CLAUDE_ENV_FILE"
fi
