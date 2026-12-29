#!/usr/bin/env bash
# Testes de unidade e de tela. As imagens das telas ficam em saida/telas.
source "$(dirname "$0")/comum.sh"
if curta; then echo "::notice::Rodada curta: os testes de unidade e de tela ficam para a rodada inteira."; exit 0; fi
aviso "Nenhum arquivo proibido no repositório"
# Os .pbf de assets/fontes são só as letras do mapa (Noto, licença livre).
proibidos=$(git ls-files | grep -Ei '\.(apk|aab|p12|pfx|jks|keystore|zim|pmtiles|rd5|mbtiles|litertlm|onnx|pbf|voz|ditado)$' | grep -v '^app/src/main/assets/fontes/' || true)
[ -z "$proibidos" ] || falha "Arquivo proibido no repositório: $proibidos"

scripts/ambiente.sh

aviso "Disco FAT32 de prova"
command -v mkfs.vfat >/dev/null || sudo -n apt-get install -y -qq dosfstools >/dev/null 2>&1 || true
imagem="$(mktemp)"; ponto="$(mktemp -d)"
truncate -s 64M "$imagem"
if mkfs.vfat -F 32 "$imagem" >/dev/null 2>&1 && sudo -n mount -o "loop,uid=$(id -u),gid=$(id -g)" "$imagem" "$ponto"; then
  export BORNAL_FAT32="$ponto"
  trap 'sudo umount "$ponto"' EXIT
else
  echo "::warning::Sem disco FAT32 de prova nesta máquina: esse teste foi pulado."
fi

aviso "Testes de todos os módulos"
resultado=0
./gradlew --no-daemon --continue :nucleo:test :roteador:test :app:testDebugUnitTest :app:lintDebug :aparelho:compileEmuladorKotlin || resultado=$?
for origem in app/build/telas app/build/reports/tests nucleo/build/reports/tests app/build/reports/lint-results-debug.html; do
  [ -e "$origem" ] && cp -r "$origem" "$SAIDA/$(echo "$origem" | tr / - | sed 's/-build//; s/-reports//')"
done
[ "$resultado" = 0 ] || exit "$resultado"

aviso "Nada que falte no Android mais antigo que o app aceita"
# O lint confere o app. O nucleo e o roteador, feitos sem Android, e o robô, que o lint não olha, só assim.
minimo="$(sed -n 's/.*minSdk = \([0-9]*\).*/\1/p' app/build.gradle.kts)"
sdk="$(sed -n 's/^sdk.dir=//p' local.properties)"
plataforma="$(ls -d "$sdk"/platforms/android-* | sort -V | tail -1)"
d8="$(ls -d "$sdk"/build-tools/* | sort -V | tail -1)/d8"
serve() { # nome, pasta das classes, exceções
  local nome="$1" classes="$2" dex; dex="$(mktemp -d)"; shift 2
  (cd "$classes" && zip -qr "$dex/tudo.jar" .)
  "$d8" --min-api "$minimo" --lib "$plataforma/android.jar" --output "$dex" "$dex/tudo.jar" >"$dex/d8.txt" 2>&1 || { cat "$dex/d8.txt"; falha "Não montei o $nome para conferir"; }
  python3 scripts/ci/android_minimo.py "$minimo" "$plataforma/data/api-versions.xml" "$@" "$dex"/classes*.dex || falha "O $nome usa o que não existe no Android API $minimo"
  echo "$nome serve do API $minimo em diante."
}
serve nucleo nucleo/build/classes/kotlin/main
serve roteador roteador/build/classes/java/main
serve robô aparelho/build/intermediates/built_in_kotlinc/emulador/compileEmuladorKotlin/classes --visto android/app/UiAutomation.clearCache

aviso "Nenhuma biblioteca que conte o uso do app"
# O ONNX Runtime traz coleta de dados da Microsoft nas versões mais novas, e ela entra sozinha pelo manifesto.
manifestos="$(find app/build/intermediates -name AndroidManifest.xml -path '*merged*')"
[ -n "$manifestos" ] || falha "Não achei o manifesto montado para conferir"
if suspeitos="$(grep -liE 'telemetry|analytics|firebase|crashlytics' $manifestos)"; then falha "Coleta de dados no manifesto: $suspeitos"; fi

aviso "O pacote do ditado no ar"
fonte=nucleo/src/main/kotlin/io/github/victorchavespc/bornal/nucleo/Ouvido.kt
arquivo="$(sed -n 's#.*/releases/download/ditado/\([a-z0-9-]*\)\$EXTENSAO.*#\1#p' "$fonte").ditado"; soma="$(sed -n 's/.*sha256 = "\([0-9a-f]\{64\}\)".*/\1/p' "$fonte")"
if noar="$(curl -fsSL --retry 5 --retry-all-errors "https://github.com/${GITHUB_REPOSITORY:-victorchavespc/bornal}/releases/download/ditado/$arquivo" | sha256sum | cut -c1-64)"; then
  [ "$noar" = "$soma" ] || falha "O pacote de ditado no ar não é o que o app espera: ninguém conseguiria baixar"
  echo "$arquivo confere."
else
  falha "O pacote de ditado não está no ar: rode o fluxo Ditado antes de publicar"
fi

aviso "O que a voz gravada lê inteiro"
fonte=nucleo/src/main/kotlin/io/github/victorchavespc/bornal/nucleo/VozGravada.kt
arquivo="$(sed -n 's/.*ARQUIVO = "\([a-z0-9-]*\).*/\1/p' "$fonte").voz"; soma="$(sed -n 's/.*sha256 = "\([0-9a-f]\{64\}\)".*/\1/p' "$fonte")"
voz="$(mktemp)"
if curl -fsSL --retry 5 --retry-all-errors -o "$voz" "https://github.com/${GITHUB_REPOSITORY:-victorchavespc/bornal}/releases/download/voz/$arquivo"; then
  [ "$(sha256sum "$voz" | cut -c1-64)" = "$soma" ] || falha "O pacote de voz no ar não é o que o app espera: ninguém conseguiria baixar"
  BORNAL_CONFERE="$voz" BORNAL_COBERTURA="$SAIDA/voz.txt" ./gradlew --no-daemon :nucleo:test --tests '*VozGravadaTest' --rerun --no-configuration-cache -q
  cat "$SAIDA/voz.txt"
  [ "$(wc -l <"$SAIDA/voz.txt")" -le 1 ] || echo "::warning::Guia mudou e a voz não: rode o fluxo Voz e atualize VozGravada.ATUAL. Hoje: $(head -1 "$SAIDA/voz.txt")"
else
  echo "::warning::Não deu para baixar o pacote de voz e conferir."
fi
rm -f "$voz"
