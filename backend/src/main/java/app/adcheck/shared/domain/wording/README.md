# shared/domain/wording — 여러 결과물이 같이 쓰는 낱말 목록

| 파일 | 역할 |
| --- | --- |
| `MedicalWords.java` | 질병 예방·치료 표현 목록과 문장에서 찾기(`in`). 인스타 법규 검수(`ad.domain.check.MedicalTerms`·`ComplianceRules.medicalTerms`), 글 검수(`page`의 `PageMaterials`·`ReviewText`), 사실 후보 거르기(`catalog`의 `FactSuggester`)가 같은 목록을 쓴다 |

page가 ad를 모르게 하려고 ad에서 옮겼다. 목록을 바꾸면 세 결과물의 검수가 함께 바뀐다.
