#!/usr/bin/env bash
# Usa o app no emulador, em modo avião, na versão final do R8. Uso: emulador.sh antigo|meio|recente
# Percorre as telas, confere a pasta única e testa a atualização por cima da versão anterior.
source "$(dirname "$0")/comum.sh"
case "$1" in
  antigo)  API=29;   IMAGEM="system-images;android-29;google_apis;x86_64" ;;
  meio)    API=35;   IMAGEM="system-images;android-35;google_apis;x86_64" ;;
  recente) API=37;   IMAGEM="system-images;android-37.2;google_apis;x86_64" ;;
  *) falha "Uso: emulador.sh antigo|meio|recente" ;;
esac
PACOTE=io.github.victorchavespc.bornal
PASTA=/storage/emulated/0/Bornal
scripts/ambiente.sh
SDK="$(sed -n 's/^sdk.dir=//p' local.properties)"
export ANDROID_HOME="$SDK" ANDROID_SDK_ROOT="$SDK"
PATH="$SDK/platform-tools:$SDK/emulator:$SDK/cmdline-tools/latest/bin:$PATH"
# O avdmanager segue XDG_CONFIG_HOME e o emulador não: sem isto, um cria onde o outro não procura.
export ANDROID_AVD_HOME="$HOME/.android/avd"
mkdir -p "$ANDROID_AVD_HOME"
# Todo comando no aparelho tem prazo: emulador travado vira erro com registro, não uma rodada parada.
adb() { timeout "${PRAZO:-180}" "$SDK/platform-tools/adb" "$@"; }
aviso() { printf '\n== %s (aos %s min)\n' "$*" "$((SECONDS / 60))"; }

aviso "Emulador (em paralelo com a compilação)"
( (yes || true) | sdkmanager "emulator" "$IMAGEM" >"$SAIDA/sdkmanager.txt" 2>&1 ) &
instalacao=$!

aviso "Versão nova e testes"
compilar() { # pasta do código, versionCode, destino
  ( cd "$1" && ./gradlew :app:assembleEmulador :aparelho:assembleEmulador -Pbornal.versionCode="$2" -q )
  mkdir -p "$3"
  cp "$1/app/build/outputs/apk/emulador/app-emulador.apk" "$3/app.apk"
  cp "$1/aparelho/build/outputs/apk/emulador/aparelho-emulador.apk" "$3/testes.apk"
}
APKS="$(mktemp -d)"
compilar "$RAIZ" 1001 "$APKS/nova"
./gradlew :nucleo:test --tests '*ArquivosDeProvaTest' -q
# A mesma, com o número 1: para ela, a versão publicada na internet é sempre novidade.
if quer_passo segundo_plano; then compilar "$RAIZ" 1 "$APKS/primeira"; fi

# A versão anterior é a última publicada. Se ela não entra neste Android, ou antes da primeira publicação, a própria versão atual com número menor.
ANTERIOR="$(git tag --list 'v[0-9]*' --sort=-v:refname | head -1)"
MINIMO="$([ -z "$ANTERIOR" ] || git show "$ANTERIOR:app/build.gradle.kts" | sed -n 's/.*minSdk = \([0-9]*\).*/\1/p')"
if ! quer_passo atualizar && ! quer_passo sozinho; then
  aviso "Rodada curta, só com: $SO"
elif [ -n "$ANTERIOR" ] && [ "$MINIMO" -le "$API" ]; then
  aviso "Versão anterior: $ANTERIOR"
  git worktree add -q --detach "$APKS/codigo-antigo" "$ANTERIOR"
  cp local.properties "$APKS/codigo-antigo/"
  compilar "$APKS/codigo-antigo" 1000 "$APKS/antiga"
else
  aviso "Nenhuma versão publicada entra neste Android${ANTERIOR:+ (a $ANTERIOR pede o API $MINIMO)}: a anterior é esta mesma, com número menor"
  compilar "$RAIZ" 1000 "$APKS/antiga"
fi
./gradlew --stop >/dev/null
wait "$instalacao" || { tail -20 "$SAIDA/sdkmanager.txt"; falha "O emulador não foi instalado"; }

