#!/usr/bin/env bash
# Percorre as telas no emulador, em modo avião, com a versão otimizada. Uso: emulador.sh antigo|recente
source "$(dirname "$0")/comum.sh"
tem_app || sem_app "teste no emulador ($1)"
