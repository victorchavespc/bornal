#!/usr/bin/env bash
# Prepara qualquer sessão ou máquina para compilar o Bornal: JDK 21 e SDK do Android.
# Baixa direto do Google, em paralelo e com conferência; não usa o sdkmanager, que é lento e envia estatísticas.
# Pode rodar quantas vezes quiser: só baixa o que falta.
# Cada pacote ganha um package.xml, que não vem no zip: sem ele o Gradle não reconhece a plataforma 37.2 e tenta baixá-la de novo.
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

falta=() sem_registro=()
for pacote in "${!DESTINO[@]}"; do
  pasta="$SDK/${DESTINO[$pacote]}"
  [ -f "$pasta/source.properties" ] || falta+=("$pacote")
  [ -f "$pasta/source.properties" ] && [ -s "$pasta/package.xml" ] || sem_registro+=("$pacote")
done

# Pacote que falta também está sem registro: a segunda lista contém a primeira.
if [ "${#sem_registro[@]}" -gt 0 ]; then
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

  # Descreve o pacote com o que o Google publica dele. A revisão é a que está no disco, que pode ser mais antiga.
  registrar() { # pacote
    local pasta="$SDK/${DESTINO[$1]}"
    python3 -I - "$temp/repo.xml" "$1" "$pasta/source.properties" >"$temp/package.xml" <<'PY'
import re, sys
from xml.dom import minidom
raiz = minidom.parse(sys.argv[1]).documentElement
def filho(pacote, nome): return next((n for n in pacote.childNodes if n.nodeName == nome), None)
def estavel(pacote): return (canal := filho(pacote, 'channelRef')) is None or canal.getAttribute('ref') == 'channel-0'
pacote = next((p for p in raiz.getElementsByTagName('remotePackage') if p.getAttribute('path') == sys.argv[2] and estavel(p)), None)
if pacote is None: sys.exit('pacote não encontrado: ' + sys.argv[2])
numeros = re.findall(r'\d+', re.search(r'^Pkg\.Revision=(.*)$', open(sys.argv[3]).read(), re.M)[1])
revisao = ''.join(f'<{n}>{v}</{n}>' for n, v in zip(('major', 'minor', 'micro', 'preview'), numeros))
# Os prefixos são os do original, porque o xsi:type de type-details aponta para eles.
espacos = ' '.join(f'{n}="{v}"' for n, v in raiz.attributes.items() if n.startswith('xmlns:'))
print('<?xml version="1.0" encoding="UTF-8" standalone="yes"?>')
print(f'<common:repository {espacos}><localPackage path="{sys.argv[2]}" obsolete="false">')
print(filho(pacote, 'type-details').toxml())
print(f'<revision>{revisao}</revision>{filho(pacote, "display-name").toxml()}</localPackage></common:repository>')
PY
    mv "$temp/package.xml" "$pasta/package.xml"
    echo "Registrado: $1"
  }

  processos=()
  for pacote in "${falta[@]}"; do baixar "$pacote" & processos+=("$!"); done
  for processo in "${processos[@]}"; do wait "$processo"; done
  for pacote in "${sem_registro[@]}"; do registrar "$pacote"; done
fi

echo "sdk.dir=$SDK" >local.properties
echo "Pronto. SDK em $SDK"
