#!/usr/bin/env bash
# Gera os pacotes de mapa por estado e publica na Release "mapas", sempre com make_latest=false.
# ESTADO vazio: todos os de scripts/mapas/estados.json. ESTADO="SE AL": só esses. ESTADO=BA:falta gera só o que ainda não está na lista, e ":falta" faz isso com todos. ESTADO=mundo: o mapa-múndi que vai dentro do APK.
source "$(dirname "$0")/comum.sh"
REPO="${GITHUB_REPOSITORY:-victorchavespc/bornal}"
ETIQUETA=mapas
VERSAO="$(date -u +%Y-%m)"
FERRAMENTAS="$RAIZ/scripts/mapas"
CASA="$(mktemp -d)"
baixar() { curl -fsSL --compressed --retry 8 --retry-all-errors --retry-delay 10 --speed-limit 1000 --speed-time 120 -o "$2" "$1" || falha "Não baixou: $1"; }

aviso "Preparando"
python3 -m venv "$CASA/venv"
"$CASA/venv/bin/pip" install -q -r "$FERRAMENTAS/requisitos.txt"
py() { "$CASA/venv/bin/python" -I "$FERRAMENTAS/$1.py" "${@:2}"; }
GOBIN="$CASA/bin" go install github.com/protomaps/go-pmtiles@v1.31.2
PMTILES="$CASA/bin/go-pmtiles"

# A compilação diária do Protomaps fica poucos dias no ar: usa a mais nova que responder.
PLANETA=""
for atras in 0 1 2 3 4 5; do
  dia="https://build.protomaps.com/$(date -u -d "-$atras day" +%Y%m%d).pmtiles"
  if curl -fsS --retry 3 -r 0-99 -o /dev/null "$dia" 2>/dev/null; then PLANETA="$dia"; break; fi
done
[ -n "$PLANETA" ] || falha "Nenhuma compilação do Protomaps respondeu"
echo "Ruas de $PLANETA"

gh release view "$ETIQUETA" --repo "$REPO" >/dev/null 2>&1 || gh release create "$ETIQUETA" --repo "$REPO" --target "${GITHUB_SHA:-main}" --latest=false --title "Mapas do Bornal" --notes "Mapas, lugares e rotas que o Bornal baixa sozinho. Não é preciso baixar nada daqui.

Ruas e lugares: © colaboradores do OpenStreetMap (ODbL), quadros do Protomaps. Rotas: BRouter. Hospitais com soro: Ministério da Saúde e CNES. Satélite: CBERS-4A, INPE (CC BY 4.0)."

na_release() { # nome, soma e número de cada arquivo que está no ar
  local numero pagina
  numero="$(gh api "repos/$REPO/releases/tags/$ETIQUETA" --jq .id)"
  for pagina in 1 2 3 4 5; do gh api "repos/$REPO/releases/$numero/assets?per_page=100&page=$pagina" --jq '.[]|[.name,.digest,.id]|@tsv'; done
}

enviar() { # arquivos: envia e confere a soma que o GitHub calculou
  local arquivo nome vez
  for arquivo in "$@"; do
    nome="$(basename "$arquivo")"
    for vez in 1 2 3; do
      if gh release upload "$ETIQUETA" "$arquivo" --repo "$REPO" --clobber; then break; fi
      [ "$vez" -lt 3 ] || falha "Não enviou $nome"
      sleep 20
    done
    [ "$(na_release | awk -v n="$nome" '$1==n{print $2}')" = "sha256:$(sha256sum "$arquivo" | cut -c1-64)" ] || falha "O arquivo enviado não confere: $nome"
    echo "enviado: $nome"
  done
}

gerar_mundo() {
  local saida
  saida="$CASA/mundo-$(date -u +%Y%m%d).pmtiles"
  "$PMTILES" extract "$PLANETA" "$CASA/mundo.pmtiles" --maxzoom=5
  py mundo "$CASA/mundo.pmtiles" "$saida"
  "$PMTILES" verify "$saida"
  enviar "$saida"
  echo "::notice::Mapa-múndi: $(basename "$saida") $(sha256sum "$saida" | cut -c1-64)"
}

dado() { # sigla, campo e subcampo de estados.json
  python3 - "$FERRAMENTAS/estados.json" "$@" <<'PY'
import json, sys
valor = json.load(open(sys.argv[1], encoding="utf-8"))
for campo in sys.argv[2:]:
    valor = valor[campo]
print(",".join(map(str, valor)) if isinstance(valor, list) else json.dumps(valor) if isinstance(valor, dict) else valor)
PY
}

