#!/bin/sh
# Renderiza os filmes feitos à mão. Uso: preview/montar-especiais.sh PASTA [números]
set -e
aqui=$(cd "$(dirname "$0")" && pwd); saida=$(mkdir -p "$1" && cd "$1" && pwd)
export HYPERFRAMES_NO_TELEMETRY=1 DO_NOT_TRACK=1
for item in 0:10 1:10.2 2:10.8; do
  n=${item%%:*}; dur=${item##*:}; proj="$saida/especial$n"
  case "${2:-012}" in *$n*) ;; *) continue ;; esac
  mkdir -p "$proj"; cp -r "$aqui/../src/main/assets/web/." "$proj/"; cp "$aqui/amostras.js" "$proj/"
  sed -e "s/__N__/$n/g" -e "s/__DUR__/$dur/g" "$aqui/especial.html" > "$proj/index.html"
  ${HYPERFRAMES:-npx --yes hyperframes@0.10.79} render "$proj" -o "$saida/especial$n.mp4" -f 30 -q looks --quiet
done
