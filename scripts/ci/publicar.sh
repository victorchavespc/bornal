#!/usr/bin/env bash
# Assina e publica a versão de versao.properties, se ela ainda não saiu.
# Só roda depois de "verificar" e "emulador", que incluem o teste de atualização.
source "$(dirname "$0")/comum.sh"
if curta; then echo "::notice::Rodada curta: não prova tudo, então não publica."; exit 0; fi
NOME="$(sed -n 's/^nome=//p' versao.properties)"
ETIQUETA="v$NOME"
REPO="${GITHUB_REPOSITORY:-victorchavespc/bornal}"
if gh release view "$ETIQUETA" --repo "$REPO" >/dev/null 2>&1; then
  echo "::notice::A versão $NOME já foi publicada. Para publicar outra, mude versao.properties."
  exit 0
fi
# Prova de que os três emuladores foram até o fim neste mesmo commit, com os testes de atualização.
provas="$(mktemp -d)"
for android in antigo meio recente; do
  numero="$(gh api "repos/$REPO/actions/runs/$GITHUB_RUN_ID/artifacts?per_page=100" --jq "[.artifacts[]|select(.name==\"emulador-$android\" and (.expired|not))]|max_by(.id).id // empty")"
  [ -n "$numero" ] || falha "Não achei o registro do emulador $android: não publico."
  gh api "repos/$REPO/actions/artifacts/$numero/zip" >"$provas/$android.zip"
  [ "$(unzip -p "$provas/$android.zip" aprovado.txt 2>/dev/null || true)" = "$GITHUB_SHA" ] || falha "O emulador $android não terminou os testes de atualização neste commit: não publico."
done
echo "Testes de atualização conferidos nos três emuladores."
if [ -z "${ASSINATURA:-}" ]; then
  echo "::warning::Versão $NOME pronta, mas não publicada: falta o segredo ASSINATURA."
  exit 0
fi

temp="$(mktemp -d)"; chmod 700 "$temp"
trap 'rm -rf "$temp"' EXIT
scripts/ci/assinatura.sh "$temp"
scripts/ambiente.sh
SDK="$(sed -n 's/^sdk.dir=//p' local.properties)"

# O número sempre cresce: o da última versão publicada mais um. O 1 saiu na 0.1.0, entregue direto, sem Release.
CODIGO=2
if gh release download --repo "$REPO" --pattern versao.json --dir "$temp/anterior" 2>/dev/null; then
  read -r CODIGO ANTERIOR < <(python3 -c 'import json,sys;v=json.load(open(sys.argv[1]));print(v["versionCode"]+1,v["versionName"])' "$temp/anterior/versao.json")
  # Rodada atrasada, de uma versão mais velha, não sai por cima da que já está nos celulares.
  if [ "$(printf '%s\n' "$NOME" "$ANTERIOR" | sort -V | tail -1)" != "$NOME" ]; then
    echo "::notice::A versão $ANTERIOR já saiu e é mais nova que a $NOME: não publico."
    exit 0
  fi
elif [ "$(gh api "repos/$REPO/releases?per_page=100" --jq '[.[]|select(.tag_name|test("^v[0-9]"))]|length')" != 0 ]; then
  falha "Há versão publicada, mas não consegui ler o número dela. Publicar assim poderia quebrar a atualização."
fi

aviso "Versão $NOME, número $CODIGO"
BORNAL_CHAVE="$temp/bornal.p12" BORNAL_SENHA="$(cat "$temp/senha")" ./gradlew --no-daemon --no-configuration-cache :app:assembleRelease -Pbornal.versionCode="$CODIGO"
APK="$temp/bornal-$NOME.apk"
cp app/build/outputs/apk/release/app-release.apk "$APK"

aviso "Conferindo o APK"
"$SDK/build-tools/37.0.0/apksigner" verify --print-certs "$APK" | tee "$temp/certificado"
grep -qi "SHA-256 digest: $(cat gradle/certificado-sha256.txt)" "$temp/certificado" || falha "O APK não foi assinado com a chave definitiva"
"$SDK/build-tools/37.0.0/aapt2" dump badging "$APK" | grep "^package: name='io.github.victorchavespc.bornal' versionCode='$CODIGO' versionName='$NOME'" || falha "Pacote ou versão errados no APK"
if unzip -p "$APK" 'classes*.dex' | grep -aqiE 'onnxruntime/telemetry|TelemetryInitializer|firebase/analytics'; then falha "O APK leva coleta de dados de terceiros"; fi
if unzip -l "$APK" | grep -q 'lib/x86'; then falha "O APK final não pode levar código só de emulador"; fi

python3 - "$APK" "$CODIGO" "$NOME" "$REPO" >"$temp/versao.json" <<'PY'
import hashlib, json, os, sys
apk, codigo, nome, repo = sys.argv[1:]
novidades = [l.strip() for l in open('novidades.txt', encoding='utf-8') if l.strip()]
print(json.dumps({
    'pacote': 'io.github.victorchavespc.bornal', 'versionCode': int(codigo), 'versionName': nome, 'minSdk': 29,
    'url': f'https://github.com/{repo}/releases/download/v{nome}/{os.path.basename(apk)}',
    'tamanho': os.path.getsize(apk), 'sha256': hashlib.file_digest(open(apk, 'rb'), 'sha256').hexdigest(),
    'novidades': novidades,
}, ensure_ascii=False, indent=2))
PY
cat "$temp/versao.json"
{ case "$NOME" in 0.*) printf '**Versão beta:** o Bornal ainda está sendo construído e pode falhar.\n\n' ;; esac; sed 's/^/- /' novidades.txt; printf '\nSHA-256: `%s`\n' "$(sha256sum "$APK" | cut -c1-64)"; } >"$temp/notas.md"
gh release create "$ETIQUETA" "$APK" "$temp/versao.json" --repo "$REPO" --target "${GITHUB_SHA:-main}" --title "Bornal $NOME$(case "$NOME" in 0.*) echo " (beta)" ;; esac)" --notes-file "$temp/notas.md" --latest
echo "::notice::Versão $NOME publicada."
