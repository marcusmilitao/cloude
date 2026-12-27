#!/bin/sh
# Renderiza as fotos vivas. Uso: preview/montar-fotos.sh PASTA [números]
set -e
aqui=$(cd "$(dirname "$0")" && pwd); saida=$(mkdir -p "$1" && cd "$1" && pwd)
export HYPERFRAMES_NO_TELEMETRY=1 DO_NOT_TRACK=1
for item in 0:6 1:6 2:6; do
  n=${item%%:*}; dur=${item##*:}; proj="$saida/foto$n"
  case "${2:-012}" in *$n*) ;; *) continue ;; esac
  mkdir -p "$proj"; cp -r "$aqui/../src/main/assets/web/." "$proj/"; cp "$aqui/amostras.js" "$proj/"
  sed -e "s/__N__/$n/g" -e "s/__DUR__/$dur/g" "$aqui/foto.html" > "$proj/index.html"
  ${HYPERFRAMES:-npx --yes hyperframes@0.10.79} render "$proj" -o "$saida/foto$n.mp4" -f 30 -q looks --quiet
done
