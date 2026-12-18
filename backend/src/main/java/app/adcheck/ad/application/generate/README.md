# generate — 광고 제작

`GenerateAd.java`: 완성된 브리프를 읽어 기획·카피·검수 → 사진 → 디자인·렌더링 → 이미지·결과물·검수 저장 → AfterGenerate → AdNotifier 순서로 처리한다. 진행 단계는 콜백으로 알린다. 엔진이 코드 정리로 특징 카드를 뺐으면 `Brief.fitTo`로 맞춘 브리프로 그리고, 정리한 곳(`notices`)을 결과물과 함께 저장한다.

작업 대기열·JSON·영구 실패 처리는 adapter/in/job/GenerateJob이 맡는다. 시각과 ID는 Clock·IdGenerator로 받는다. DB 저장만 짧은 트랜잭션으로 묶는다.

## 테스트

RequestToPreviewFlowTest·SubjectFlowTest·NotifyFlowTest: 제작·버전·자동 게시와 완성/실패 알림 흐름.

결과물 번호 계산·결과물·검수 저장은 편집·복원과 같은 요청별 UnitOfWork 잠금으로 묶는다. AI·렌더링·파일 저장·자동 게시·알림은 이 트랜잭션 밖에서 실행한다.

`GenerateAd.java`는 제작 시작 때 `CreativeMaterials.applyForNew`로 광고별 자료와 혜택 종료일을 다시 확인한다. 삭제된 비교 사실·근거와 지난 혜택을 막고 같은 자료를 문안·검수·디자인에 전달한다.

코드의 클래스 참조는 import를 쓴다. `ObjectDesignTest`가 전체 경로 참조를 막는다.

누끼 여부는 `Brief.usesCutout`에 맡긴다. `CardImages.renderInput`이 화면 캡처 모드를 포함한 공통 그리기 입력을 조립하고, `ContentFiles.saveCards`가 저장 경로·형식·순서를 정한다. 유스케이스에서 장르 상수와 저장 경로를 다루지 않는다.

## AI 사용량

`GenerateAd.java`는 제작 성공·엔진 실패·렌더링 및 저장 단계 실패의 호출을 기록부에 한 번 남긴다. 렌더링 실패에 PHOTO·DESIGN까지 모은 사용량을 보존한다. 기존 결과물 usage와 작업 detail은 유지한다.

## 방향별 흐름과 지시문 v2

`GenerateAd.java`는 브리프의 방향을 PhotoPlanner에 전달한다. 저장 JSON과 제작 단계는 그대로다.

`GenerateAd.java`는 틀의 사진 선택 정책을 `CardImages.photos`로 전달해 사진만 구성의 업로드 순서를 지킨다. `CardImages.forCards`에는 사용자를 넘겨 위치 없는 예전 사진의 제품 위치를 그릴 때 채운다. 디자인·기획·사진 AI 생략은 각 제작 객체가 같은 틀 정책을 따른다.

혼합형 생성에서도 `CreativeMaterials.applyLookForNew`로 후기·혜택을 대조하고 지난 혜택을 거절한다.

상세 정보: `GenerateAd`는 브리프의 상세 정보 사본을 그림 옵션(`CardImages.options(Brief, …)`)으로 넘겨 혼합형 상세 카드의 표를 입력 그대로 그린다.

`GenerateAd`는 광고별 자료 대조 뒤 `CatalogReader.advertisingMaterials`를 한 번 호출하고 참고 재료를 넣은 문맥으로 엔진을 실행한다. 재료가 없어도 제작은 계속한다. 테스트: `AdMaterialsFlowTest.java`.

`GenerateAd.java`는 브리프를 읽은 뒤 `CatalogReader.finishPhotoAnalysis`로 그 광고 제품들의 분석 전 사진을 마저 분석하고(기다림) 재료를 읽는다. 사진 종류가 사진 고르기·카드 구성에 쓰이기 때문이다. 기다리는 사이 새로 올린 사진(아직 분석 전)은 이번 재료에서 뺀다. 작업 안에서 돌면 결과물에 작업 번호를 적고, 같은 작업이 다시 돌면(저장 뒤 완료 전에 멈춤) 새로 만들지 않고 그 결과물을 쓴다 (자동 게시가 두 번 걸리지 않는다).
