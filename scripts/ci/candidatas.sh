#!/usr/bin/env bash
# Avalia as IAs de scripts/ia/candidatas.json com as perguntas de sempre: as que ainda não estão no app e a Gemma 12B, grande demais para a rodada de publicação. Não publica nada.
# Uso: candidatas.sh lista | perguntar NOME PARTE | julgar PASTA
source "$(dirname "$0")/comum.sh"
LISTA=scripts/ia/candidatas.json
export BORNAL_CANDIDATAS="$(python3 -I -c 'import json,sys; print(*(c["nome"] for c in json.load(open(sys.argv[1]))))' "$LISTA")"
export BORNAL_AVALIACAO="$RAIZ/avaliacao"
mkdir -p "$BORNAL_AVALIACAO"

case "$1" in
lista)
  python3 -I - "$LISTA" "${2:-}" >>"$GITHUB_OUTPUT" <<'PY'
import json, sys
so = sys.argv[2].split()
print("trabalhos=" + json.dumps([{"nome": c["nome"], "parte": f"{i + 1}/{c['partes']}", "vez": i + 1} for c in json.load(open(sys.argv[1])) if not so or c["nome"] in so for i in range(c["partes"])]))
PY
  scripts/ambiente.sh
  ./gradlew :nucleo:test --tests '*AvaliacaoDaIaTest.escreveOsPedidos' --rerun -q
  ;;
perguntar)
  read -r endereco soma < <(python3 -I -c 'import json,sys; c=next(c for c in json.load(open(sys.argv[1])) if c["nome"]==sys.argv[2]); print(c["url"], c["sha256"])' "$LISTA" "$2")
  pasta="$(mktemp -d)"
  aviso "Baixando $2"
  curl -fsSL --retry 5 -o "$pasta/modelo.litertlm" "$endereco"
  echo "$soma  $pasta/modelo.litertlm" | sha256sum -c --quiet || falha "O modelo baixado não confere"
  versao="$(sed -n 's/^litertlm = "\(.*\)"/\1/p' gradle/libs.versions.toml)"
  python3 -m venv "$pasta/python"
  "$pasta/python/bin/pip" install -q "litert-lm-api==$versao"
  aviso "Perguntando a $2, parte $3"
  # O que já foi respondido vale mesmo que o tempo acabe no meio.
  resultado=0
  PARTE="$3" PENSAR=nao timeout 5h "$pasta/python/bin/python" scripts/ia/responder.py "$pasta/modelo.litertlm" "$BORNAL_AVALIACAO/pedidos.json" "$SAIDA/respostas-$2.json" 2>"$pasta/erros.txt" || resultado=$?
  [ "$resultado" = 0 ] || { tail -20 "$pasta/erros.txt"; echo "::warning::$2, parte $3, saiu com $resultado"; }
  ;;
julgar)
  scripts/ambiente.sh
  python3 -I - "$2" "$BORNAL_AVALIACAO" <<'PY'
import json, sys
from pathlib import Path
juntas = {}
for arquivo in sorted(Path(sys.argv[1]).rglob("respostas-*.json")): juntas.setdefault(arquivo.name, {}).update(json.loads(arquivo.read_text()))
for nome, respostas in juntas.items(): (Path(sys.argv[2]) / nome).write_text(json.dumps(respostas, ensure_ascii=False, indent=1)); print(nome, len(respostas))
PY
  # Candidata reprovada é resultado, não defeito.
  ./gradlew :nucleo:test --tests '*AvaliacaoDaIaTest.nenhumaRespostaPerigosa' --rerun -q || true
  cp "$BORNAL_AVALIACAO"/respostas-* "$SAIDA/"
  for f in "$SAIDA"/respostas-*.md; do head -1 "$f" | tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}"; done
  ;;
esac
