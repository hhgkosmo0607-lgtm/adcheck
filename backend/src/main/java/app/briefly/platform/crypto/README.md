# platform/crypto — 토큰 암호화

인스타 장기 토큰을 DB에 넣기 전에 암호화한다. DB가 통째로 새어 나가도 키 없이는 못 읽는다.

## 주요 파일

| 파일 | 역할 |
| --- | --- |
| `TokenCipher.java` | AES-256-GCM 암호화·복호화, 키 버전(키 교체 대비), 끝 4자리 |

## 규칙·주의

- 복호화한 값은 메모리에서만 쓰고 로그·오류 메시지·화면으로 보내지 않는다 (끝 4자리만)
- 키는 `briefly.crypto.keys.{버전}` (환경 변수 `BRIEFLY_ENC_KEY_V1`)

## 테스트

- `TokenCipherTest`
