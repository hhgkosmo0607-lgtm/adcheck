package app.briefly.notification.application;

import app.briefly.shared.domain.JobKind;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import app.briefly.ad.domain.render.RenderInput;
import app.briefly.ad.adapter.in.job.GenerateJob;
import app.briefly.platform.ai.LlmClient;
import app.briefly.notification.application.port.PushSender;
import app.briefly.platform.job.Job;
import app.briefly.platform.job.JobWorker;
import app.briefly.ad.application.port.CardPainter;
import app.briefly.shared.domain.JobStatus;
import app.briefly.shared.domain.UserId;
import app.briefly.support.ApiTest;
import app.briefly.support.DemoLlmClient;
import app.briefly.support.IntegrationTest;

/** 폰 알림: 기기 등록·옮기기·해제, 광고 완성·실패 때 그 사용자의 기기로, 앱을 지운 기기는 지우고, 계정을 지우면 기기도 지운다. */
@IntegrationTest
@Import(NotifyFlowTest.FakeAi.class)
class NotifyFlowTest extends ApiTest {

	@TestConfiguration
	static class FakeAi {
		@Bean
		@Primary
		LlmClient demoLlm() {
			return new DemoLlmClient();
		}
	}

	@MockitoBean
	CardPainter renderer;

	@MockitoBean
	PushSender sender;

	@Autowired
	JobWorker worker;

	@Autowired
	PushNotifications notifier;

	@Autowired
	GenerateJob generate;

	@BeforeEach
	void setUp() {
		when(renderer.render(any())).thenAnswer(inv -> ((RenderInput) inv.getArgument(0)).copy().cards().stream()
				.map(c -> new byte[] { (byte) 0xFF, (byte) 0xD8 }).toList());
		when(sender.enabled()).thenReturn(true);
		when(sender.send(anyString(), any())).thenReturn(PushSender.Result.SENT);
	}

	@Test
	void devicesAreRegisteredMovedAndUnregistered() throws Exception {
		User a = newUser();
		User b = newUser();
		String token = "tok-" + UUID.randomUUID();
		postAs(a, "/api/devices", Map.of("platform", "ANDROID", "token", token)).andExpect(status().isNoContent());
		postAs(a, "/api/devices", Map.of("platform", "ANDROID", "token", token)).andExpect(status().isNoContent());
		postAs(a, "/api/devices", Map.of("platform", "WINDOWS", "token", "x")).andExpect(status().isBadRequest());
		postAs(a, "/api/devices", Map.of("platform", "IOS", "token", " ")).andExpect(status().isBadRequest());

		notifier.postDone(new UserId(a.id()), null);
		verify(sender).send(eq(token), any());

		// 같은 기기에서 다른 계정으로 로그인하면 그 계정으로 옮긴다
		postAs(b, "/api/devices", Map.of("platform", "ANDROID", "token", token)).andExpect(status().isNoContent());
		clearInvocations(sender);
		notifier.postDone(new UserId(a.id()), null);
		verify(sender, never()).send(anyString(), any());
		notifier.postDone(new UserId(b.id()), null);
		verify(sender).send(eq(token), any());

		// 로그아웃 때 해제 (없는 토큰도 204)
		postAs(b, "/api/devices/unregister", Map.of("token", token)).andExpect(status().isNoContent());
		postAs(b, "/api/devices/unregister", Map.of("token", "none")).andExpect(status().isNoContent());
		clearInvocations(sender);
		notifier.postDone(new UserId(b.id()), null);
		verify(sender, never()).send(anyString(), any());
	}

	@Test
	void adDoneAndFailedGoToTheUsersDevices() throws Exception {
		User u = newUser();
		String token = "tok-" + UUID.randomUUID();
		postAs(u, "/api/devices", Map.of("platform", "IOS", "token", token)).andExpect(status().isNoContent());
		String product = createProduct(u, "알림");
		addFact(u, product, "보온 12시간", "자체 시험 결과");
		String id = json(postAs(u, "/api/requests", Map.of("productId", product, "goal", "PURCHASE",
				"template", "PRODUCT_INTRO", "keyFactId", "fact_01"))).path("id").asString();
		while (worker.runOnce()) {
		}
		verify(sender).send(eq(token), argThat(p -> "AD_DONE".equals(p.data().get("type"))
				&& id.equals(p.data().get("requestId")) && p.title().equals("광고가 완성됐어요")));

		// 다시 시도 없이 실패로 끝나면 (작업 처리기가 onFailed를 부른다)
		generate.onFailed(new Job(UUID.randomUUID(), new UserId(u.id()), UUID.fromString(id), JobKind.GENERATE,
				JobStatus.FAILED, 3, 3, null, null, "실패"), "실패");
		verify(sender).send(eq(token), argThat(p -> "AD_FAILED".equals(p.data().get("type"))
				&& id.equals(p.data().get("requestId"))));
	}

	@Test
	void uninstalledDeviceIsRemovedAndAccountDeletionRemovesDevices() throws Exception {
		User u = newUser();
		String gone = "gone-" + UUID.randomUUID();
		String kept = "kept-" + UUID.randomUUID();
		postAs(u, "/api/devices", Map.of("platform", "ANDROID", "token", gone)).andExpect(status().isNoContent());
		postAs(u, "/api/devices", Map.of("platform", "ANDROID", "token", kept)).andExpect(status().isNoContent());
		when(sender.send(eq(gone), any())).thenReturn(PushSender.Result.INVALID_TOKEN);

		notifier.postFailed(new UserId(u.id()), null);
		clearInvocations(sender);
		notifier.postFailed(new UserId(u.id()), null);
		verify(sender, never()).send(eq(gone), any());
		verify(sender).send(eq(kept), any());

		postAs(u, "/api/me/delete", Map.of("confirm", true)).andExpect(status().isNoContent());
		clearInvocations(sender);
		notifier.postFailed(new UserId(u.id()), null);
		verify(sender, never()).send(anyString(), any());
	}

	@Test
	void nothingIsSentWhenPushIsOff() throws Exception {
		when(sender.enabled()).thenReturn(false);
		User u = newUser();
		postAs(u, "/api/devices", Map.of("platform", "ANDROID", "token", "off-" + UUID.randomUUID()))
				.andExpect(status().isNoContent());
		notifier.adDone(new UserId(u.id()), UUID.randomUUID(), false);
		verify(sender, never()).send(anyString(), any());
	}
}
