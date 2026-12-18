# 제작 크레딧 — 달마다 만들 수 있는 결과물 수

계획서(PLAN.md 1장)의 "월 구독 + 제작 건수 한도"를 코드로 옮긴 것이다. 결제 연동은 아직 없다. 유료 셀러는 운영자가 직접 정한다.

## 규칙

| 항목 | 내용 |
|---|---|
| 쓰는 곳 | 블로그 글·상세페이지·인스타 광고를 **요청할 때** 1개 (실패한 글 다시 만들기, 인스타 다시 만들기도 새 요청이라 1개) |
| 돌려주는 때 | 그 작업이 **실패로 끝났을 때** 한 번만. 만들기 전이나 만드는 사이 셀러가 글을 지웠으면 받은 것이 없으므로 작업을 실패로 끝내 한 번 돌려준다 (2026-12-18부터). 다 만든 뒤 지운 글은 돌려주지 않는다 |
| 쓰지 않는 곳 | 만든 뒤 문장 고치기·지우기, 구역 순서 바꾸기·사진 바꾸기, 다시 검수, 내보내기, 받은 글 검수, 자료 넣기(사실 뽑기) |
| 한 달 | 한국 시간 1일 0시에 다시 채워진다 (`adcheck.credits.zone`, 기본 `Asia/Seoul`). 남은 것은 다음 달로 넘어가지 않는다 |
| 한도 | 요금제(`FREE`·`PAID`)마다 설정 `adcheck.credits.monthly`. 운영자가 그 달에 더 준 수(`extra`)를 더한다 |
| 다 썼을 때 | 작업을 등록하지 않고 409와 쉬운 말: "이번 달 만들 수 있는 횟수(N번)를 모두 썼어요. 다음 달 1일에 다시 채워져요". 인스타 광고는 요청 문장을 AI로 읽기 전·아무것도 저장하기 전에 먼저 본다 (아래) |
| 화면 | 왼쪽 메뉴 아래 "이번 달 남은 횟수", 만들기 2단계(내용 구성)의 요약 칸. 남은 수보다 결과물을 많이 고르면 만들기 단추가 막힌다 |

**설정의 한도 값(무료 5, 유료 100)은 요금이 정해지기 전까지의 자리 값이다.** 가격·원가에서 나온 숫자가 아니다. 요금제는 실측 원가가 나온 뒤 정한다 (PLAN.md 6장). 환경 변수 `ADCHECK_CREDITS_FREE`·`ADCHECK_CREDITS_PAID`로 바꾸고 서버를 다시 띄운다.

### 왜 고치기·검수·내보내기는 쓰지 않나

- 셀러가 산 것은 "결과물 하나"다. 만든 뒤 고치고 다시 검수하는 것은 그 결과물을 끝내는 일이라 따로 세면 고칠수록 손해가 되고, 검수를 안 돌리게 만든다.
- 블로그·상세페이지의 문장 고치기·다시 검수·내보내기는 코드가 한다 (AI 비용 없음, [ai-routing.md](ai-routing.md) 0장).
- AI를 부르는 것은 둘이다: 인스타 문구 고치기(`ContentVersions`, `ai_usage`에 `EDIT_` 단계로 남음)와 받은 글 검수의 AI 의미 검수(짧은 호출 한 번). 받은 글 검수는 결과물을 새로 만들지 않고 셀러 글을 점검하는 일이라 세지 않았다.
- 이 둘의 비용이 커지면 크레딧이 아니라 하루 한도처럼 따로 막는다. 원가는 `ai_usage`에 모두 남으므로 실측 뒤에 정한다.

### 왜 요청할 때 쓰고 실패하면 돌려주나

- 만드는 중에 한도를 넘지 않게 하려면 요청 순간에 세야 한다 (동시에 여러 개를 요청해도 남은 수만큼만 등록된다).
- 실패는 셀러 잘못이 아니므로 돌려준다. 실패한 작업의 AI 비용은 우리가 진다 (`ai_usage`에는 남는다).

## 코드

