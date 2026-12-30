#!/usr/bin/env bash
# Grava os guias com a voz do Bornal e publica o pacote na Release "voz", sempre com make_latest=false.
# Uso: voz.sh preparar | gravar PARTE | montar.  Só grava as frases que o pacote no ar ainda não tem; DO_ZERO=sim grava todas.
source "$(dirname "$0")/comum.sh"
REPO="${GITHUB_REPOSITORY:-victorchavespc/bornal}"
ETIQUETA=voz
FERRAMENTAS="$RAIZ/scripts/voz"
FRASES="$RAIZ/voz-frases"
SONS="$RAIZ/voz-sons"
PRONTOS="$RAIZ/voz-prontos"
# A voz é a gravação de referência. O tratamento (volume, efeito) é aplicado no fim, sobre as gravações guardadas sem ele: mudar o efeito não pede gravar de novo.
VOZ="$(sha256sum "$FERRAMENTAS/referencia.wav" | cut -c1-8)"
EFEITO="$(sha256sum "$FERRAMENTAS/tratamento.txt" | cut -c1-4)"

no_ar() { gh api "repos/$REPO/releases/tags/$ETIQUETA" --jq '.assets[].name' 2>/dev/null | grep "^gravacoes-$VOZ-.*\.voz$" | sort; }

baixar_base() { # baixa para $1 as gravações mais novas desta voz; falha se não houver
  local nome
  nome="$(no_ar | tail -1)" || return 1
  [ -n "$nome" ] && gh release download "$ETIQUETA" --repo "$REPO" --pattern "$nome" --output "$1"
}

# A rodada que gravou e caiu antes de publicar não se perde: os sons dela, mais novos que a base no ar, entram na seguinte.
aproveitar() { # põe em $1 os sons que ainda não estão lá, do mais novo para o mais velho
  local base zips id
  base="$(no_ar | tail -1 | sed -E 's/.*-([0-9]{12})\.voz/\1/')"; zips="$(mktemp -d)"; mkdir -p "$1"
  for pagina in 1 2 3; do gh api "repos/$REPO/actions/artifacts?per_page=100&page=$pagina" --jq '.artifacts[]|select((.name|startswith("sons-")) and (.expired|not))|"\(.created_at|gsub("[-T:Z]";"")|.[0:12]) \(.id)"'; done >"$zips/lista"
  while read -r quando id; do
    [[ "$quando" > "${base:-0}" ]] || continue
    gh api "repos/$REPO/actions/artifacts/$id/zip" >"$zips/$id.zip"
    # Sons de outra voz não servem. Os anteriores a 30/12/2026 não dizem de quem são: são desta.
    [ "$(unzip -p "$zips/$id.zip" voz.txt 2>/dev/null || echo "$VOZ")" = "$VOZ" ] && unzip -qn "$zips/$id.zip" '*.ogg' -d "$1" 2>/dev/null || true
  done <"$zips/lista"
  rm -rf "$zips"
}

