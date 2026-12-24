#!/usr/bin/env bash
# Prepara qualquer sessão ou máquina para compilar o Bornal: JDK 21 e SDK do Android.
# Baixa direto do Google, em paralelo e com conferência; não usa o sdkmanager, que é lento e envia estatísticas.
# Pode rodar quantas vezes quiser: só baixa o que falta.
set -euo pipefail
cd "$(dirname "$0")/.."
SDK="${ANDROID_HOME:-$HOME/android-sdk}"
BASE=https://dl.google.com/android/repository
# pacote -> pasta de destino dentro do SDK
declare -A DESTINO=(
  ["platform-tools"]="platform-tools"
  ["platforms;android-37.2"]="platforms/android-37.2"
  ["build-tools;37.0.0"]="build-tools/37.0.0"
)

if ! java -version 2>&1 | grep -q 'version "21'; then
  echo "Instalando o JDK 21"
  sudo=""; [ "$(id -u)" = 0 ] || sudo=sudo
  $sudo apt-get update -qq && $sudo apt-get install -y -qq openjdk-21-jdk-headless
fi

falta=()
for pacote in "${!DESTINO[@]}"; do
  [ -f "$SDK/${DESTINO[$pacote]}/source.properties" ] || falta+=("$pacote")
done

if [ "${#falta[@]}" -gt 0 ]; then
  temp="$(mktemp -d)"
  trap 'rm -rf "$temp"' EXIT
  curl -fsSL --retry 4 "$BASE/repository2-3.xml" -o "$temp/repo.xml"

  baixar() { # pacote
    local pacote="$1" destino="$SDK/${DESTINO[$1]}" pasta arquivo soma
    pasta="$(mktemp -d -p "$temp")"
    read -r arquivo soma < <(python3 -I - "$temp/repo.xml" "$pacote" <<'PY'
import sys, xml.etree.ElementTree as E
for p in E.parse(sys.argv[1]).getroot().iter('remotePackage'):
    if p.get('path') != sys.argv[2]: continue
    canal = p.find('channelRef')
    if canal is not None and canal.get('ref') != 'channel-0': continue
    for a in p.iter('archive'):
        if a.findtext('host-os') in (None, 'linux'):
            print(a.findtext('complete/url'), a.findtext('complete/checksum')); sys.exit()
sys.exit('pacote não encontrado: ' + sys.argv[2])
PY
)
    curl -fsSL --retry 4 "$BASE/$arquivo" -o "$pasta/pacote.zip"
    echo "$soma  $pasta/pacote.zip" | sha1sum -c --quiet
    mkdir "$pasta/conteudo"
    unzip -q "$pasta/pacote.zip" -d "$pasta/conteudo"
    mkdir -p "$(dirname "$destino")"
    rm -rf "$destino"
    mv "$pasta/conteudo"/* "$destino"
    echo "Instalado: $pacote"
  }

  processos=()
  for pacote in "${falta[@]}"; do baixar "$pacote" & processos+=("$!"); done
  for processo in "${processos[@]}"; do wait "$processo"; done
fi

echo "sdk.dir=$SDK" >local.properties
echo "Pronto. SDK em $SDK"