echo no | avdmanager create avd -n bornal -k "$IMAGEM" -d pixel_7_pro --force >/dev/null
[ -w /dev/kvm ] || sudo chmod 666 /dev/kvm
EMULADOR=
encerrar() {
  local codigo=$?
  if ! PRAZO=10 adb get-state >/dev/null 2>&1; then tail -20 "$SAIDA/emulador.txt"; kill "$EMULADOR" 2>/dev/null || true; exit "$codigo"; fi
  adb logcat -d >"$SAIDA/logcat.txt" 2>/dev/null || true
  adb pull /sdcard/Android/data/$PACOTE.aparelho/files "$SAIDA/telas" >/dev/null 2>&1 || true
  adb emu kill >/dev/null 2>&1 || kill "$EMULADOR" 2>/dev/null || true
  exit "$codigo"
}
trap encerrar EXIT
# Logo depois de ligar, o Android derruba a conexão uma ou duas vezes. Só no preparo vale insistir.
insistir() { local vez; for vez in 1 2 3 4 5 6 7 8 9 10; do if "$@"; then return 0; fi; sleep 3; done; falha "O preparo do emulador falhou: $*"; }
ligar_o_android() {
  local inicio=$SECONDS escala
  aviso "Ligando o Android API $API"
  # A placa "swiftshader" do emulador não desenha nomes, pinos nem linhas tracejadas do mapa; esta desenha.
  emulator -avd bornal -no-window -no-audio -no-boot-anim -no-snapshot -no-metrics -gpu swangle_indirect -memory 4096 -cores 4 "${LIMPO[@]}" "${RADIO[@]}" >>"$SAIDA/emulador.txt" 2>&1 &
  EMULADOR=$!
  until PRAZO=10 adb get-state >/dev/null 2>&1; do
    kill -0 "$EMULADOR" 2>/dev/null || falha "O emulador fechou ao ligar"
    [ $((SECONDS - inicio)) -lt 600 ] || falha "O emulador não apareceu"
    sleep 2
  done
  timeout 420 bash -c 'until [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d "\r")" = 1 ]; do sleep 2; done' || falha "O Android não terminou de ligar"
  adb root >/dev/null 2>&1 || true; sleep 3
  insistir adb wait-for-device
  timeout 60 bash -c 'until adb shell ls /sdcard/Android >/dev/null 2>&1; do sleep 1; done'
  for escala in window_animation_scale transition_animation_scale animator_duration_scale; do insistir adb shell settings put global $escala 0; done
  insistir adb shell input keyevent KEYCODE_WAKEUP; insistir adb shell wm dismiss-keyguard
  [ "$(adb shell id -u | tr -d '\r')" = 0 ] || insistir adb root
  # "Ligou" ainda não quer dizer pronto: espera o usuário destravado e a tela inicial no ar.
  timeout 180 bash -c 'until adb shell dumpsys activity activities 2>/dev/null | grep -i "ResumedActivity" | grep -qi launcher; do sleep 2; done' || falha "A tela inicial do Android não apareceu"
  sleep 5
  aviso "Modo avião"
  adb shell cmd connectivity airplane-mode enable 2>/dev/null || { adb shell settings put global airplane_mode_on 1; adb shell am broadcast -a android.intent.action.AIRPLANE_MODE --ez state true >/dev/null; }
}
desligar_o_android() {
  local t
  adb emu kill >/dev/null 2>&1 || kill "$EMULADOR" 2>/dev/null || true
  for t in $(seq 1 60); do kill -0 "$EMULADOR" 2>/dev/null || return 0; sleep 1; done
  kill -9 "$EMULADOR" 2>/dev/null || true; sleep 2
}
tem_internet() { adb shell ping -c 1 -W 2 8.8.8.8 >/dev/null 2>&1; }
com_rede() { [ "$(adb shell ip -4 addr show wlan0 2>/dev/null | grep -c 'inet ')" -gt 0 ]; }
# Recém-ligado, o Android leva alguns segundos para desligar o Wi-Fi e a linha do celular. Só vale sem resposta duas vezes seguidas.
cortar_a_rede() {
  local vez
  for vez in $(seq 1 20); do
    adb shell svc wifi disable; adb shell svc data disable
    sleep 3
    if ! tem_internet; then sleep 2; if ! tem_internet; then return 0; fi; fi
  done
  falha "O emulador ainda tem internet"
}
# Sozinho, o Android procura redes aos 4, aos 24 e só aos 64 segundos. Aqui a procura é pedida a cada 10, e aos 30 vai o pedido de entrar na rede.
wifi_funciona() {
  local t
  adb shell svc wifi enable
  for t in $(seq 1 40); do
    if com_rede; then return 0; fi
    [ $((t % 5)) != 0 ] || adb shell cmd wifi start-scan >/dev/null 2>&1 || true
    [ "$t" != 15 ] || adb shell cmd wifi connect-network AndroidWifi open >/dev/null 2>&1 || true
    sleep 2
  done
  return 1
}
guardar_o_wifi() { # partida: sem isto, só sobra o registro da última
  { echo "== redes vistas"; adb shell cmd wifi list-scan-results; echo "== redes cadastradas"; adb shell cmd wifi list-networks; adb shell dumpsys wifi; } >"$SAIDA/wifi-$1.txt" 2>&1 || true
  adb logcat -d >"$SAIDA/logcat-partida-$1.txt" 2>/dev/null || true
}
# Uma vez, o emulador nasceu com um Wi-Fi que não enxergava rede nenhuma, e a rodada inteira se perdeu uma hora depois. Melhor saber já, e ligar outro.
# Em outras duas, as três partidas deram no mesmo: usavam os mesmos dados, e o defeito da primeira passava para as seguintes.
# Da segunda em diante, o Android começa do zero. Na terceira, vai também o rádio antigo, de dentro do emulador.
LIMPO=(); RADIO=()
for partida in 1 2 3; do
  ligar_o_android
  cortar_a_rede
  if wifi_funciona; then cortar_a_rede; break; fi
  guardar_o_wifi "$partida"
  [ "$partida" -lt 3 ] || falha "O Wi-Fi do emulador não funcionou em três partidas"
  echo "O Wi-Fi do emulador não achou rede (partida $partida). Ligando de novo, do zero."
  desligar_o_android
  LIMPO=(-wipe-data)
  [ "$partida" -lt 2 ] || RADIO=(-feature -WiFiPacketStream)
