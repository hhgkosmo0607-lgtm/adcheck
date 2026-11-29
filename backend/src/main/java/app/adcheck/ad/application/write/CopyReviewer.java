package app.adcheck.ad.application.write;

import app.adcheck.ad.application.port.CopyAi;
import app.adcheck.ad.application.port.AiFailure;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import app.adcheck.ad.domain.Brief;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.check.ComplianceRules;
import app.adcheck.ad.domain.check.Problem;
import app.adcheck.ad.domain.check.ReviewIssues;
import app.adcheck.ad.domain.context.AdContext;

/** 규칙과 AI로 카피를 검수한다. */
final class CopyReviewer {

	private static final Logger log = LoggerFactory.getLogger(CopyReviewer.class);
	private final CopyAi ai;

	CopyReviewer(CopyAi ai) {
		this.ai = ai;
	}

	List<Problem> review(Brief brief, AdContext ctx, CopyResult copy, UsageLog usages) {
		copy = copy.reviewCopy();
		List<Problem> issues = new ArrayList<>(ComplianceRules.check(copy, ctx, brief.genre()));
		issues.addAll(aiReview(brief, ctx, copy, usages));
		return issues;
	}

	List<Problem> aiReview(Brief brief, AdContext ctx, CopyResult copy, UsageLog usages) {
		CopyResult checked = copy.reviewCopy();
		List<Problem> issues;
		try {
			issues = usages.receive(() -> ai.review(brief, ctx, checked));
		} catch (AiFailure e) {
			log.info("검수 답을 읽지 못해 한 번 더 묻습니다: {}", e.getMessage());
			issues = usages.receive(() -> ai.review(brief, ctx, checked));
		}

		return ReviewIssues.select(issues, copy, ctx, brief.genre());
	}

}
