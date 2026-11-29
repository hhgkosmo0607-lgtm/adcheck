package app.adcheck.account.adapter.in.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import app.adcheck.account.application.MonthlyCredits;
import app.adcheck.account.domain.CreditMonth;
import app.adcheck.account.domain.Plan;
import app.adcheck.shared.domain.UserId;

/** 이번 달 남은 제작 크레딧. 블로그 글·상세페이지·인스타 광고를 하나 만들 때마다 1개 쓴다. */
@RestController
public class CreditController {

	private final MonthlyCredits credits;

	public CreditController(MonthlyCredits credits) {
		this.credits = credits;
	}

	/**
	 * @param month     "2026-11" 꼴 (한국 시간 기준 이번 달)
	 * @param allowance 요금제가 주는 수
	 * @param extra     운영자가 이번 달에 더 준 수
	 */
	public record CreditView(Plan plan, String month, int allowance, int extra, int used, int remaining) {
		static CreditView of(CreditMonth m) {
			return new CreditView(m.plan(), m.month().toString(), m.allowance(), m.extra(), m.used(), m.remaining());
		}
	}

	@GetMapping("/api/me/credits")
	public CreditView credits(UserId user) {
		return CreditView.of(credits.balance(user));
	}
}
