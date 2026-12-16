-- 탈퇴한 사용자의 AI 지출 합. ai_usage는 users 삭제에 딸려 지워지므로, 탈퇴할 때 제공자·달별 금액 합만 여기 더해 둔다.
-- 제공자 지출 한도(ProviderSpend)가 ai_usage 합에 이 합을 더해, 탈퇴로 이번 달 지출이 줄어 보이지 않게 한다.
-- 사용자 번호·이메일 같은 개인정보는 남기지 않는다. 달은 지출 한도와 같은 UTC 기준이다.

create table deleted_user_spend (
    provider   text not null,
    month      date not null check (extract(day from month) = 1),
    cost_usd   numeric not null default 0,
    updated_at timestamptz not null default now(),
    primary key (provider, month)
);

-- 운영자 표: 화면에서 읽지 못한다 (RLS를 켜고 정책을 만들지 않는다 = 전부 거절)
alter table deleted_user_spend enable row level security;

comment on table deleted_user_spend is '탈퇴한 사용자의 AI 지출 합 (제공자·달별, 개인정보 없음). 제공자 지출 한도 합에 더한다';
comment on column deleted_user_spend.provider is 'AI 제공자 이름 (ai_usage.provider와 같은 값, 예: ANTHROPIC)';
comment on column deleted_user_spend.month is '지출한 달의 1일 (UTC 기준, 지출 한도의 달 경계와 같다)';
comment on column deleted_user_spend.cost_usd is '그 달 그 제공자에 탈퇴한 사용자들이 쓴 금액 합 (USD)';
comment on column deleted_user_spend.updated_at is '마지막으로 더한 때';
