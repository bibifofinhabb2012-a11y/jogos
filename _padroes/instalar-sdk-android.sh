# Instala o Android SDK (platform 35, build-tools 35.0.0) em /opt/android-sdk. Idempotente, ~16 s. Use como script do ambiente da sessão (ANDROID_HOME=/opt/android-sdk).
# Compilar: cd <app> && ANDROID_HOME=/opt/android-sdk ./gradlew --no-daemon -q assembleDebug  (só com ordem; não publica nada).
set -e
export ANDROID_HOME=/opt/android-sdk
if [ ! -x "$ANDROID_HOME/build-tools/35.0.0/aapt2" ]; then
  mkdir -p "$ANDROID_HOME/cmdline-tools" /tmp/cmdtools
  curl -fsSL -o /tmp/cmdtools/c.zip https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip
  python3 -I -c "import zipfile;zipfile.ZipFile('/tmp/cmdtools/c.zip').extractall('/tmp/cmdtools/x')"
  rm -rf "$ANDROID_HOME/cmdline-tools/latest"
  mv /tmp/cmdtools/x/cmdline-tools "$ANDROID_HOME/cmdline-tools/latest"
  chmod +x "$ANDROID_HOME"/cmdline-tools/latest/bin/*
  yes | "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" --licenses > /dev/null 2>&1 || true
  "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "platforms;android-35" "build-tools;35.0.0" "platform-tools" > /dev/null
  rm -rf /tmp/cmdtools
fi
# teste de acessibilidade das páginas WebView (usado com o Playwright/Chromium que já vêm no container)
npm ls -g axe-core > /dev/null 2>&1 || npm i -g axe-core --silent > /dev/null 2>&1 || echo "aviso: axe-core não instalou"
echo "Android SDK e axe-core prontos"