enviar() { # envia e confere a soma que o GitHub calculou
  local vez
  for vez in 1 2 3; do gh release upload "$ETIQUETA" "$1" --repo "$REPO" --clobber && break; [ "$vez" -lt 3 ] || falha "Não enviou $1"; sleep 20; done
  [ "$(gh api "repos/$REPO/releases/tags/$ETIQUETA" --jq ".assets[]|select(.name==\"$(basename "$1")\").digest")" = "sha256:$(sha256sum "$1" | cut -c1-64)" ] || falha "O arquivo enviado não confere: $1"
}

montar() { # pasta com os sons e arquivo de saída
  BORNAL_SONS="$1" BORNAL_VOZ="$2" BORNAL_FRASES="$RAIZ/todas.tsv" ./gradlew :nucleo:test --tests '*VozGravadaTest' --rerun --no-configuration-cache -q
}

frases() {
  mkdir -p "$FRASES"
  BORNAL_FRASES="$FRASES/todas.tsv" ./gradlew :nucleo:test --tests '*VozGravadaTest' --tests '*PorExtensoTest' --rerun --no-configuration-cache -q
}

case "$1" in
  preparar)
    scripts/ambiente.sh
    aviso "Frases dos guias de hoje"
    frases
    base=-
    if [ "${DO_ZERO:-}" != sim ] && baixar_base "$FRASES/base.voz"; then base="$FRASES/base.voz"; fi
    faltam="$(python3 -I "$FERRAMENTAS/pacote.py" falta "$base" "$FRASES/todas.tsv" "$FRASES/faltam.tsv")"
    if [ "${DO_ZERO:-}" != sim ]; then
      ja="$(mktemp -d)"; aproveitar "$ja"
      while IFS= read -r linha; do [ -f "$ja/${linha%%$'\t'*}.ogg" ] || printf '%s\n' "$linha"; done <"$FRASES/faltam.tsv" >"$FRASES/novas.tsv"
      mv "$FRASES/novas.tsv" "$FRASES/faltam.tsv"; rm -rf "$ja"; faltam="$(wc -l <"$FRASES/faltam.tsv")"
    fi
    if [ -n "${QUANTAS:-}" ]; then shuf -n "$QUANTAS" --random-source=<(yes) "$FRASES/faltam.tsv" >"$FRASES/poucas.tsv"; mv "$FRASES/poucas.tsv" "$FRASES/faltam.tsv"; faltam="$(wc -l <"$FRASES/faltam.tsv")"; fi
    rm -f "$FRASES/base.voz"
    # Perto de 60 frases por máquina, porque a mais lenta faz 40 por hora; no máximo 14 das 20 que a conta tem ao mesmo tempo, para as rodadas do app não ficarem na fila.
    partes=$(((faltam + 59) / 60)); [ "$partes" -le 14 ] || partes=14; [ "$partes" -ge 1 ] || partes=1
    echo "::notice::Voz $VOZ: $faltam frases para gravar, em $partes partes"
    echo "partes=$(python3 -c "import json;print(json.dumps([f'{i}/$partes' for i in range(1,$partes+1)]))")" >>"${GITHUB_OUTPUT:-/dev/stdout}" ;;
  gravar)
    if [ ! -s "$FRASES/faltam.tsv" ]; then echo '::notice::Nenhuma frase nova: só o tratamento e o pacote.'; exit 0; fi
    mkdir -p "$SONS"; echo "$VOZ" >"$SONS/voz.txt"
    lscpu | grep -E 'Model name|^CPU\(s\)'; free -g | head -2
    pasta="$(mktemp -d)"
    aviso "Baixando os modelos"
    while read -r onde repo versao arquivo soma; do
      mkdir -p "$pasta/$onde"
      curl -fsSL --retry 8 --retry-all-errors --retry-delay 15 -o "$pasta/$onde/$arquivo" "https://huggingface.co/$repo/resolve/$versao/$arquivo"
      [ "$soma" = - ] || echo "$soma  $pasta/$onde/$arquivo" | sha256sum -c --quiet || falha "O modelo baixado não confere: $arquivo"
    done <"$FERRAMENTAS/modelos.txt"
    command -v ffmpeg >/dev/null || { sudo apt-get update -qq; sudo apt-get install -y -qq ffmpeg; }
    python3 -m venv "$pasta/python"
    "$pasta/python/bin/pip" install -q -r "$FERRAMENTAS/requisitos.txt"
    # Sem as contas de 16 bits no processador, a mesma conta em 32 bits é várias vezes mais rápida.
    precisao=float32; if grep -qE 'avx512_bf16|amx_bf16' /proc/cpuinfo; then precisao=bfloat16; fi
    aviso "Gravando a parte $2 em $precisao"
    HF_HUB_OFFLINE=1 "$pasta/python/bin/python" -P "$FERRAMENTAS/gravar.py" --voz "$pasta/voz" --ouvinte "$pasta/ouvinte" --frases "$FRASES/faltam.tsv" --referencia "$FERRAMENTAS/referencia.wav" \
      --dito "$FERRAMENTAS/referencia.txt" --saida "$SONS" --parte "$2" --precisao "$precisao" --semente "$((${GITHUB_RUN_NUMBER:-0} * 100))" --ate 18000 2>"$SAIDA/erros.txt" | tee "$SAIDA/gravacao.txt" \
      || { tail -30 "$SAIDA/erros.txt"; falha "A gravação parou"; } ;;
  montar)
    scripts/ambiente.sh
    [ "${DO_ZERO:-}" = sim ] || aproveitar "$SONS"
    if [ "${DO_ZERO:-}" != sim ] && baixar_base "$RAIZ/base.voz"; then python3 -I "$FERRAMENTAS/pacote.py" abrir "$RAIZ/base.voz" "$SONS"; fi
    cat "$SONS"/falhas-*.tsv 2>/dev/null >"$SAIDA/falhas.tsv" || true
    cut -f1,2 "$SAIDA/falhas.tsv" | head -50
    command -v ffmpeg >/dev/null || { sudo apt-get update -qq; sudo apt-get install -y -qq ffmpeg; }
    python3 -m venv "$RAIZ/voz-python"; "$RAIZ/voz-python/bin/pip" install -q numpy==2.5.5
    aviso "Tratando o som"
    "$RAIZ/voz-python/bin/python" -P "$FERRAMENTAS/tratar.py" "$SONS" "$FERRAMENTAS/tratamento.txt" "$PRONTOS"
    aviso "Montando os pacotes"
    hoje="$(date -u +%Y%m%d%H%M)"; pacote="$SAIDA/bornal-$VOZ-$EFEITO-$hoje.voz"; gravacoes="$SAIDA/gravacoes-$VOZ-$hoje.voz"
    montar "$SONS" "$gravacoes"; montar "$PRONTOS" "$pacote"
    faltam="$(python3 -I "$FERRAMENTAS/pacote.py" falta "$pacote" "$RAIZ/todas.tsv" "$SAIDA/faltam.tsv")"
    BORNAL_CONFERE="$pacote" BORNAL_COBERTURA="$SAIDA/cobertura.txt" ./gradlew :nucleo:test --tests '*VozGravadaTest' --rerun --no-configuration-cache -q
    aviso "O que a voz lê inteiro"; cat "$SAIDA/cobertura.txt"
    resumo="$(basename "$pacote") $(stat -c %s "$pacote") $(sha256sum "$pacote" | cut -c1-64), faltam $faltam frases; $(head -1 "$SAIDA/cobertura.txt")"
    if [ -n "${QUANTAS:-}" ]; then echo "::notice::Gravação de teste, nada publicado: $resumo"; exit 0; fi
    gh release view "$ETIQUETA" --repo "$REPO" >/dev/null 2>&1 || gh release create "$ETIQUETA" --repo "$REPO" --target "${GITHUB_SHA:-main}" --latest=false --title "Voz do Bornal" --notes "A leitura em voz alta que o Bornal baixa sozinho. Não é preciso baixar nada daqui.

Voz original, criada por computador para o Bornal com o VoxCPM2 (Apache 2.0). Não é a voz de nenhuma pessoa."
    antigas="$(no_ar || true)"
    enviar "$gravacoes"; enviar "$pacote"
    # As gravações sem tratamento só servem de base para a próxima vez: fica a mais nova. O pacote do app fica, porque versões antigas do app o pedem.
    for velha in $antigas; do gh release delete-asset "$ETIQUETA" "$velha" --repo "$REPO" --yes; done
    rm -f "$gravacoes"
    echo "::notice::$resumo" ;;
  *) falha "Uso: voz.sh preparar | gravar PARTE | montar" ;;
esac
