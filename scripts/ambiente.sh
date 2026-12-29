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
  # Sem o package.xml, o Gradle pode não reconhecer o pacote e pedir para baixá-lo outra vez.
  [ -f "$SDK/${DESTINO[$pacote]}/source.properties" ] && [ -f "$SDK/${DESTINO[$pacote]}/package.xml" ] || falta+=("$pacote")
done

if [ "${#falta[@]}" -gt 0 ]; then
  temp="$(mktemp -d)"
  trap 'rm -rf "$temp"' EXIT
  curl -fsSL --retry 4 "$BASE/repository2-3.xml" -o "$temp/repo.xml"

  baixar() { # pacote
    local pacote="$1" destino="$SDK/${DESTINO[$1]}" pasta arquivo soma
    pasta="$(mktemp -d -p "$temp")"
    # Diz o que baixar e escreve o package.xml, que o sdkmanager deixaria: o source.properties da plataforma 37.2 vem do Google mal preenchido,
    # e só por ele o Gradle não a reconhece. A licença fica de fora: aqui ninguém a aceitou.
    read -r arquivo soma < <(python3 -I - "$temp/repo.xml" "$pacote" "$pasta/package.xml" <<'PY'
import re, sys, xml.etree.ElementTree as E
lista, pacote, descricao = sys.argv[1:]
texto = open(lista, encoding='utf-8').read()
raiz = re.search(r'<sdk:sdk-repository\b[^>]*>', texto).group()
for bloco in re.findall(r'<remotePackage path="%s".*?</remotePackage>' % re.escape(pacote), texto, re.S):
    p = E.fromstring(raiz + bloco + '</sdk:sdk-repository>').find('remotePackage')
    canal = p.find('channelRef')
    if canal is not None and canal.get('ref') != 'channel-0': continue
    for a in p.iter('archive'):
        if a.findtext('host-os') in (None, 'linux'):
            partes = ''.join(re.search(r'<%s\b(?:[^>]*/>|.*?</%s>)' % (nome, nome), bloco, re.S).group() for nome in ('type-details', 'revision', 'display-name'))
            with open(descricao, 'w', encoding='utf-8') as saida:
                saida.write(f'<?xml version="1.0" encoding="UTF-8"?>\n{raiz}<localPackage path="{pacote}" obsolete="false">{partes}</localPackage></sdk:sdk-repository>\n')
            print(a.findtext('complete/url'), a.findtext('complete/checksum')); sys.exit()
sys.exit('pacote não encontrado: ' + pacote)
PY
)
    curl -fsSL --retry 4 "$BASE/$arquivo" -o "$pasta/pacote.zip"
    echo "$soma  $pasta/pacote.zip" | sha1sum -c --quiet
    mkdir "$pasta/conteudo"
    unzip -q "$pasta/pacote.zip" -d "$pasta/conteudo"
    mkdir -p "$(dirname "$destino")"
    rm -rf "$destino"
    mv "$pasta/package.xml" "$pasta/conteudo"/*/
    mv "$pasta/conteudo"/* "$destino"
    echo "Instalado: $pacote"
  }

  processos=()
  for pacote in "${falta[@]}"; do baixar "$pacote" & processos+=("$!"); done
  for processo in "${processos[@]}"; do wait "$processo"; done
fi

echo "sdk.dir=$SDK" >local.properties
echo "Pronto. SDK em $SDK"
