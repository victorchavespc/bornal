#!/usr/bin/env bash
# DIAGNÓSTICO TEMPORÁRIO, incluído por emulador.sh: o mesmo mapa-múndi em cada placa de vídeo falsa e nas duas versões da biblioteca de mapas.
aviso "Compilando as duas versões"
APKS="$(mktemp -d)"
for versao in opengl vulkan; do
  ./gradlew :app:assembleEmulador :aparelho:assembleEmulador -Pbornal.versionCode=1001 -Pbornal.mapa=$versao -q
  cp app/build/outputs/apk/emulador/app-emulador.apk "$APKS/$versao.apk"
done
cp aparelho/build/outputs/apk/emulador/aparelho-emulador.apk "$APKS/testes.apk"
./gradlew --stop >/dev/null
wait "$instalacao" || { tail -20 "$SAIDA/sdkmanager.txt"; falha "O emulador não foi instalado"; }
[ -w /dev/kvm ] || sudo chmod 666 /dev/kvm
mkdir -p "$SAIDA/telas"
for placa in swangle_indirect swiftshader_indirect lavapipe; do
  aviso "Placa $placa"
  echo no | avdmanager create avd -n bornal -k "$IMAGEM" -d pixel_7_pro --force >/dev/null
  emulator -avd bornal -no-window -no-audio -no-boot-anim -no-snapshot -no-metrics -gpu "$placa" -memory 4096 -cores 4 >"$SAIDA/emulador-$placa.txt" 2>&1 &
  EMULADOR=$!
  ligou=nao
  for _ in $(seq 120); do
    kill -0 "$EMULADOR" 2>/dev/null || break
    [ "$(PRAZO=10 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && { ligou=sim; break; }
    sleep 2
  done
  grep -hE 'mode_selected|Graphics Adapter|Invalid|not supported|Unknown' "$SAIDA/emulador-$placa.txt" | sort -u | head -8 || true
  if [ "$ligou" = sim ]; then
    sleep 25; adb root >/dev/null 2>&1 || true; sleep 4; adb wait-for-device || true
    adb shell input keyevent KEYCODE_WAKEUP || true; adb shell wm dismiss-keyguard || true
    for versao in opengl vulkan; do
      adb uninstall $PACOTE >/dev/null 2>&1 || true
      adb install -r -t "$APKS/testes.apk" >/dev/null || echo "não instalou os testes"
      adb install -r -t "$APKS/$versao.apk" >/dev/null || echo "não instalou o app"
      adb shell rm -rf $PASTA || true
      usar() { PRAZO=300 adb shell am instrument -w -e class "$PACOTE.aparelho.$1" "$PACOTE.aparelho/androidx.test.runner.AndroidJUnitRunner" 2>&1 | grep -E '^OK|Exception|Failure|crash' | head -3 | cut -c1-600 | tr '\n' ' '; }
      echo "   abertura: $(usar SemPermissao)"
      adb shell am force-stop $PACOTE || true
      if [ "$API" -ge 30 ]; then adb shell appops set --uid $PACOTE MANAGE_EXTERNAL_STORAGE allow || true; else adb shell pm grant $PACOTE android.permission.WRITE_EXTERNAL_STORAGE || true; fi
      adb shell appops set $PACOTE REQUEST_INSTALL_PACKAGES allow || true
      adb logcat -c || true
      echo "-- $placa $versao: $(usar AbreMapa)"
      adb logcat -d >"$SAIDA/logcat-$placa-$versao.txt" 2>/dev/null || true
      grep -hE 'GPU Identifier|bad_alloc' "$SAIDA/logcat-$placa-$versao.txt" | cut -c32-200 | sort | uniq -c | head -5 || true
      for foto in 80-mundo falhou-mundo falhou-mapa; do adb pull "/sdcard/Android/data/$PACOTE.aparelho/files/$foto.png" "$SAIDA/telas/$placa-$versao-$foto.png" >/dev/null 2>&1 || true; done
      adb uninstall $PACOTE.aparelho >/dev/null 2>&1 || true
    done
  else echo "-- $placa: não ligou"; tail -5 "$SAIDA/emulador-$placa.txt"; fi
  PRAZO=20 adb emu kill >/dev/null 2>&1 || true; sleep 5; kill -9 "$EMULADOR" 2>/dev/null || true; sleep 3
done
exit 0