done
# Com o tamanho padrão, o registro dos primeiros testes some antes do fim.
adb logcat -G 16M || true
adb logcat -c

# Um defeito não esconde os outros: anota, segue e reprova no fim.
FALHAS="$SAIDA/falhas.txt"; : >"$FALHAS"
anotar() { printf '::error::%s\n' "$*"; echo "$*" >>"$FALHAS"; }
passo() { quer_passo "$2" || return 0; aviso "$1"; ( "$2" ) || anotar "Parou no meio: $1"; }

instalar() { adb install -r -t "$1" >/dev/null || falha "Não instalou: $1"; }
versao() { adb shell dumpsys package $PACOTE | sed -n 's/.*versionCode=\([0-9]*\).*/\1/p' | head -1; }
liberar() {
  if [ "$API" -ge 30 ]; then adb shell appops set --uid $PACOTE MANAGE_EXTERNAL_STORAGE allow
  else adb shell pm grant $PACOTE android.permission.WRITE_EXTERNAL_STORAGE; fi
  adb shell appops set $PACOTE REQUEST_INSTALL_PACKAGES allow
}
sumir() { adb uninstall $PACOTE >/dev/null 2>&1 || true; }
RECADO=() # o que mais a prova precisa saber: -e nome valor
rodar() { PRAZO=600 adb shell am instrument -w "${RECADO[@]}" -e class "$PACOTE.aparelho.$1" "$PACOTE.aparelho/androidx.test.runner.AndroidJUnitRunner" || echo "Passou do prazo de 10 minutos."; }
deu_certo() { grep -q '^OK ([1-9][0-9]* tests\?)' <<<"$1"; }
provas() { # nomes das provas de uma classe
  awk -v classe="^class $1 " '$0 ~ classe { dentro = 1; next } dentro && /^}/ { exit } dentro && match($0, /@Test fun [A-Za-z0-9_]+/) { print substr($0, RSTART + 10, RLENGTH - 10) }' \
    aparelho/src/main/kotlin/io/github/victorchavespc/bornal/aparelho/Testes.kt
}
testar() { # classe; cada prova dela roda sozinha, com o próprio prazo
  local nomes nome
  quer_prova "$1" || return 0
  mapfile -t nomes < <(provas "$1")
  [ ${#nomes[@]} -gt 0 ] || { anotar "Nenhuma prova em $1"; return 0; }
  for nome in "${nomes[@]}"; do testar_uma "$1#$nome"; done
}
# "Process:" é queda do Kotlin; ">>> <<<" é queda do código nativo (mapa, livros), que não passa por ali.
# O sinal 35 não é queda: é o Android anotando um descuido do navegador de 2019 do Android 10 ao gerar o PDF, e o app segue aberto.
travou() {
  adb logcat -d -b crash | awk -v p="$PACOTE" '
    index($0, "Process: " p) && substr($0, index($0, "Process: " p) + length("Process: " p), 1) !~ /[.A-Za-z0-9_]/ { achou = 1 }
    index($0, ">>> " p " <<<") { nativa = 1; next }
    nativa && / signal [0-9]+ / { if ($0 !~ / signal 35 \(<debuggerd signal>\)/) achou = 1; nativa = 0 }
    END { exit !(achou || nativa) }'
}
testar_uma() { # Classe#prova
  local texto
  texto="$(rodar "$1")"
  if deu_certo "$texto"; then echo "passou: $1 (aos $((SECONDS / 60)) min)"; else echo "$texto" | head -40; anotar "Falhou no aparelho: $1"; fi
  if travou; then adb logcat -d -b crash | tail -40; adb logcat -c -b crash; anotar "O app travou durante $1"; fi
}
conferir_pasta() { # apk que deve estar guardado nela
  local item
  for item in biblioteca mapas rotas ia exportados pessoal .nomedia LEIA-ME.txt indice.json Instalar-Bornal.apk; do
    adb shell "[ -e $PASTA/$item ]" || falha "Falta $item na pasta Bornal"
  done
  [ "$(adb shell sha256sum $PASTA/Instalar-Bornal.apk | cut -c1-64)" = "$(sha256sum "$1" | cut -c1-64)" ] || falha "Instalar-Bornal.apk não é a versão atual"
  echo "passou: pasta única completa"
}

telas() {
  instalar "$APKS/nova/testes.apk"
  instalar "$APKS/nova/app.apk"
  # Com o perfil embutido, o Android compila o app já na instalação, em vez de esperar uma noite na tomada.
  compilado="$(adb shell dumpsys package $PACOTE | tr -d '\r' | grep -o 'status=[a-z-]*\] \[reason=[a-z-]*' | head -1)"
  echo "compilação na instalação: ${compilado:-não sei}"
  [[ "$compilado" == status=speed-profile* ]] || echo "::warning::O Android API $API não usou o perfil embutido"
  testar SemPermissao
  adb shell am force-stop $PACOTE
  # O próprio Android cria uns .nomedia vazios ao preparar a memória. Se a marca vier antes, parecem coisa do Bornal.
  adb shell "for i in \$(seq 30); do [ -e /storage/emulated/0/Android/data/.nomedia ] && [ -e /storage/emulated/0/Pictures/.thumbnails/.nomedia ] && break; sleep 1; done"
  adb shell touch /data/local/tmp/marca; sleep 1
  liberar
  testar PercorreTelas
  testar KitSemInternet
  testar PoeWidget
  testar DispensaAviso
  # As outras provas correm sem animação, para não perder tempo; esta é sobre ela.
  adb shell settings put global animator_duration_scale 1
  testar AbreAssunto
  adb shell settings put global animator_duration_scale 0
  testar Imprime
  # Na rodada curta, as provas pedidas podem não ter aberto o app ainda: sem app aberto, não há pasta.
  if curta && ! adb shell "[ -e $PASTA ]"; then echo "Rodada curta: nenhuma prova abriu o app até aqui, e a pasta não foi conferida."; else conferir_pasta "$APKS/nova/app.apk"; fi
  # Tablet de 11 polegadas: 1280 por 800 dp.
  adb shell wm size 2560x1600; adb shell wm density 320; sleep 3
  testar EmTablet
  adb shell wm size reset; adb shell wm density reset; sleep 3
}

biblioteca() {
  adb shell mkdir -p $PASTA/biblioteca/documentos $PASTA/biblioteca/codigo
  adb push nucleo/build/prova/prova.zim $PASTA/biblioteca/prova.zim >/dev/null
  adb push nucleo/build/prova/wiki.zim $PASTA/biblioteca/wiki.zim >/dev/null
  adb push nucleo/build/prova/manual.pdf $PASTA/biblioteca/documentos/manual.pdf >/dev/null
  adb push nucleo/build/prova/projeto.zip $PASTA/biblioteca/codigo/projeto.zip >/dev/null
  testar LeBiblioteca
  testar LivroNoLeitorDeTela
  testar VoltaNoLivro
}

# O próprio Android faz um cartão de memória de mentira, de 512 MB, para quem testa apps.
cartao() {
  local disco volume nome pasta
  adb shell am force-stop $PACOTE
  adb shell sm set-virtual-disk true
  um_disco() { disco="$(adb shell sm list-disks | tr -d '\r' | head -1)"; [ -n "$disco" ]; }
  um_volume() { read -r volume _ nome < <(adb shell sm list-volumes public | tr -d '\r' | grep ' mounted ') && [ -n "$nome" ]; }
  ate() { local t; for t in $(seq 1 45); do if "$@"; then return 0; fi; sleep 2; done; adb shell sm list-volumes; falha "O cartão de prova não apareceu: $1"; }
  ate um_disco
  adb shell sm partition "$disco" public
  ate um_volume
  pasta="/storage/$nome/Bornal"; [ "$API" -ge 30 ] || pasta="/storage/$nome/Android/data/$PACOTE/files/Bornal"
  echo "cartão de prova: $volume em /storage/$nome"
  RECADO=(-e volume "$volume" -e pasta "$pasta")
  testar UsaCartao
  RECADO=()
  ! adb shell "[ -e $pasta/pessoal ]" || falha "Dado pessoal no cartão"
  adb shell am force-stop $PACOTE
  adb shell sm unmount "$volume" || true
  adb shell sm set-virtual-disk false
  [ -z "$(adb shell "find $PASTA -name '*.parcial'")" ] || falha "A mudança de lugar deixou pedaço para trás"
}

mapas() {
  local lista endereco caminho
  adb shell am force-stop $PACOTE
  testar AbreMapa
  lista="$(mktemp)"
  if ! curl -fsSL --retry 3 -o "$lista" https://github.com/victorchavespc/bornal/releases/download/mapas/mapas.json; then
    echo "::warning::Ainda não há pacotes de mapa publicados: busca, soro e caminho não foram testados no aparelho"; return
  fi
  # Os mesmos arquivos que o app baixaria, nos mesmos lugares da pasta.
  python3 - "$lista" <<'PY' >"$lista.txt"
import json, sys
tudo = json.load(open(sys.argv[1], encoding="utf-8"))
bahia = next(e for e in tudo["estados"] if e["sigla"] == "BA")
for p in tudo["pacotes"]:
    if p["id"] in bahia["pacotes"] and p["parte"] in ("base", "rotas"):
        print(p["url"], p["caminho"])
PY
  [ -s "$lista.txt" ] || falha "A lista de mapas veio sem os pacotes da Bahia"
  while read -r endereco caminho; do
    curl -fsSL --retry 5 -o "$lista.pacote" "$endereco" || falha "Não baixou $endereco"
    adb push "$lista.pacote" "$PASTA/$caminho" </dev/null >/dev/null
  done <"$lista.txt"
  adb shell settings put secure location_mode 3
  adb emu geo fix -40.3070 -12.5276 >/dev/null
  adb shell am force-stop $PACOTE
  testar UsaMapa
  adb logcat -d -v raw -s Medida:I | tr -d '\r' | grep -E '^(navegando|de volta)' | tail -3 | sed 's/^/medida /' || true
}

# Para olhar, não para reprovar: só quando pedida pelo nome.
camera_lenta() {
  adb shell am force-stop $PACOTE
  adb shell settings put global animator_duration_scale 10
  testar FilmaPassagens
  adb shell settings put global animator_duration_scale 0
}

inteligencia() {
  # Modelo minúsculo e livre (Apache 2.0), só para provar o motor: os de verdade não cabem no emulador.
  local modelo soma
  modelo="$(mktemp)"; soma=ccdc5c85735743f081b7d44ca309cab569f76c0f2f0e8e163449a63721969c37
  curl -fsSL --retry 5 -o "$modelo" https://huggingface.co/litert-community/SmolLM2-135M-Instruct/resolve/f7e76881373410af03873a1d92e939495ba98f7b/SmolLM2_135M_Instruct.litertlm || falha "Não baixou o modelo de prova"
  echo "$soma  $modelo" | sha256sum -c --quiet || falha "O modelo de prova não confere"
  adb shell am force-stop $PACOTE
  adb push "$modelo" "$PASTA/ia/prova.litertlm" >/dev/null
  testar UsaIa
}

farol() {
  adb shell svc wifi enable
  timeout 120 bash -c 'until adb shell ip -4 addr show wlan0 2>/dev/null | grep -q inet; do sleep 2; done' || falha "O Wi-Fi do emulador não ligou"
  testar LigaFarol
  adb shell input keyevent KEYCODE_SLEEP; sleep 20
  adb forward tcp:18080 tcp:8080 >/dev/null
  adb shell "echo segredo > $PASTA/pessoal/segredo.txt"
  FAROL=http://127.0.0.1:18080
  visitar() { curl -sS --max-time 60 --path-as-is "$@"; }
  visitar -f "$FAROL/" >"$SAIDA/farol.html" || falha "O Farol não respondeu com a tela apagada"
  grep -q "Primeiros socorros" "$SAIDA/farol.html" || falha "A página do Farol veio sem os guias"
  livro="$(sed -n "s|.*\(/livro/[0-9a-f]*/\)'><span><b>Livro de prova<.*|\1|p" "$SAIDA/farol.html")"
  [ -n "$livro" ] || falha "O livro não aparece no Farol"
  visitar -fL "$FAROL$livro" | grep "Ferva a água" >/dev/null || falha "O livro não abre pelo Farol"
  soma="$(sha256sum "$APKS/nova/app.apk" | cut -c1-64)"
  [ "$(visitar -f "$FAROL/Bornal.apk" | sha256sum | cut -c1-64)" = "$soma" ] || falha "O instalador do Farol não confere"
  [ "$( (visitar -f -r 0-999999 "$FAROL/Bornal.apk"; visitar -f -r 1000000- "$FAROL/Bornal.apk") | sha256sum | cut -c1-64)" = "$soma" ] || falha "A retomada do Farol não confere"
  for ruim in /pacote/pessoal/segredo.txt /pacote/../pessoal/segredo.txt /pacote/biblioteca/..%2F..%2Fpessoal%2Fsegredo.txt /pacote/indice.json /../../data/system/packages.xml; do
    [ "$(visitar -o /dev/null -w '%{http_code}' "$FAROL$ruim")" -ge 400 ] || falha "O Farol entregou $ruim"
  done
  [ "$(visitar -o /dev/null -w '%{http_code}' -d 'quem=Ana&texto=Recado de prova' "$FAROL/mural")" = 303 ] || falha "O mural não aceitou o recado"
  adb shell rm "$PASTA/pessoal/segredo.txt"
  echo "passou: páginas, livro, instalador com retomada, caminhos maliciosos e mural"
  adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard
  testar UsaFarol
  if visitar -f --max-time 5 "$FAROL/" >/dev/null 2>&1; then falha "O Farol continuou no ar depois de desligado"; fi
}

conversa() {
  adb shell am force-stop $PACOTE
  testar UsaConversa
}

preparo() {
  adb shell am force-stop $PACOTE
  testar UsaPreparo
  testar UsaCofre
  adb shell "rm -f /sdcard/Download/Bornal-cofre-*"
}

arquivos() {
  local soltos
  soltos="$(adb shell "find /storage/emulated/0 -type f -newer /data/local/tmp/marca" | grep -v "^$PASTA/\|/Android/data/$PACOTE.aparelho/" || true)"
  [ -z "$soltos" ] || falha "Arquivo fora da pasta Bornal: $soltos"
  [ -z "$(adb shell ls $PASTA/exportados)" ] || falha "O teste de velocidade deixou arquivo para trás"
  # Três partidas do zero. A primeira logo depois de fechar o app pode medir a tela inicial do Android, e essa não conta.
  for vez in 1 2 3; do
    adb shell am force-stop $PACOTE; sleep 3
    adb shell am start -W -n $PACOTE/.MainActivity | tee -a "$SAIDA/abertura.txt" | tr -d '\r' | awk -v p="$PACOTE/" '/^Activity:/ { certa = index($2, p) == 1 } /^TotalTime:/ { print (certa ? "Abriu em " $2 " ms" : "Medida perdida: era outro app") }'
  done
  # O passo seguinte desinstala: espera o app acabar de abrir e o fecha, senão ele some no meio da partida.
  timeout 60 bash -c "until adb shell dumpsys window | grep mCurrentFocus | grep -q '$PACOTE/'; do sleep 1; done" || falha "O app não abriu"
  sleep 3; adb shell am force-stop $PACOTE
}

# Do Android 14 em diante, o download pedido pela pessoa vence até o sono profundo, que corta a rede dos outros apps. Antes dele, o app não promete isso.
sono_profundo() { [ "$API" -ge 34 ]; }
acordar() {
  if sono_profundo; then adb shell dumpsys deviceidle enable >/dev/null; adb shell dumpsys deviceidle unforce >/dev/null; adb shell dumpsys battery reset; fi
  adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard
}
apagada() { if adb shell dumpsys power | grep 'mWakefulness=Awake' >/dev/null; then falha "$1"; fi; }
# Se a versão publicada não serve neste Android, o certo é recusá-la sem baixar.
recebidas() { adb logcat -d -s BornalAtualiza | grep -c "$([ -n "$MINIMO" ] && [ "$MINIMO" -gt "$API" ] && echo "A versão nova precisa de um Android mais recente" || echo "Assinatura ou versão não confere")" || true; }
chegou() { adb shell "ls $PASTA/$1" >/dev/null 2>&1; }
adormecer() { if sono_profundo; then adb shell dumpsys battery unplug; adb shell dumpsys deviceidle force-idle deep; fi; }
# No sono profundo o Android procura redes uma vez só, e às vezes o Wi-Fi do emulador ainda não está no ar.
# Da segunda tentativa em diante, sai do sono só até achar a rede, com a tela sempre apagada, e volta a dormir na hora.
# Para sair é preciso "disable": com a tela apagada e sem carregador, "unforce" retira a ordem, mas o aparelho continua dormindo.
religar_a_rede() {
  local vez t
  for vez in 1 2 3 4 5 6; do
    [ "$vez" = 1 ] || ! sono_profundo || adb shell dumpsys deviceidle disable >/dev/null
    adb shell svc wifi enable
    for t in $(seq 1 15); do
      if com_rede; then ! sono_profundo || { adb shell dumpsys deviceidle enable >/dev/null; adb shell dumpsys deviceidle force-idle deep; }; echo "a rede voltou na tentativa $vez"; return; fi
      [ "$vez" = 1 ] || [ $((t % 4)) != 2 ] || adb shell cmd wifi start-scan >/dev/null 2>&1 || true
      sleep 2
    done
    adb shell svc wifi disable; sleep 3
  done
  falha "O emulador não voltou à internet: o teste não chegou a começar"
}
esperar_no_escuro() { # condição
  local inicio=$SECONDS
  until "$@"; do
    [ $((SECONDS - inicio)) -lt 420 ] || { adb logcat -d -s BornalAtualiza BornalBaixa | tail -30; adb shell ls -lR $PASTA/mapas $PASTA/rotas; adb shell ip -4 addr show wlan0; adb shell dumpsys jobscheduler $PACOTE | grep -A25 'JOB #' | head -80; falha "O download não terminou com a tela apagada em 7 minutos"; }
    sleep 3
  done
  apagada "A tela acendeu no meio do teste"
  echo "chegou em $((SECONDS - inicio)) segundos"
}
mapa_e_versao() { chegou "mapas/ruas-es-*.pmtiles" && chegou rotas/W45_S25.rd5 && [ "$(recebidas)" -gt 0 ]; }

# O caso de quem pede o download e guarda o celular no bolso: app fora dos recentes e tela apagada.
segundo_plano() {
  local parte
  sumir; adb shell rm -rf $PASTA
  instalar "$APKS/primeira/app.apk"
  instalar "$APKS/nova/testes.apk"
  liberar
  adb logcat -c

  # Primeiro, com a rede caindo no meio e voltando só depois de tudo apagado.
  testar PedeDownloadEFecha
  apagada "A tela não apagou"
  if chegou "rotas/*.rd5" || [ "$(recebidas)" -gt 0 ]; then falha "O download acabou antes de a rede cair: assim o teste não prova nada"; fi
  adormecer
  religar_a_rede
  # A chave deste app é a de teste: a versão publicada chega inteira e é recusada, como tem de ser.
  esperar_no_escuro mapa_e_versao
  echo "passou: com a rede caindo no meio, o mapa e a versão nova chegaram inteiros com o app fechado e a tela apagada"

  # Depois, fechando o app com o download andando.
  acordar
  testar FechaBaixando
  apagada "A tela não apagou"
  if chegou rotas/W55_S25.rd5; then falha "O download acabou antes de o app fechar: assim o teste não prova nada"; fi
  parte="$(adb shell du -s $PASTA/mapas | cut -f1)"
  adormecer
  esperar_no_escuro chegou rotas/W55_S25.rd5
  chegou "mapas/ruas-mg-*.pmtiles" || falha "As ruas de Minas não chegaram"
  echo "passou: fechado com $((parte / 1024)) MB na pasta de mapas, o download seguiu até o fim, com $(($(adb shell du -s $PASTA/mapas | cut -f1) / 1024)) MB"
}

# O pacote de voz vem da Release de verdade, com o endereço e a soma que este app traz.
voz_gravada() {
  acordar; sumir; adb shell rm -rf $PASTA
  instalar "$APKS/nova/app.apk"; instalar "$APKS/nova/testes.apk"; liberar
  adb shell dumpsys deviceidle disable >/dev/null; adb shell svc wifi enable
  testar BaixaVoz
}

# O mesmo com o ditado: prova o motor de fala no Android, com o app já encolhido pelo R8.
ditado() {
  acordar; sumir; adb shell rm -rf $PASTA
  instalar "$APKS/nova/app.apk"; instalar "$APKS/nova/testes.apk"; liberar
  adb shell dumpsys deviceidle disable >/dev/null; adb shell svc wifi enable
  testar BaixaDitado
}

# O reconhecedor de plantas, com uma foto de verdade na galeria. A resposta tem de vir com o aviso de veneno.
plantas() {
  # O Android 10 abre a escolha de fotos nos downloads; os novos mostram a galeria inteira.
  local foto=/storage/emulated/0/Pictures/mamona.jpg
  [ "$API" -ge 30 ] || foto=/storage/emulated/0/Download/mamona.jpg
  acordar; sumir; adb shell rm -rf $PASTA
  instalar "$APKS/nova/app.apk"; instalar "$APKS/nova/testes.apk"; liberar
  adb shell dumpsys deviceidle disable >/dev/null; adb shell svc wifi enable
  curl -fsSL --retry 5 --retry-all-errors -o "$APKS/mamona.jpg" "$(awk -F'\t' '/Ricinus communis/ { print $3; exit }' scripts/plantas/fotos.tsv)"
  adb shell mkdir -p "${foto%/*}"; adb push "$APKS/mamona.jpg" "$foto" >/dev/null
  if [ "$API" -ge 30 ]; then adb shell content call --uri content://media --method scan_file --arg "$foto" >/dev/null
  else adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file://$foto" >/dev/null; fi
  sleep 3
  adb shell content query --uri content://media/external/images/media --projection _display_name | grep -q mamona || falha "A galeria não viu a foto de prova"
  testar BaixaPlantas
  # A foto é do teste, não do app: se fica, o Android faz a miniatura dela mais tarde e parece coisa do Bornal.
  adb shell "rm -f $foto; content delete --uri content://media/external/images/media --where \"_display_name='mamona.jpg'\""
  sleep 2
  ! adb shell content query --uri content://media/external/images/media --projection _display_name | grep -q mamona || falha "A foto de prova ficou na galeria"
}

# Vem primeiro: sem arquivos na pasta nem versão instalada, só o download pode ter trazido o que aparecer nela.
passo "Download com o app fechado e a tela apagada" segundo_plano
passo "Voz gravada, baixada da internet" voz_gravada
passo "Ditado, baixado da internet" ditado
passo "Planta por foto, com o reconhecedor baixado da internet" plantas
# Mesmo se falhou: os passos seguintes começam de um aparelho aceso, sem internet e sem o Bornal.
acordar; adb shell svc wifi disable
sumir; adb shell rm -rf $PASTA
passo "1. Primeira abertura e todas as telas" telas
passo "Biblioteca" biblioteca
passo "Cartão de memória" cartao
passo "Mapa e caminhos" mapas
if curta; then passo "Passagens em câmera lenta" camera_lenta; fi
passo "IA sem internet" inteligencia
passo "Farol, visitado de fora com a tela apagada" farol
passo "Conversa com outra pessoa" conversa
adb forward --remove-all; adb shell svc wifi disable; adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard
passo "Pane, ensaio, guardião e cofre" preparo
passo "Nada fora da pasta" arquivos

# Aqui nada da versão nova está em prova: o robô e o app são os da versão já publicada, que não dá mais para corrigir.
# O robô da 0.1.2 às vezes toca em "Guardar senha" antes de o botão acender. Se ele tropeça, a preparação recomeça do zero.
criar_dados_na_antiga() {
  local vez texto pronta=
  for vez in 1 2 3; do
    sumir; adb shell rm -rf $PASTA
    instalar "$APKS/antiga/testes.apk"
    instalar "$APKS/antiga/app.apk"
    liberar
    quer_prova CriaDados || { pronta=sim; break; }
    texto="$(rodar CriaDados)"
    if deu_certo "$texto"; then echo "passou: CriaDados na versão anterior (vez $vez, aos $((SECONDS / 60)) min)"; pronta=sim; break; fi
    echo "$texto" | head -20; echo "A preparação na versão anterior não chegou ao fim (vez $vez)."
  done
  [ -n "$pronta" ] || anotar "Falhou no aparelho: CriaDados na versão anterior, três vezes"
  adb shell "echo teste > $PASTA/mapas/arquivo-da-pessoa.txt"
  adb shell am force-stop $PACOTE
  por_restos
  instalar "$APKS/nova/testes.apk"
}
# O que uma versão antiga deixaria para trás: um download largado há meses e duas versões do mesmo pacote.
por_restos() {
  local indice
  indice="$(mktemp)"
  adb shell "echo parte > $PASTA/mapas/largado.pmtiles.parcial; touch -t 202601020304 $PASTA/mapas/largado.pmtiles.parcial; printf velha > $PASTA/ia/prova-velha.bin; printf nova > $PASTA/ia/prova-nova.bin"
  adb pull "$PASTA/indice.json" "$indice" >/dev/null
  python3 - "$indice" <<'PY'
import hashlib, json, sys
indice = json.load(open(sys.argv[1], encoding="utf-8"))
for versao, nome, texto in (("1", "prova-velha", b"velha"), ("2", "prova-nova", b"nova")):
    indice["itens"].append({"caminho": f"ia/{nome}.bin", "tipo": "IA", "versao": versao, "nome": nome, "tamanho": len(texto), "sha256": hashlib.sha256(texto).hexdigest(), "pacote": "prova/limpeza"})
json.dump(indice, open(sys.argv[1], "w", encoding="utf-8"))
PY
  adb push "$indice" "$PASTA/indice.json" >/dev/null
  for resto in mapas/largado.pmtiles.parcial ia/prova-velha.bin ia/prova-nova.bin; do chegou $resto || falha "Não deu para pôr $resto na pasta: a limpeza não seria provada"; done
}
conferir_depois() {
  testar ConfereDados
  conferir_pasta "$APKS/nova/app.apk"
  adb shell "[ -s $PASTA/mapas/arquivo-da-pessoa.txt ] && [ -s $PASTA/pessoal/copia-pessoal.bornal ]" || falha "A atualização mexeu nos arquivos da pasta"
  if quer_prova ConfereDados; then
    for resto in mapas/largado.pmtiles.parcial ia/prova-velha.bin; do if chegou $resto; then falha "A versão nova não limpou $resto"; fi; done
    chegou ia/prova-nova.bin || falha "A limpeza levou o que está em uso"
    echo "passou: a versão nova limpou o que a antiga deixou e guardou o que é da pessoa"
  fi
}

# As duas versões na mesma máquina, com a mesma pasta: três partidas do zero e o mesmo passeio, com as animações ligadas.
medir() { # nome
  local vez
  for vez in 1 2 3; do
    adb shell am force-stop $PACOTE; sleep 2
    adb shell am start -W -n $PACOTE/.MainActivity | tr -d '\r' | awk -v p="$PACOTE/" -v n="$1" '/^Activity:/ { certa = index($2, p) == 1 } /^TotalTime:/ && certa { print "medida " n ": abriu em " $2 " ms" }'
  done
  adb shell settings put global animator_duration_scale 1
  testar Passeia
  adb logcat -d -v raw -s Medida:I | tr -d '\r' | grep -v '^-' | tail -3 | sed "s/^/medida $1 por tela: /" || true
  adb shell settings put global animator_duration_scale 0
  adb shell dumpsys gfxinfo $PACOTE | tr -d '\r' >"$SAIDA/quadros-$1.txt"
  sed -n "/^Total frames/,/^HISTOGRAM/{/^HISTOGRAM/!s/^/medida $1: /p}" "$SAIDA/quadros-$1.txt" | head -20
}

atualizar() {
  criar_dados_na_antiga
  medir antiga
  instalar "$APKS/nova/app.apk"
  [ "$(versao)" = 1001 ] || falha "A versão nova não entrou"
  conferir_depois
  medir nova
}

restaurar() {
  sumir
  instalar "$APKS/nova/app.apk"
  liberar
  testar RestauraDados
}

sozinho() {
  criar_dados_na_antiga
  # Coloca a versão nova onde o app guarda o que baixou: aqui não há internet.
  DADOS=/data/data/$PACOTE/cache
  DONO="$(adb shell stat -c %u /data/data/$PACOTE | tr -d '\r')"
  adb shell mkdir -p $DADOS/atualizacao
  adb push "$APKS/nova/app.apk" $DADOS/atualizacao/bornal-1001.apk >/dev/null
  adb shell "chown -R $DONO:$DONO $DADOS && restorecon -R $DADOS"
  if [ "$API" -ge 31 ]; then
    adb shell am start -W -n $PACOTE/.MainActivity >/dev/null
    sleep 5
    [ "$(versao)" = 1000 ] || falha "Atualizou com o app na tela"
    adb shell input keyevent KEYCODE_HOME
  else
    testar ConfirmaAtualizacao
  fi
  jeito="$([ "$API" -ge 31 ] && echo sozinho || echo "com um toque")"
  inicio=$SECONDS
  until [ "$(versao)" = 1001 ]; do
    [ $((SECONDS - inicio)) -lt 300 ] || { adb logcat -d -s BornalAtualiza; falha "O app não se atualizou sozinho em 5 minutos"; }
    sleep 3
  done
  echo "passou: atualizou $jeito em $((SECONDS - inicio)) segundos"
  sleep 5
  conferir_depois
}

passo "2. Atualização por cima da versão anterior" atualizar
passo "3. Desinstalar, instalar de novo e abrir os dados com a senha" restaurar
passo "4. O app se atualiza sozinho" sozinho
if [ -s "$FALHAS" ]; then aviso "Falhas no Android API $API"; cat "$FALHAS"; exit 1; fi
if curta; then aviso "Rodada curta: passou no Android API $API o que foi pedido, e nada mais foi testado"; exit 0; fi
# publicar.sh exige este arquivo: "não falhou" não basta, os testes de atualização têm de ter rodado até o fim.
git rev-parse HEAD >"$SAIDA/aprovado.txt"
aviso "Tudo passou no Android API $API"
