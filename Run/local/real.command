#!/bin/bash
# Briefly: Run/local/README.md 참고. run.mjs를 부르기만 한다 (맥에서 두 번 눌러 실행)
# 실제 연결: 실제 DB·Supabase 로그인·실제 AI·인스타 공개 주소
cd "$(dirname "$0")" || exit 1
node ./run.mjs real --open
read -n 1 -s -r -p "아무 키나 누르면 창을 닫습니다"
