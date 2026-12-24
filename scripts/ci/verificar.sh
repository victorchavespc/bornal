#!/usr/bin/env bash
# Testes de unidade e de tela.
source "$(dirname "$0")/comum.sh"
aviso "Nenhum arquivo proibido no repositório"
proibidos=$(git ls-files | grep -Ei '\.(apk|aab|p12|pfx|jks|keystore|zim|pmtiles|rd5|mbtiles|litertlm|pbf)$' || true)
[ -z "$proibidos" ] || falha "Arquivo proibido no repositório: $proibidos"

aviso "Testes dos módulos sem Android"
./gradlew --no-daemon :nucleo:test :roteador:test
tem_app || sem_app "teste do app"
