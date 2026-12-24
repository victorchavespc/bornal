#!/usr/bin/env bash
# Abre o segredo ASSINATURA numa pasta temporária e confere se é a chave certa.
# Uso: ASSINATURA=... assinatura.sh PASTA   -> grava PASTA/bornal.p12 e PASTA/senha
# Formato: BORNAL1.<12 primeiros do SHA-256 do trecho final>.<senha>.<PKCS12 em base64>
set -euo pipefail
aqui="$(cd "$(dirname "$0")/../.." && pwd)"
pasta="$1"
umask 077
erro() { printf '::error::%s\n' "$*"; exit 1; }

# Copiar pelo celular pode trazer espaço ou quebra de linha: remove.
texto="$(printf '%s' "${ASSINATURA:?Falta o segredo ASSINATURA}" | tr -d '[:space:]')"
IFS=. read -r marca conferencia senha conteudo <<<"$texto"
[ "$marca" = BORNAL1 ] || erro "O segredo ASSINATURA não começa com BORNAL1: copie o texto inteiro de novo."
[ "$(printf '%s' "$conteudo" | sha256sum | cut -c1-12)" = "$conferencia" ] || erro "O segredo ASSINATURA está incompleto: copie o texto inteiro de novo."
printf '%s' "$conteudo" | base64 -d >"$pasta/bornal.p12"
printf '%s' "$senha" >"$pasta/senha"

esperado="$(cat "$aqui/gradle/certificado-sha256.txt")"
obtido="$(SENHA_LOJA="$senha" keytool -exportcert -alias bornal -keystore "$pasta/bornal.p12" -storepass:env SENHA_LOJA 2>/dev/null | sha256sum | cut -c1-64)"
[ "$obtido" = "$esperado" ] || erro "A chave não é a definitiva do Bornal. Publicar com ela quebraria a atualização de todos."
echo "Chave de assinatura conferida."
