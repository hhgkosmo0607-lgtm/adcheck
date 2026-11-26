package app.briefly.platform.ai;

import java.sql.Types;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import app.briefly.platform.common.UserScopedJdbc;
import app.briefly.shared.application.port.AiUsageStore;
import app.briefly.shared.domain.UserId;
import app.briefly.shared.domain.ai.AiUsageEntry;
import app.briefly.shared.domain.ai.AiUsageEntry.Outcome;
import app.briefly.shared.domain.ai.LlmUsage;
import app.briefly.shared.domain.ai.Stage;

/**
 * 기록부 저장·조회. 사용자 조건은 모든 쿼리에 강제한다.
 * 기록은 부가 정보라 따로 떨어진 트랜잭션에 쓰고, 실패해도 광고 제작·편집을 멈추지 않는다 (경고 로그만).
 */
@Repository
public class AiUsageRepository implements AiUsageStore {
	private static final Logger log = LoggerFactory.getLogger(AiUsageRepository.class);
	private final UserScopedJdbc db;
	private final TransactionTemplate separate;

	public AiUsageRepository(UserScopedJdbc db, PlatformTransactionManager manager) {
		this.db = db;
		this.separate = new TransactionTemplate(manager);
		this.separate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
	}

	public void record(UserId user, UUID requestId, UUID contentId, UUID productId, List<LlmUsage> usages, Outcome outcome) {
		saveQuietly(user, requestId, contentId, productId, usages, outcome, false);
	}

	public void recordEdit(UserId user, UUID requestId, UUID contentId, UUID productId, List<LlmUsage> usages, Outcome outcome) {
		saveQuietly(user, requestId, contentId, productId, usages, outcome, true);
	}

	private void saveQuietly(UserId user, UUID requestId, UUID contentId, UUID productId, List<LlmUsage> usages, Outcome outcome,
			boolean editing) {
		if (usages == null || usages.isEmpty()) return;
		try {
			separate.executeWithoutResult(status -> save(user, requestId, contentId, productId, usages, outcome, editing));
		} catch (RuntimeException e) {
			log.warn("AI 사용량 기록 실패 request={} calls={}: {}", requestId, usages.size(), e.getMessage());
		}
	}

	private void save(UserId user, UUID requestId, UUID contentId, UUID productId, List<LlmUsage> usages, Outcome outcome, boolean editing) {
		for (var u : usages) {
			db.sql(user, """
				insert into ai_usage (user_id, request_id, content_id, product_id, stage, model,
					prompt_tokens, completion_tokens, reasoning_tokens, cost_usd, duration_ms, outcome, provider, cache_read_tokens)
				values (:userId, :request, :content, :product, :stage, :model, :prompt, :completion,
					:reasoning, :cost, :duration, :outcome, :provider, :cacheRead)
				""").param("request", requestId, Types.OTHER).param("content", contentId, Types.OTHER)
				.param("product", productId, Types.OTHER).param("stage", (editing ? "EDIT_" : "") + u.stage().name()).param("model", u.model())
				.param("prompt", u.promptTokens()).param("completion", u.completionTokens())
				.param("reasoning", u.reasoningTokens()).param("cost", u.costUsd(), Types.NUMERIC)
				.param("duration", u.durationMs()).param("outcome", outcome.name())
				.param("provider", u.provider(), Types.VARCHAR).param("cacheRead", u.cacheReadTokens(), Types.INTEGER).update();
		}
	}

	public List<AiUsageEntry> list(UserId user, Instant from, Instant to) {
		String sql = "select * from ai_usage where user_id = :userId";
		if (from != null) sql += " and created_at >= :from";
		if (to != null) sql += " and created_at < :to";
		var query = db.sql(user, sql + " order by created_at, id");
		if (from != null) query.param("from", java.sql.Timestamp.from(from));
		if (to != null) query.param("to", java.sql.Timestamp.from(to));
		return query.query((rs, i) -> new AiUsageEntry(rs.getObject("id", UUID.class),
			rs.getObject("request_id", UUID.class), rs.getObject("content_id", UUID.class), rs.getObject("product_id", UUID.class),
			new LlmUsage(Stage.valueOf(rs.getString("stage").replaceFirst("^EDIT_", "")), rs.getString("model"), rs.getInt("prompt_tokens"),
				rs.getInt("completion_tokens"), rs.getInt("reasoning_tokens"), rs.getBigDecimal("cost_usd"), rs.getLong("duration_ms"),
				rs.getString("provider"), rs.getObject("cache_read_tokens", Integer.class)),
			Outcome.valueOf(rs.getString("outcome")), rs.getTimestamp("created_at").toInstant(), rs.getString("stage").startsWith("EDIT_"))).list();
	}
}
