package app.adcheck.account.adapter.in.web;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import app.adcheck.shared.application.port.AiUsageStore;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.ai.AiUsageEntry;
import app.adcheck.shared.domain.ai.AiUsageEntry.Outcome;
import app.adcheck.shared.domain.ai.Stage;
import app.adcheck.shared.domain.error.BadRequestException;

/** 로그인한 사용자만 자기 호출 기록을 본다. 날짜는 UTC, 양 끝 날짜 포함. */
@RestController
public class AiUsageController {
	private final AiUsageStore usage;
	public AiUsageController(AiUsageStore usage) { this.usage = usage; }
	public record AiUsageRow(UUID requestId, UUID contentId, UUID productId, String stage, String model,
		int promptTokens, int completionTokens, int reasoningTokens, BigDecimal costUsd, long durationMs,
		Outcome outcome, Instant createdAt, String provider, Integer cacheReadTokens) {
		static AiUsageRow of(AiUsageEntry e) {
			var u = e.usage();
			return new AiUsageRow(e.requestId(), e.contentId(), e.productId(), (e.editing() ? "EDIT_" : "") + u.stage().name(), u.model(), u.promptTokens(),
				u.completionTokens(), u.reasoningTokens(), u.costUsd(), u.durationMs(), e.outcome(), e.createdAt(),
				u.provider(), u.cacheReadTokens());
		}
	}
	@GetMapping("/api/me/ai-usage")
	public List<AiUsageRow> listAiUsage(UserId user, @RequestParam(required = false) LocalDate from,
			@RequestParam(required = false) LocalDate to) {
		if (from != null && to != null && from.isAfter(to)) throw new BadRequestException("시작 날짜가 끝 날짜보다 늦습니다");
		return usage.list(user, from == null ? null : from.atStartOfDay().toInstant(ZoneOffset.UTC),
			to == null ? null : to.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC)).stream().map(AiUsageRow::of).toList();
	}
}
