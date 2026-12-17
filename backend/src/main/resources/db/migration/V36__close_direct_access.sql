-- Supabase Data API로 DB에 직접 붙는 길을 닫는다.
-- 화면은 DB에 직접 붙지 않고 서버(API)만 부른다. 그런데 V2·V4·V5·V15·V17·V30·V32·V34가 Supabase(auth 스키마가 있을 때)에서
-- authenticated 역할에 "자기 줄"을 읽고 쓰는 정책을 만들었고, Supabase는 public의 표를 anon·authenticated에 기본으로 허용한다.
-- 그러면 로그인한 사용자가 화면용 키(anon)로 jobs를 직접 넣거나(크레딧 우회), 검수 결과를 바꾸거나, 비용 기록을 지우거나,
-- assets.storage_path를 남의 파일로 바꿔 서버가 읽게 할 수 있다.
-- 서버는 표 소유자로 붙어 RLS를 받지 않으므로 아래로 바뀌는 것이 없다.
--
-- 우리 앱의 표(V1~V35가 만든 표)만 다룬다. 같은 스키마에 있는 남의 표·정책·권한과 함수 권한은 건드리지 않는다.
-- 새 표를 더하는 마이그레이션은 V36 뒤라서 아래 기본 권한 회수로 두 역할에 열리지 않는다 (RLS는 그 마이그레이션에서 켠다).
-- anon·authenticated 역할이 없는 DB(내장 PostgreSQL)에서는 정책 지우기와 RLS 켜기만 한다.
-- flyway_schema_history는 Flyway가 적용 중에 쓰는 표라 여기서 바꾸지 않는다 (docs/deploy.md에 SQL로 적었다).
do $$
declare
    s text := current_schema();
    ours text[] := array[
        'ai_connections', 'ai_usage', 'approvals', 'assets', 'brand_facts', 'brands', 'connection_events', 'contents',
        'credit_ledger', 'credit_months', 'credit_plans', 'credit_spends', 'deleted_user_spend', 'devices', 'examples',
        'ig_accounts', 'jobs', 'model_config', 'oauth_states', 'pages', 'posts', 'product_documents', 'products',
        'prompt_templates', 'requests', 'reviews', 'user_consents', 'users'];
    t text;
    r record;
    who text;
begin
    foreach t in array ours loop
        -- 1) 우리 표에서 anon·authenticated·PUBLIC에 열린 정책을 지운다 (select만 여는 V34 정책 포함)
        for r in select policyname from pg_policies
                 where schemaname = s and tablename = t and roles && array['anon', 'authenticated', 'public']::name[] loop
            execute format('drop policy %I on %I.%I', r.policyname, s, t);
        end loop;
        -- 2) RLS를 켜 둔다 (정책이 없으니 소유자 밖은 전부 거절)
        execute format('alter table %I.%I enable row level security', s, t);
    end loop;

    -- 3) 두 역할이 있으면(Supabase) 우리 표와 그 표가 가진 시퀀스의 권한을 거두고,
    --    이 역할(마이그레이션을 실행하는 역할)이 이 스키마에 앞으로 만들 표·시퀀스의 기본 권한도 거둔다
    foreach who in array array['anon', 'authenticated'] loop
        if exists (select 1 from pg_roles where rolname = who) then
            foreach t in array ours loop
                execute format('revoke all on table %I.%I from %I', s, t, who);
            end loop;
            for r in select q.relname from pg_class q
                     join pg_namespace n on n.oid = q.relnamespace and n.nspname = s
                     join pg_depend d on d.objid = q.oid and d.classid = 'pg_class'::regclass and d.deptype in ('a', 'i')
                     join pg_class owner_table on owner_table.oid = d.refobjid and owner_table.relnamespace = n.oid
                     where q.relkind = 'S' and owner_table.relname = any (ours) loop
                execute format('revoke all on sequence %I.%I from %I', s, r.relname, who);
            end loop;
            execute format('alter default privileges for role %I in schema %I revoke all on tables from %I', current_user, s, who);
            execute format('alter default privileges for role %I in schema %I revoke all on sequences from %I', current_user, s, who);
        end if;
    end loop;
end $$;
