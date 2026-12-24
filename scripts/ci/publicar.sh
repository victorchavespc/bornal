#!/usr/bin/env bash
# Assina, testa a atualização por cima da versão anterior e publica.
source "$(dirname "$0")/comum.sh"
if [ -z "${ASSINATURA:-}" ]; then
  tem_app && falha "Falta o segredo ASSINATURA em Settings > Secrets and variables > Actions."
  printf '::notice::O segredo ASSINATURA ainda não foi criado.\n'
else
  scripts/ci/assinatura.sh "$(mktemp -d)"
fi
tem_app || sem_app "publicação"
