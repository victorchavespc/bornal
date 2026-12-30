#!/usr/bin/env bash
# Monta o pacote que reconhece plantas, prova com fotos e publica na Release "plantas", sempre com make_latest=false.
# Uso: plantas.sh.  Com PROVAR=sim, para antes de publicar.  Depois de publicar, ponha o nome, o tamanho e a soma em PacoteDePlantas.ATUAL.
source "$(dirname "$0")/comum.sh"
FERRAMENTAS="$RAIZ/scripts/plantas"
pasta="$(mktemp -d)"
cd "$RAIZ"

aviso "O modelo e os nomes"
grep -v '^#' "$FERRAMENTAS/origem.txt" | while read -r soma nome endereco; do
  curl -fsSL --retry 8 --retry-all-errors --retry-delay 15 -o "$pasta/$nome" "$endereco"
  echo "$soma  $pasta/$nome" | sha256sum -c --quiet || falha "$nome não confere com scripts/plantas/origem.txt"
done
python3 -m venv "$pasta/python"
"$pasta/python/bin/pip" install -q -r "$FERRAMENTAS/requisitos.txt"
py() { "$pasta/python/bin/python" -P "$@"; }

aviso "Os vetores das plantas do Brasil"
py "$FERRAMENTAS/vetores.py" "$pasta" "$FERRAMENTAS/especies.tsv" "$pasta/vetores.npz"
rm -f "$pasta/nomes.npy"
aviso "O modelo em 8 bits"
py "$FERRAMENTAS/olho.py" "$pasta" "$pasta/olho.onnx"
rm -f "$pasta/modelo.safetensors"
py "$FERRAMENTAS/montar.py" "$pasta/olho.onnx" "$pasta/vetores.npz" "$FERRAMENTAS/especies.tsv" "$FERRAMENTAS/venenosas.tsv" "$pasta/pacote"
soma="$(sha256sum "$pasta/pacote" | cut -c1-64)"
arquivo="brasil-${soma:0:8}.plantas"; mv "$pasta/pacote" "$pasta/$arquivo"
echo "::notice::$arquivo, $(stat -c %s "$pasta/$arquivo") bytes, sha256 $soma"

aviso "Fotos de prova"
mkdir -p "$pasta/fotos"
grep -v '^#' "$FERRAMENTAS/fotos.tsv" | while IFS=$'\t' read -r numero _ endereco; do
  curl -fsSL --retry 3 --retry-all-errors -m 60 -o "$pasta/fotos/$numero.jpg" "$endereco" || echo "sem a foto $numero"
done
scripts/ambiente.sh
BORNAL_PLANTAS="$pasta/$arquivo" BORNAL_FOTOS="$pasta/fotos" ./gradlew --no-daemon :nucleo:test --tests '*PlantasTest' --rerun --no-configuration-cache -i >"$SAIDA/plantas.txt" 2>&1 ||
  { grep -E "FAILED|Error|Plantas:" "$SAIDA/plantas.txt" | head -20; falha "O reconhecedor de plantas não passou na prova"; }
grep -hE "^ *Plantas:" "$SAIDA/plantas.txt" | tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}"

[ "${PROVAR:-}" = sim ] && exit 0
aviso "Publicando"
repo="${GITHUB_REPOSITORY:-victorchavespc/bornal}"
# Sem a Release, o gh escreve o erro na saída: só vale o que ele diz quando dá certo.
id="$(gh api "repos/$repo/releases/tags/plantas" --jq .id 2>/dev/null)" || id="$(gh api "repos/$repo/releases" -f tag_name=plantas -f name="Plantas" -f body="Reconhecedor de plantas que o Bornal baixa sozinho. Modelo BioCLIP 2, do Imageomics Institute (licença MIT), só a parte da imagem, reduzida a 8 bits. Nomes da Flora e Funga do Brasil, do Jardim Botânico do Rio de Janeiro (CC BY 4.0). Venenosas: guia do CIT/RS, manual da UNIFAL e tese da UFPE, com texto do Bornal." -f make_latest=false --jq .id)"
curl -fsS --retry 3 -X POST -H "Authorization: Bearer $GH_TOKEN" -H 'Content-Type: application/octet-stream' -T "$pasta/$arquivo" "https://uploads.github.com/repos/$repo/releases/$id/assets?name=$arquivo" -o /dev/null
[ "$(curl -fsSL --retry 5 --retry-all-errors "https://github.com/$repo/releases/download/plantas/$arquivo" | sha256sum | cut -c1-64)" = "$soma" ] || falha "O que ficou no ar não confere"
echo "Publicado: $arquivo"
