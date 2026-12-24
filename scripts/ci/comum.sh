#!/usr/bin/env bash
# Funções usadas por todos os scripts do Actions.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/../.."
RAIZ="$PWD"
SAIDA="$RAIZ/saida"
mkdir -p "$SAIDA"

aviso() { printf '\n== %s\n' "$*"; }
falha() { printf '::error::%s\n' "$*"; exit 1; }
tem_app() { [ -f "$RAIZ/app/build.gradle.kts" ]; }

# Encerra com sucesso, mas dizendo claramente que nada foi testado.
sem_app() { printf '::notice::%s\n' "O módulo app ainda não existe: $1 não rodou."; exit 0; }
