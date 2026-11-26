#!/bin/bash
# Briefly: 연결한 안드로이드 폰을 맥 서버에 잇고 폰 화면을 맥에 띄운다 (맥에서 두 번 눌러 실행)
# 먼저 서버를 켜 둔다 (npm start 또는 real.command). 화면 띄우기는 scrcpy (brew install scrcpy)
ADB="$(command -v adb || echo /opt/homebrew/share/android-commandlinetools/platform-tools/adb)"
if [ ! -x "$ADB" ]; then
  echo "adb를 찾지 못했어요. 안드로이드 도구를 설치해 주세요: brew install --cask android-platform-tools"
  read -n 1 -s -r -p "아무 키나 누르면 창을 닫습니다"; exit 1
fi
if ! command -v scrcpy >/dev/null; then
  echo "scrcpy가 없어서 먼저 설치합니다 (처음 한 번)."
  brew install scrcpy || { read -n 1 -s -r -p "설치 실패. 아무 키나 누르면 창을 닫습니다"; exit 1; }
fi
echo "폰을 기다리는 중... (USB로 연결하고, 폰에 'USB 디버깅 허용'이 뜨면 허용)"
"$ADB" wait-for-device
"$ADB" reverse tcp:8080 tcp:8080 >/dev/null && echo "✔ 폰 → 맥 서버(8080) 연결"
"$ADB" shell svc power stayon usb
echo "✔ 폰 화면을 띄웁니다. 끄려면 이 창에서 Ctrl+C 또는 화면 창을 닫으세요."
ADB="$ADB" scrcpy --stay-awake --no-audio --max-size 1600 --window-title "Briefly 앱"
