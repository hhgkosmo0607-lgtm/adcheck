-- 구조 변경: 브랜드 → 제품 → (사진, 장점)
-- 셀러는 "이 제품 광고"로 시작하고, 사진은 광고를 만들 때 올린다. 같은 제품으로 광고를 여러 번 만드므로
-- 제품 정보·사진·장점은 제품에 묶어 다시 쓴다. 브랜드에는 거의 안 바뀌는 것(말투·색·로고·금지어)만 남긴다.

create table products (
    id          uuid primary key default gen_random_uuid(),
    user_id     uuid not null references users(id) on delete cascade,
    brand_id    uuid not null references brands(id) on delete cascade,
    name        text not null,
    price       text,
    sales_url   text,
    created_at  timestamptz not null default now(),
    updated_at  timestamptz not null default now()
);
create index products_user_idx on products(user_id);
create index products_brand_idx on products(brand_id);

-- 사실 목록(장점)·사진·요청을 제품에 묶는다. 로고는 브랜드에 남는다 (product_id 없음).
alter table brand_facts add column product_id uuid references products(id) on delete cascade;
alter table assets add column product_id uuid references products(id) on delete cascade;
alter table requests add column product_id uuid references products(id) on delete cascade;

-- 기존 데이터: 브랜드마다 제품 하나를 만들고, 브랜드에 있던 장점·사진·요청을 그 제품으로 옮긴다
insert into products (user_id, brand_id, name, price, sales_url)
select user_id, id, coalesce(nullif(product_name, ''), name), price, sales_url from brands;

update brand_facts f set product_id = p.id from products p where p.brand_id = f.brand_id;
update assets a set product_id = p.id from products p where p.brand_id = a.brand_id and a.kind <> 'LOGO';
update requests r set product_id = p.id from products p where p.brand_id = r.brand_id;

alter table brand_facts alter column product_id set not null;
-- 사실 번호(fact_01 ...)는 제품 안에서 매긴다
alter table brand_facts drop constraint brand_facts_brand_id_code_key;
create unique index brand_facts_product_code_idx on brand_facts(product_id, code);
create index assets_product_idx on assets(product_id);

alter table brands drop column product_name, drop column price, drop column sales_url;

alter table products enable row level security;
do $$
begin
    if exists (select 1 from pg_namespace where nspname = 'auth') then
        execute 'create policy products_owner on products for all to authenticated '
             || 'using (user_id = auth.uid()) with check (user_id = auth.uid())';
    end if;
end $$;
