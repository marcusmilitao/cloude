#!/bin/sh
# Renderiza os filmes das platinas em MP4 com o HyperFrames (Node 22, Chrome e ffmpeg).
# Uso: preview/montar.sh PASTA_DE_SAIDA
set -e
aqui=$(cd "$(dirname "$0")" && pwd); saida=$(mkdir -p "$1" && cd "$1" && pwd)
export HYPERFRAMES_NO_TELEMETRY=1 DO_NOT_TRACK=1
for item in 0:8.4 1:7.4 2:6.6; do
  n=${item%%:*}; dur=${item##*:}; proj="$saida/projeto$n"
  mkdir -p "$proj"; cp -r "$aqui/../src/main/assets/web/." "$proj/"
  sed -e "s/__N__/$n/g" -e "s/__DUR__/$dur/g" "$aqui/composicao.html" > "$proj/index.html"
  ${HYPERFRAMES:-npx --yes hyperframes@0.10.79} render "$proj" -o "$saida/platina$n.mp4" -f 30 -q looks --quiet
done
