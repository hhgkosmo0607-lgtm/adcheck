package app.adcheck.flow;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import app.adcheck.support.IntegrationTest;

/** Flyway를 적용한 실제 DB에서 새 표·칸의 설명 누락을 막는다. */
@IntegrationTest
class DbCommentsTest {

	@Autowired
	JdbcClient jdbc;

	@Test
	void everyTableAndColumnHasComment() {
		var tables = jdbc.sql("""
				select table_name from information_schema.tables
				where table_schema = 'public' and table_type = 'BASE TABLE'
				  and table_name <> 'flyway_schema_history'
				""").query(String.class).list();
		assertThat(tables).as("마이그레이션으로 만든 업무 표가 있어야 한다").isNotEmpty();

		var missing = jdbc.sql("""
				with tables as (
				    select c.oid, c.relname from pg_class c
				    join pg_namespace n on n.oid = c.relnamespace
				    where n.nspname = 'public' and c.relkind in ('r', 'p')
				      and c.relname <> 'flyway_schema_history'
				)
				select t.relname as name from tables t
				left join pg_description d on d.objoid = t.oid
				    and d.classoid = 'pg_class'::regclass and d.objsubid = 0
				where nullif(btrim(d.description), '') is null
				union all
				select t.relname || '.' || a.attname as name from tables t
				join pg_attribute a on a.attrelid = t.oid and a.attnum > 0 and not a.attisdropped
				left join pg_description d on d.objoid = t.oid
				    and d.classoid = 'pg_class'::regclass and d.objsubid = a.attnum
				where nullif(btrim(d.description), '') is null
				order by name
				""").query(String.class).list();
		assertThat(missing).as("설명이 없거나 빈 업무 표·칸").isEmpty();
	}
}
