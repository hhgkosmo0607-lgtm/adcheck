package app.briefly.account.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;

import app.briefly.shared.domain.UserId;

/** 삭제 단계 순서와 실패 후 재호출을 실제 외부 연결 없이 확인한다. */
class DeleteAccountTest {
	@Test
	void deletesInOrderEvenWhenDataIsAlreadyGoneAndLoginIsNotConfigured() {
		var user = new UserId(UUID.randomUUID());
		var calls = new ArrayList<String>();
		var deletion = new DeleteAccount(u -> {
			assertThat(u).isEqualTo(user);
			calls.add("DB");
			return 0;
		}, id -> {
			assertThat(id).isEqualTo(user.value());
			calls.add("파일");
		}, id -> {
			assertThat(id).isEqualTo(user.value());
			calls.add("로그인");
			return false;
		}, id -> {
			assertThat(id).isEqualTo(user.value());
			calls.add("캐시");
		});
		deletion.delete(user);
		deletion.delete(user);
		assertThat(calls).containsExactly("DB", "캐시", "파일", "로그인", "DB", "캐시", "파일", "로그인");
	}

	@Test
	void stopsAtEachFailureAndRetriesInTheSameOrder() {
		var user = new UserId(UUID.randomUUID());
		var order = List.of("DB", "캐시", "파일", "로그인");
		for (String failing : order) {
			var calls = new ArrayList<String>();
			var fail = new AtomicBoolean(true);
			var error = new IllegalStateException("시험 오류");
			java.util.function.Consumer<String> step = name -> {
				calls.add(name);
				if (name.equals(failing) && fail.get()) throw error;
			};
			var deletion = new DeleteAccount(u -> { step.accept("DB"); return 0; },
					id -> step.accept("파일"), id -> { step.accept("로그인"); return true; },
					id -> step.accept("캐시"));
			assertThatThrownBy(() -> deletion.delete(user)).isSameAs(error);
			assertThat(calls).containsExactlyElementsOf(order.subList(0, order.indexOf(failing) + 1));
			calls.clear();
			fail.set(false);
			deletion.delete(user);
			assertThat(calls).containsExactlyElementsOf(order);
		}
	}
}
