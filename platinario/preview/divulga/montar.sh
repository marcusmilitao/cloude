#!/bin/sh
# Grava as telas do app e renderiza o vídeo de divulgação. Uso: preview/divulga/montar.sh PASTA [PASTA_PRONTA_POR_minhas.py]
set -e
aqui=$(cd "$(dirname "$0")" && pwd); saida=$(mkdir -p "$1" && cd "$1" && pwd); proj="$saida/projeto"
[ -n "$SO_FILME" ] && SEM_GRAVAR=1
export HYPERFRAMES_NO_TELEMETRY=1 DO_NOT_TRACK=1
mkdir -p "$proj"; cp -r "$aqui/../../src/main/assets/web/." "$proj/"; cp "$aqui/colecao.js" "$aqui/filme.js" "$proj/"
filme=filme; [ -z "$2" ] || { filme=minhas; cp "$aqui/minhas.js" "$proj/"; cp "$aqui/minhas-colecao.js" "$proj/colecao.js"; mkdir -p "$proj/minhas"; cp "$2"/* "$proj/minhas/"; cat "$aqui/prontas.js" >> "$proj/carta.js"; sed -i 's/^export async function faces(c, larg) {/&\n  if (c.pronta \&\& !c.capa) return prontas(c, larg);/' "$proj/carta.js"; }
[ -n "$SEM_GRAVAR" ] || node "$aqui/capturar.cjs" "$proj" "$proj/quadros" $([ "$filme" = filme ] || echo minhas)
cp "$aqui/$filme.html" "$proj/index.html"
[ -n "$SO_GRAVAR" ] || ${HYPERFRAMES:-npx --yes hyperframes@0.10.79} render "$proj" -o "$saida/platideck-divulgacao.mp4" -f 30 --quiet
