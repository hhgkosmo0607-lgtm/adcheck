#!/bin/bash
# Briefly: Run/local/README.md 참고. run.mjs를 부르기만 한다 (맥에서 두 번 눌러 실행)
cd "$(dirname "$0")" || exit 1
node ./run.mjs dev --safe --open
read -n 1 -s -r -p "아무 키나 누르면 창을 닫습니다"
