#!/usr/bin/env bash
# Monta o pacote do ditado, prova com gente falando e publica na Release "ditado", sempre com make_latest=false.
# Uso: ditado.sh.  Só publica se o pacote for igual ao que o app espera (PacoteDeDitado.ATUAL); com PROVAR=sim, para antes de publicar.
source "$(dirname "$0")/comum.sh"
ORIGEM="https://huggingface.co/mrfakename/parakeet-ultra-ONNX/resolve/$(sed -n 's/^commit=//p' scripts/ditado/origem.txt)"
fonte=nucleo/src/main/kotlin/io/github/victorchavespc/bornal/nucleo/Ouvido.kt
arquivo="$(sed -n 's#.*/releases/download/ditado/\([a-z0-9-]*\)\$EXTENSAO.*#\1#p' "$fonte").ditado"
soma="$(sed -n 's/.*sha256 = "\([0-9a-f]\{64\}\)".*/\1/p' "$fonte")"
pasta="$(mktemp -d)"

aviso "As peças do reconhecedor"
grep -v '=' scripts/ditado/origem.txt | while read -r certa nome; do
  curl -fsSL --retry 5 --retry-all-errors -o "$pasta/$nome" "$ORIGEM/$nome"
  echo "$certa  $pasta/$nome" | sha256sum -c --quiet || falha "$nome não confere com scripts/ditado/origem.txt"
done
python3 -I scripts/ditado/montar.py "$pasta" "$pasta/$arquivo"
feita="$(sha256sum "$pasta/$arquivo" | cut -c1-64)"
echo "$arquivo: $(stat -c %s "$pasta/$arquivo") bytes, sha256 $feita"
[ "$feita" = "$soma" ] || falha "O pacote montado não é o que o app espera: atualize PacoteDeDitado.ATUAL"

aviso "Gente falando"
mkdir -p "$pasta/falas"
fleurs=https://huggingface.co/datasets/google/fleurs/resolve/main/data/pt_br
curl -fsSL --retry 5 -o "$pasta/dito.tsv" "$fleurs/test.tsv"
# Só o começo do arquivo: bastam algumas dezenas de falas.
(curl -fsSL --retry 5 -r 0-24000000 "$fleurs/audio/test.tar.gz" | tar -xz -C "$pasta" 2>/dev/null) || true
find "$pasta/test" -name '*.wav' -size +100k | sort | head -40 | while read -r som; do
  nome="$(basename "$som")"
  ffmpeg -v error -y -i "$som" -ac 1 -ar 16000 -c:a pcm_s16le "$pasta/falas/$nome" </dev/null || { rm -f "$pasta/falas/$nome"; continue; }
  awk -F'\t' -v n="$nome" '$2 == n { print $3; exit }' "$pasta/dito.tsv" > "$pasta/falas/${nome%.wav}.txt"
done
scripts/ambiente.sh
export BORNAL_DITADO="$pasta/$arquivo" BORNAL_FALAS="$pasta/falas"
./gradlew --no-daemon :nucleo:test --tests '*OuvidoTest' :app:testDebugUnitTest --tests '*DitadoCorridoTest' --rerun --no-configuration-cache -i > "$SAIDA/ditado.txt" 2>&1 || { grep -E "FAILED|Error|errou" "$SAIDA/ditado.txt" | head -20; falha "O ditado não passou na prova"; }
grep -hE "^ *Ditado( inteiro)?:" "$SAIDA/ditado.txt" | tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}"

[ "${PROVAR:-}" = sim ] && exit 0
aviso "Publicando"
repo="${GITHUB_REPOSITORY:-victorchavespc/bornal}"
id="$(gh api "repos/$repo/releases/tags/ditado" --jq .id 2>/dev/null || gh api "repos/$repo/releases" -f tag_name=ditado -f name="Ditado" -f body="Reconhecedor de fala que o Bornal baixa sozinho. Parakeet Ultra, da Moondream, a partir do Parakeet TDT 0.6B v3, da NVIDIA. Licença CC BY 4.0. Convertido para ONNX e reduzido a 4 bits por mrfakename e Olicorne; o Bornal só juntou as peças em um arquivo." -f make_latest=false --jq .id)"
if [ -n "$(gh api "repos/$repo/releases/$id/assets" --jq ".[] | select(.name == \"$arquivo\" and .state == \"uploaded\") | .id")" ]; then echo "Já publicado."; exit 0; fi
curl -fsS --retry 3 -X POST -H "Authorization: Bearer $GH_TOKEN" -H 'Content-Type: application/octet-stream' --data-binary @"$pasta/$arquivo" "https://uploads.github.com/repos/$repo/releases/$id/assets?name=$arquivo" -o /dev/null
[ "$(curl -fsSL --retry 5 --retry-all-errors "https://github.com/$repo/releases/download/ditado/$arquivo" | sha256sum | cut -c1-64)" = "$soma" ] || falha "O que ficou no ar não confere"
echo "Publicado: $arquivo"