gerar_estado() { # sigla
  local uf="${1,,}" pasta="$CASA/$1" anterior=- arquivo parte nome
  mkdir -p "$pasta/prontos"
  ja_tem() { [ "$anterior" != - ] && grep -q "/$1\"" "$anterior"; }
  pular() { [ "$SO_FALTA" = 1 ] && ja_tem "$1"; }
  if na_release | grep "^mapas.json" >/dev/null; then
    gh release download "$ETIQUETA" --repo "$REPO" --pattern mapas.json --output "$pasta/anterior.json"
    anterior="$pasta/anterior.json"
  fi

  if ! pular "ruas-$uf-$VERSAO.pmtiles"; then
    aviso "$1: ruas"
    baixar "https://servicodados.ibge.gov.br/api/v3/malhas/estados/$(dado "$1" ibge)?formato=application/vnd.geo%2Bjson&qualidade=intermediaria" "$pasta/malha.json"
    py contorno "$pasta/malha.json" "$pasta/contorno.geojson"
    "$PMTILES" extract "$PLANETA" "$pasta/prontos/ruas-$uf-$VERSAO.pmtiles" --region="$pasta/contorno.geojson" --maxzoom=14
    "$PMTILES" verify "$pasta/prontos/ruas-$uf-$VERSAO.pmtiles"
  fi

  if ! pular "lugares-$uf-$VERSAO.db"; then
    aviso "$1: lugares e hospitais com soro"
    baixar "$(dado "$1" osm)" "$pasta/estado.osm.pbf"
    baixar "$(dado "$1" soro)" "$pasta/soro.pdf"
    [ -s "$CASA/cnes.zip" ] || baixar https://s3.sa-east-1.amazonaws.com/ckan.saude.gov.br/CNES/cnes_estabelecimentos_csv.zip "$CASA/cnes.zip"
    [ -s "$CASA/municipios.json" ] || baixar "https://servicodados.ibge.gov.br/api/v1/localidades/municipios?view=nivelado" "$CASA/municipios.json"
    py soro "$pasta/soro.pdf" "$CASA/cnes.zip" "$CASA/municipios.json" "$FERRAMENTAS/posicoes.json" "$pasta/soro.json" "$1" "$(dado "$1" soro)" "$(date -u +%Y-%m-%d)"
    py lugares "$pasta/estado.osm.pbf" "$pasta/prontos/lugares-$uf-$VERSAO.db" "$VERSAO" "$pasta/soro.json"
  fi

  py pacotes nomes "$1" "$VERSAO" >"$pasta/nomes.txt"
  while read -r arquivo parte; do
    case "$parte" in
      rotas)
        # Um quadro de rotas serve a vários estados.
        if ja_tem "$arquivo"; then continue; fi
        nome="${arquivo#rota-}"; nome="${nome%-"$VERSAO".rd5}"
        baixar "https://brouter.de/brouter/segments4/$nome.rd5" "$pasta/prontos/$arquivo" ;;
      satelite)
        if ja_tem "$arquivo"; then echo "Satélite sem mudança: $arquivo"; continue; fi
        nome="${arquivo#satelite-}"; nome="${nome%-????-??.*.pmtiles}"
        aviso "$1: satélite, $nome"
        dado "$1" satelite "$nome" >"$pasta/$nome.json"
        py satelite "$pasta/$nome.json" "$pasta/prontos/$arquivo" </dev/null
        "$PMTILES" verify "$pasta/prontos/$arquivo" ;;
    esac
  done <"$pasta/nomes.txt"

  aviso "$1: publicando"
  mkdir "$pasta/lista"
  py pacotes lista "$pasta/prontos" "$anterior" "$pasta/lista/mapas.json" "$1" "$VERSAO" "https://github.com/$REPO/releases/download/$ETIQUETA"
  if [ -n "$(ls "$pasta/prontos")" ]; then enviar "$pasta"/prontos/*; fi
  # A lista vai por último: ela só cita o que já está no ar.
  enviar "$pasta/lista/mapas.json"
  na_release | cut -f1 | py pacotes sobras "$pasta/lista/mapas.json" "$anterior" >"$pasta/sobras.txt"
  while read -r arquivo; do
    if [ -n "$arquivo" ]; then gh release delete-asset "$ETIQUETA" "$arquivo" --repo "$REPO" --yes; fi
  done <"$pasta/sobras.txt"
  echo "::notice::Mapas publicados: $1, $VERSAO"
}

if [ "${ESTADO:-}" = mundo ]; then gerar_mundo; exit 0; fi
SO_FALTA=0; ESTADO="${ESTADO:-}"
if [ "$ESTADO" != "${ESTADO%:falta}" ]; then SO_FALTA=1; ESTADO="${ESTADO%:falta}"; fi
if [ -n "${ESTADO:-}" ]; then SIGLAS="${ESTADO^^}"; else SIGLAS="$(python3 -c 'import json,sys; print(*json.load(open(sys.argv[1])))' "$FERRAMENTAS/estados.json")"; fi
falharam=""
for sigla in $SIGLAS; do
  # Um estado com problema não segura os outros. O "set -e" só vale dentro do parêntese se ele não estiver num "if".
  set +e; (set -e; gerar_estado "$sigla"); resultado=$?; set -e
  [ "$resultado" = 0 ] || { falharam="$falharam $sigla"; echo "::error::Mapa não publicado: $sigla"; }
  # Só a pasta deste estado, dentro da pasta temporária deste programa: a máquina não tem espaço para todos juntos.
  rm -rf "${CASA:?}/${sigla:?}"
done
[ -z "$falharam" ] || falha "Estados que faltaram:$falharam"
