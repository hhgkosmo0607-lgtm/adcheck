-- RLS: 화면이 DB에 직접 붙는 경우를 막는 이중 안전장치.
-- Spring Boot는 테이블 소유자 권한으로 붙으므로 RLS의 영향을 받지 않는다.
-- auth 스키마(auth.uid())는 Supabase에만 있으므로, 정책은 Supabase에서만 만든다.
do $$
declare
    t text;
    owned text[] := array['users', 'ai_connections', 'brands', 'brand_facts', 'assets', 'ig_accounts',
                          'oauth_states', 'connection_events', 'requests', 'jobs', 'contents', 'reviews',
                          'approvals', 'posts', 'credit_ledger', 'examples'];
    ops text[] := array['prompt_templates', 'model_config'];
begin
    foreach t in array owned || ops loop
        execute format('alter table %I enable row level security', t);
    end loop;

    if exists (select 1 from pg_namespace where nspname = 'auth') then
        foreach t in array owned loop
            execute format(
                'create policy %I on %I for all to authenticated using (%s = auth.uid()) with check (%s = auth.uid())',
                t || '_owner', t,
                case when t = 'users' then 'id' else 'user_id' end,
                case when t = 'users' then 'id' else 'user_id' end);
        end loop;
        -- 토큰·키가 든 테이블과 운영자 테이블은 화면에서 아예 못 읽는다 (정책 없음 = 전부 거절)
        execute 'drop policy if exists ai_connections_owner on ai_connections';
        execute 'drop policy if exists ig_accounts_owner on ig_accounts';
        execute 'drop policy if exists oauth_states_owner on oauth_states';
    end if;
end $$;