| 곳 | 하는 일 |
|---|---|
| `shared.application.port.OutputCredits` | 업무 모듈이 아는 포트: `spend`(쓰고 작업 등록), `hold`(AI 전에 1개 잡아 두기)·`spend(user, hold, …)`(잡은 것으로 등록), `refund`(작업 번호나 잡아 둔 번호로 돌려주기) |
| `account.application.MonthlyCredits` | 포트 구현. 이번 달 계산, 요금제 한도, 남은 크레딧 조회 |
| `account.adapter.out.persistence.CreditRepository` | DB. 쓰기는 `used < 한도 + extra`일 때만 1 늘리는 UPDATE 한 문장 |
| `page.application.PageRequests`, `ad.application.request.SubmitAd` | 작업을 등록할 때 `spend`. 등록이 실패하거나 크레딧이 없으면 같은 트랜잭션이 함께 되돌려진다 |
| `ad.application.request.CreateAd` → `SubmitAd.hold` → `OutputCredits.hold` | 인스타 광고 요청 문장을 **AI로 읽기 전에** 하루 한도를 보고 크레딧 1개를 DB 한 문장으로 잡아 둔다 (`credit_spends`에 `held_until` 30분과 함께). 마지막 크레딧에 두 요청이 동시에 오면 하나만 잡고 다른 하나는 AI 없이 거절된다. 브리프가 완성되면 잡은 것으로 등록하고(`job_id`를 작업 번호로 바꿈), 되묻기로 끝나거나 오류가 나면 놓는다(`refund`). 서버가 꺼져 놓지 못한 것은 `JobWorker.recover`가 기한 뒤 돌려준다 |
| `ad.application.request.CreateAd` → `SubmitAd.checkAvailable` → `OutputCredits.requireLeft` | AI를 부르지 않는 광고 요청(문장 없이 바로 제작에 들어갈 브리프, 여러 제품·주제 광고)은 저장하기 전에 하루 한도와 남은 크레딧을 먼저 본다. 안내용이며 차감은 등록할 때 `spend`가 한다 (동시 요청은 그쪽이 막는다. AI를 부르지 않으므로 겹쳐도 비용이 나가지 않는다). 되묻기 답(`AnswerQuestions`)·다시 만들기(`Regenerate`)는 AI를 부르지 않아 그대로 둔다 |
| `platform.job.JobWorker` | 작업이 실패로 끝나는 모든 길(영구 실패, 재시도 소진, 멈춘 작업)에서 실패 기록과 `refund`를 한 트랜잭션으로 한다. 돌려주기가 실패하면 실패 기록만 따로 남긴다(작업이 처리 중으로 남지 않게). `recover`(5분마다)는 `FAILED`인데 `credit_spends.refunded_at`이 빈 작업을 찾아(`JobQueue.failedWithUnrefundedCredit`) 다시 `refund`한다. 크레딧을 쓰지 않은 작업은 `credit_spends` 줄이 없어 대상이 아니다 |
| `GET /api/me/credits` | 이번 달 요금제·한도·더 받은 수·쓴 수·남은 수 |
| `V34__credits.sql` | `credit_plans`(요금제), `credit_months`(달마다 쓴 수·더 받은 수), `credit_spends`(쓴 작업, 돌려준 때) |

동시에 요청해도 넘지 않는 까닭: 같은 줄을 바꾸는 UPDATE는 줄 잠금으로 차례를 기다리고, PostgreSQL은 앞 요청이 끝난 뒤 조건(`used < 한도 + extra`)을 다시 본다. 돌려주기는 `credit_spends.refunded_at`이 비어 있을 때만 하므로 두 번 불려도 한 번만 돌려준다.

예전 `users.credit_balance` 칸은 쓰지 않는다. 인스타 광고의 하루 한도(`adcheck.limits.daily-generations`)는 그대로 따로 있다.

## 운영자: 요금제 바꾸기, 더 주기

관리 화면(admin)은 유료 고객 10곳 전까지 만들지 않기로 했다 (PLAN.md 1장). 그동안은 DB에 SQL로 넣는다.
설정 목록(이메일 목록)으로 두지 않은 까닭: 셀러 이메일이 설정 파일이나 저장소에 남고, 바꿀 때마다 서버를 다시 띄워야 한다.

`<셀러 이메일>`만 바꿔 실행한다. 달은 한국 시간 기준이다.

```sql
-- 1) 유료로 바꾸기 (무료로 되돌리려면 'PAID' 자리에 'FREE')
insert into credit_plans (user_id, plan)
select id, 'PAID' from users where email = '<셀러 이메일>'
on conflict (user_id) do update set plan = excluded.plan, updated_at = now();

-- 2) 이번 달에 10번 더 주기 (이번 달에만 쓰인다)
insert into credit_months (user_id, month, extra)
select id, date_trunc('month', now() at time zone 'Asia/Seoul')::date, 10 from users where email = '<셀러 이메일>'
on conflict (user_id, month) do update set extra = credit_months.extra + excluded.extra, updated_at = now();

-- 3) 확인
select u.email, coalesce(p.plan, 'FREE') as plan, m.month, m.used, m.extra
from users u
left join credit_plans p on p.user_id = u.id
left join credit_months m on m.user_id = u.id and m.month = date_trunc('month', now() at time zone 'Asia/Seoul')::date
where u.email = '<셀러 이메일>';
```

- 한 사용자가 여러 줄로 나오면 이메일이 겹친 것이다. 그때는 `users.id`로 고른다.
- 요금제의 한 달 수는 DB가 아니라 설정에 있다. 화면은 다음 조회(왼쪽 메뉴는 화면을 옮길 때)부터 새 값을 보인다.
- 개발 DB(`backend/data/pg-gvc`, 포트 54381)에서 시험할 때는 확인용 계정 `seller@test.local`을 쓴다.
