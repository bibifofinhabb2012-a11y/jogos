#!/bin/bash
# Imprime o classpath com as bibliotecas androidx usadas pelos apps Android, baixando uma vez do Maven do Google para ~/.cache/jogos-androidx.
# Serve só para o javac do testar-app.sh achar erro de verdade (sem isso, todo uso de androidx parecia erro). Sem rede: imprime o que já houver.
D="${ANDROIDX_CACHE:-$HOME/.cache/jogos-androidx}"; mkdir -p "$D"; B=https://dl.google.com/dl/android/maven2/androidx; CX=1.5.0
pega() { # caminho no Maven; .jar baixa direto, .aar extrai o classes.jar
  local n; n=$(basename "$1"); n="${n%.*}"
  [ -s "$D/$n.jar" ] && return
  case "$1" in
    *.jar) curl -sf --max-time 40 -o "$D/$n.jar.tmp" "$B/$1" && mv "$D/$n.jar.tmp" "$D/$n.jar" ;;
    *) curl -sf --max-time 40 -o "$D/$n.aar" "$B/$1" && unzip -p "$D/$n.aar" classes.jar > "$D/$n.jar.tmp" 2>/dev/null && [ -s "$D/$n.jar.tmp" ] && mv "$D/$n.jar.tmp" "$D/$n.jar"; rm -f "$D/$n.aar" "$D/$n.jar.tmp" ;;
  esac
}
for u in core/core/1.13.1/core-1.13.1.aar activity/activity/1.10.1/activity-1.10.1.aar annotation/annotation-jvm/1.8.0/annotation-jvm-1.8.0.jar \
  lifecycle/lifecycle-common/2.6.2/lifecycle-common-2.6.2.jar lifecycle/lifecycle-runtime/2.6.2/lifecycle-runtime-2.6.2.aar \
  lifecycle/lifecycle-viewmodel/2.6.2/lifecycle-viewmodel-2.6.2.aar savedstate/savedstate/1.2.1/savedstate-1.2.1.aar \
  camera/camera-core/$CX/camera-core-$CX.aar camera/camera-camera2/$CX/camera-camera2-$CX.aar camera/camera-lifecycle/$CX/camera-lifecycle-$CX.aar camera/camera-view/$CX/camera-view-$CX.aar; do pega "$u"; done
ls "$D"/*.jar 2>/dev/null | paste -sd:
