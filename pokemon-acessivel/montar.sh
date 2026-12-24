#!/bin/bash
# Monta o APK pessoal a partir do pacote pokemon-access (.rar). Uso: bash pokemon-acessivel/montar.sh pacote.rar pasta-de-trabalho
# O pacote traz jogos comerciais e scripts de terceiros: nada disso entra no git.
set -euo pipefail
R=$(cd "$(dirname "$0")" && pwd)
RAR=$(realpath "$1"); T=$(mkdir -p "$2" && cd "$2" && pwd)
[ -d "$T/mgba" ] || git clone -q --depth 1 -b 0.10.5 https://github.com/mgba-emu/mgba.git "$T/mgba"
[ -d "$T/luajit" ] || git clone -q --depth 1 -b v2.1 https://github.com/LuaJIT/LuaJIT.git "$T/luajit"
if [ ! -d "$T/android-ndk-r27c" ]; then
  curl -sS -o "$T/ndk.zip" https://dl.google.com/android/repository/android-ndk-r27c-linux.zip
  unzip -q "$T/ndk.zip" -d "$T" && rm "$T/ndk.zip"
fi
B=$T/android-ndk-r27c/toolchains/llvm/prebuilt/linux-x86_64/bin
if [ ! -f "$T/luajit-arm/src/libluajit.a" ]; then
  cp -r "$T/luajit" "$T/luajit-arm"
  make -C "$T/luajit-arm/src" -j8 libluajit.a HOST_CC=gcc CROSS="$B/llvm-" TARGET_SYS=Linux \
    STATIC_CC="$B/aarch64-linux-android28-clang" DYNAMIC_CC="$B/aarch64-linux-android28-clang -fPIC" \
    TARGET_LD="$B/aarch64-linux-android28-clang" TARGET_AR="$B/llvm-ar rcus" TARGET_STRIP="$B/llvm-strip" \
    TARGET_CFLAGS=-fPIC >/dev/null
fi
cmake -S "$R/nativo" -B "$T/arm" -DMGBA="$T/mgba" -DLUAJIT="$T/luajit-arm" -DCMAKE_BUILD_TYPE=Release \
  -DCMAKE_TOOLCHAIN_FILE="$T/android-ndk-r27c/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-28 >/dev/null
make -C "$T/arm" -j8 poke >/dev/null
J=$R/app/src/main/jniLibs/arm64-v8a; mkdir -p "$J"
"$B/llvm-strip" -o "$J/libpoke.so" "$T/arm/libpoke.so"

# scripts, sons e jogos
rm -rf "$T/pacote" "$R/app/src/main/assets"; mkdir -p "$T/pacote" "$R/app/src/main/assets/p/jogos"
bsdtar -xf "$RAR" -C "$T/pacote"
O=$(dirname "$(find "$T/pacote" -name readme.txt | head -1)")
cp -r "$O/lua" "$R/app/src/main/assets/p/lua"
rm "$R"/app/src/main/assets/p/lua/*.dll
cp "$R/nativo/vba.lua" "$R/nativo/mensagens-pt.lua" "$R/app/src/main/assets/p/"
python3 -I - "$O" "$R/app/src/main/assets/p/jogos" <<'PY'
import glob, sys, zipfile
for z in glob.glob(sys.argv[1] + '/*.zip'):
    with zipfile.ZipFile(z) as f:
        for i in f.infolist():
            n = i.filename.lower()
            nome = ('cristal.gbc' if 'cristal' in n else 'amarelo.gbc' if 'amar' in n
                    else 'rojo.gba' if 'rojo' in n else 'esmeralda.gba' if 'esmeralda' in n else None)
            if nome:
                open(sys.argv[2] + '/' + nome, 'wb').write(f.read(i))
PY
gradle -q -p "$R" assembleRelease
mkdir -p "$R/build"; cp "$R/app/build/outputs/apk/release/app-release.apk" "$R/build/pokemon-acessivel.apk"
ls -l "$R/build/pokemon-acessivel.apk"
