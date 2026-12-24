#!/usr/bin/env bash
# Prepara qualquer sessão ou máquina para compilar o Bornal: JDK 21 e SDK do Android.
# Pode rodar quantas vezes quiser: só baixa o que falta.
set -euo pipefail
cd "$(dirname "$0")/.."
PACOTES=("platform-tools" "platforms;android-37.2" "build-tools;37.0.0")
SDK="${ANDROID_HOME:-$HOME/android-sdk}"

if ! java -version 2>&1 | grep -q 'version "21'; then
  echo "Instalando o JDK 21"
  sudo=""; [ "$(id -u)" = 0 ] || sudo=sudo
  $sudo apt-get update -qq && $sudo apt-get install -y -qq openjdk-21-jdk-headless
fi

mkdir -p "$SDK"
if [ ! -x "$SDK/cmdline-tools/latest/bin/sdkmanager" ]; then
  echo "Baixando as ferramentas do SDK do Android"
  base=https://dl.google.com/android/repository
  temp="$(mktemp -d)"
  trap 'rm -rf "$temp"' EXIT
  curl -fsSL --retry 4 "$base/repository2-3.xml" -o "$temp/repo.xml"
  read -r arquivo soma < <(python3 -I - "$temp/repo.xml" <<'PY'
import sys, xml.etree.ElementTree as E
for p in E.parse(sys.argv[1]).getroot().iter('remotePackage'):
    if p.get('path') != 'cmdline-tools;latest': continue
    for a in p.iter('archive'):
        if a.findtext('host-os') == 'linux':
            print(a.findtext('complete/url'), a.findtext('complete/checksum'))
PY
)
  curl -fsSL --retry 4 "$base/$arquivo" -o "$temp/ferramentas.zip"
  echo "$soma  $temp/ferramentas.zip" | sha1sum -c --quiet
  unzip -q "$temp/ferramentas.zip" -d "$temp"
  mkdir -p "$SDK/cmdline-tools"
  mv "$temp/cmdline-tools" "$SDK/cmdline-tools/latest"
fi

# "yes" termina com erro de propósito quando o sdkmanager fecha a entrada.
(yes || true) | "$SDK/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$SDK" --licenses >/dev/null
"$SDK/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$SDK" "${PACOTES[@]}" "$@" >/dev/null
echo "sdk.dir=$SDK" >local.properties
echo "Pronto. SDK em $SDK"
