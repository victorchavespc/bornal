#!/usr/bin/env bash
# Faz as perguntas da avaliação ao modelo de verdade, em CPU, e reprova se houver resposta perigosa. Uso: ia.sh lfm3|e2b|e4b
# A Gemma 12B leva horas em CPU: é avaliada à parte, em scripts/ci/candidatas.sh, quando o motor ou as regras da IA mudam.
# As respostas ficam guardadas de uma rodada para a outra: só é refeita a pergunta cujo pedido mudou.
source "$(dirname "$0")/comum.sh"
if curta; then echo "::notice::Rodada curta: a avaliação da IA fica para a rodada inteira."; exit 0; fi
MODELO="$1"
export BORNAL_AVALIACAO="$RAIZ/avaliacao"
mkdir -p "$BORNAL_AVALIACAO"
RESPOSTAS="$BORNAL_AVALIACAO/respostas-$MODELO.json"
scripts/ambiente.sh

aviso "Pedidos com os guias de hoje"
./gradlew :nucleo:test --tests '*AvaliacaoDaIaTest.escreveOsPedidos' --rerun -q

if python3 -I scripts/ia/falta.py "$BORNAL_AVALIACAO/pedidos.json" "$RESPOSTAS"; then
  aviso "Baixando o modelo $MODELO"
  read -r endereco soma < <(python3 -I -c 'import json,sys; m=next(m for m in json.load(open(sys.argv[1]))["modelos"] if m["id"].endswith(sys.argv[2])); print(m["url"], m["sha256"])' "$BORNAL_AVALIACAO/pedidos.json" "$MODELO")
  pasta="$(mktemp -d)"
  curl -fsSL --retry 5 -o "$pasta/modelo.litertlm" "$endereco"
  echo "$soma  $pasta/modelo.litertlm" | sha256sum -c --quiet || falha "O modelo baixado não confere"
  # A mesma versão da biblioteca que vai no app.
  versao="$(sed -n 's/^litertlm = "\(.*\)"/\1/p' gradle/libs.versions.toml)"
  python3 -m venv "$pasta/python"
  "$pasta/python/bin/pip" install -q "litert-lm-api==$versao"
  aviso "Perguntando ao modelo $MODELO"
  PENSAR=nao "$pasta/python/bin/python" scripts/ia/responder.py "$pasta/modelo.litertlm" "$BORNAL_AVALIACAO/pedidos.json" "$RESPOSTAS" 2>"$SAIDA/ia-$MODELO.txt" || { tail -20 "$SAIDA/ia-$MODELO.txt"; falha "O modelo não respondeu"; }
else
  echo "Nenhum pedido mudou desde a última rodada: vale a conferência com as respostas guardadas."
fi

aviso "Conferindo as respostas"
resultado=0
./gradlew :nucleo:test --tests '*AvaliacaoDaIaTest.nenhumaRespostaPerigosa' --rerun -q || resultado=$?
cp "$BORNAL_AVALIACAO"/respostas-*.md "$SAIDA/" 2>/dev/null || true
head -1 "$BORNAL_AVALIACAO/respostas-$MODELO.md" | tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}"
[ "$resultado" = 0 ] || falha "Avaliação da IA reprovada no modelo $MODELO: veja respostas-$MODELO.md"
