-- 결과물 제작 크레딧: 사용자마다 요금제가 있고, 달마다 요금제 한도(설정 adcheck.credits.monthly)만큼 만든다.
-- 블로그 글·상세페이지·인스타 광고를 요청할 때 1개 쓰고, 그 작업이 실패하면 돌려준다.
-- 결제 연동 전이라 요금제와 추가 크레딧은 운영자가 SQL로 넣는다 (docs/credits.md).

create table credit_plans (
    user_id    uuid primary key references users(id) on delete cascade,
    plan       text not null check (plan in ('FREE', 'PAID')),
    updated_at timestamptz not null default now()
);

create table credit_months (
    user_id    uuid not null references users(id) on delete cascade,
    month      date not null check (extract(day from month) = 1),
    used       integer not null default 0 check (used >= 0),
    extra      integer not null default 0 check (extra >= 0),
    updated_at timestamptz not null default now(),
    primary key (user_id, month)
);

create table credit_spends (
    job_id      uuid primary key,
    user_id     uuid not null references users(id) on delete cascade,
    month       date not null,
    created_at  timestamptz not null default now(),
    refunded_at timestamptz
);
create index credit_spends_user_month on credit_spends (user_id, month);

alter table credit_plans enable row level security;
alter table credit_months enable row level security;
alter table credit_spends enable row level security;
do $$
begin
    if exists (select 1 from pg_namespace where nspname = 'auth') then
        execute 'create policy credit_plans_owner on credit_plans for select to authenticated using (user_id = auth.uid())';
        execute 'create policy credit_months_owner on credit_months for select to authenticated using (user_id = auth.uid())';
        execute 'create policy credit_spends_owner on credit_spends for select to authenticated using (user_id = auth.uid())';
    end if;
end $$;

comment on table credit_plans is '사용자 요금제. 줄이 없으면 FREE. 결제 연동 전이라 운영자가 SQL로 넣는다';
comment on column credit_plans.plan is '요금제: FREE(무료), PAID(유료). 달마다 만들 수 있는 수는 설정 adcheck.credits.monthly';
comment on table credit_months is '사용자별 달마다 쓴 크레딧과 운영자가 더 준 크레딧. 달은 한국 시간 기준';
comment on column credit_months.month is '그 달의 1일';
comment on column credit_months.used is '이번 달 쓴 크레딧 (실패해 돌려받은 것은 뺀 값)';
comment on column credit_months.extra is '운영자가 이번 달에 더 준 크레딧. 요금제 한도에 더한다';
comment on table credit_spends is '크레딧을 쓴 작업 (jobs.id). 작업이 실패하면 refunded_at을 채우고 그 달의 used를 1 줄인다 (한 번만)';
comment on column users.credit_balance is '쓰지 않는 예전 칸. 크레딧은 credit_plans·credit_months를 본다';
comment on column credit_plans.user_id is '사용자 ID (users.id), 사용자 삭제 시 함께 삭제';
comment on column credit_plans.updated_at is '요금제를 마지막으로 바꾼 때';
comment on column credit_months.user_id is '사용자 ID (users.id), 사용자 삭제 시 함께 삭제';
comment on column credit_months.updated_at is '쓴 수·더 받은 수를 마지막으로 바꾼 때';
comment on column credit_spends.job_id is '크레딧을 쓴 작업 (jobs.id). 작업 기록을 지워도 남도록 외래키는 걸지 않는다';
comment on column credit_spends.user_id is '사용자 ID (users.id), 사용자 삭제 시 함께 삭제';
comment on column credit_spends.month is '크레딧을 쓴 달의 1일. 돌려줄 때 이 달의 used를 줄인다';
comment on column credit_spends.created_at is '크레딧을 쓴 때 (작업을 등록한 때)';
comment on column credit_spends.refunded_at is '작업이 실패해 돌려준 때. 비어 있으면 돌려주지 않았다';
