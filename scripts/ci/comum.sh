#!/usr/bin/env bash
# Funções usadas por todos os scripts do Actions.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/../.."
RAIZ="$PWD"
SAIDA="$RAIZ/saida"
mkdir -p "$SAIDA"

aviso() { printf '\n== %s\n' "$*"; }
falha() { printf '::error::%s\n' "$*"; exit 1; }

# Rodada curta, para acertar o robô sem esperar uma hora: uma linha "[so telas biblioteca PoeWidget LeBiblioteca]" na mensagem do commit
# roda no emulador só esses passos (nomes minúsculos) e, deles, só essas provas (nomes maiúsculos). "telas" é quem instala o app. Nunca publica.
SO="$(git log -1 --format=%B 2>/dev/null | sed -n 's/^\[so \([A-Za-z_ ]*\)\]$/\1/p' | head -1 || true)"
curta() { [ -n "$SO" ]; }
quer_passo() { ! curta || [[ " $SO " == *" $1 "* ]]; }
quer_prova() { [[ "$SO" != *[A-Z]* ]] || [[ " $SO " == *" $1 "* ]]; }

tem_app() { [ -f "$RAIZ/app/build.gradle.kts" ]; }

# Encerra com sucesso, mas dizendo claramente que nada foi testado.
sem_app() { printf '::notice::%s\n' "O módulo app ainda não existe: $1 não rodou."; exit 0; }
