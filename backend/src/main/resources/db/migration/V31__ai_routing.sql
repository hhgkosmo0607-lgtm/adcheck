-- 단계별 AI 경로 (docs/ai-routing.md): 단계마다 제공자와 예비 제공자를 정하고, 호출 기록에 제공자와 캐시 토큰을 남긴다.

-- 1) 모델 설정표에 제공자 칸. 기존 줄(BASIC 등)은 null로 두고 예전처럼 서버 전체 제공자를 쓴다.
alter table model_config add column provider text;
alter table model_config add column fallback_provider text;
alter table model_config add constraint model_config_provider_known
    check (provider is null or provider in ('ANTHROPIC', 'OPENAI', 'GPU'));
alter table model_config add constraint model_config_fallback_provider_known
    check (fallback_provider is null or fallback_provider in ('ANTHROPIC', 'OPENAI', 'GPU'));

comment on column model_config.tier is '등급: BASIC / HIGH / SAVING. GVC는 단계별 경로(LLM_PROVIDER=routed)의 경로표';
comment on column model_config.model is '기본 모델 이름. 등급 GVC에서 빈 글자면 그 제공자의 기본 모델(환경 변수)';
comment on column model_config.provider is '1순위 제공자: ANTHROPIC / OPENAI / GPU. 등급 GVC 줄에만 있고 그 밖은 null';
comment on column model_config.fallback_provider is '1순위가 막혔을 때 넘길 예비 제공자: ANTHROPIC / OPENAI / GPU; null이면 예비 없음';

-- 2) 등급 GVC 경로표. Claude는 쓰기, OpenAI는 보기와 검사, 자체 GPU는 뽑기와 코드.
--    모델 칸이 빈 글자면 그 제공자의 기본 모델(ANTHROPIC_MODEL·OPENAI_MODEL·GPU_LLM_MODEL)을 부른다.
--    FACTS·MATERIALS는 사진이 없으면 코드가 자체 GPU를 먼저 부른다 (LlmRouter).
insert into model_config (stage, tier, provider, model, fallback_provider, fallback_model) values
    ('PLAN',       'GVC', 'ANTHROPIC', '', 'OPENAI',    null),
    ('COPY',       'GVC', 'ANTHROPIC', '', 'OPENAI',    null),
    ('REVIEW',     'GVC', 'OPENAI',    '', 'GPU',       null),
    ('PHOTO',      'GVC', 'OPENAI',    '', 'ANTHROPIC', 'claude-haiku-5-5'),
    ('PHOTO_KIND', 'GVC', 'OPENAI',    '', 'ANTHROPIC', 'claude-haiku-5-5'),
    ('FACTS',      'GVC', 'OPENAI',    '', 'ANTHROPIC', 'claude-haiku-5-5'),
    ('MATERIALS',  'GVC', 'OPENAI',    '', 'ANTHROPIC', 'claude-haiku-5-5'),
    ('SPECS',      'GVC', 'GPU',       '', 'OPENAI',    null),
    ('REVIEWS',    'GVC', 'GPU',       '', 'OPENAI',    null),
    ('BRIEF',      'GVC', 'GPU',       '', 'OPENAI',    null),
    ('DESIGN',     'GVC', 'GPU',       '', 'ANTHROPIC', null);

-- 3) 호출 기록에 제공자와 캐시에서 읽은 토큰. 예전 기록은 null.
alter table ai_usage add column provider text;
alter table ai_usage add column cache_read_tokens integer;
comment on column ai_usage.provider is '실제로 부른 제공자: ANTHROPIC / OPENAI / GPU / GEMINI / OPENROUTER / FAL; 예전 기록은 null';
comment on column ai_usage.cache_read_tokens is '입력 토큰(prompt_tokens) 가운데 캐시에서 읽은 수; 모르면 null';
-- 제공자별 이번 달 지출 합(지출 한도 판단)을 빨리 읽기 위한 인덱스
create index ai_usage_provider_created on ai_usage (provider, created_at) where provider is not null;
