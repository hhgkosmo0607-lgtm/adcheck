package app.adcheck.notification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import app.adcheck.notification.application.port.DeviceStore;
import app.adcheck.notification.application.port.PushSender;
import app.adcheck.shared.domain.UserId;

/** 종류별 제목·본문·화면 이동 값을 기존 문구 그대로 보낸다. */
class PushNotificationsTest {

	@Test
	void sendsUnchangedMessagesAndDataForEveryType() {
		var devices = mock(DeviceStore.class);
		var sender = mock(PushSender.class);
		var user = new UserId(UUID.randomUUID());
		var id = UUID.randomUUID();
		when(sender.enabled()).thenReturn(true);
		when(devices.tokens(user)).thenReturn(List.of("device"));
		when(sender.send(eq("device"), any())).thenReturn(PushSender.Result.SENT);
		var notifications = new PushNotifications(devices, sender);

		notifications.adDone(user, id, false);
		notifications.adDone(user, id, true);
		notifications.adFailed(user, id);
		notifications.postDone(user, id);
		notifications.postFailed(user, id);
		notifications.postDone(user, null);

		var sent = ArgumentCaptor.forClass(PushSender.Push.class);
		verify(sender, times(6)).send(eq("device"), sent.capture());
		assertThat(sent.getAllValues()).containsExactly(
				push("광고가 완성됐어요", "결과를 확인하고 인스타에 올려 보세요", "AD_DONE", id),
				push("광고가 완성됐어요", "자동 게시를 켜 둬서 인스타에 올리는 중이에요", "AD_DONE", id),
				push("광고를 만들지 못했어요", "이유를 확인하고 다시 만들어 주세요", "AD_FAILED", id),
				push("인스타에 올렸어요", "게시물을 확인해 보세요", "POST_DONE", id),
				push("인스타에 올리지 못했어요", "이유를 확인하고 다시 게시해 주세요", "POST_FAILED", id),
				new PushSender.Push("인스타에 올렸어요", "게시물을 확인해 보세요", Map.of("type", "POST_DONE")));
	}

	private PushSender.Push push(String title, String body, String type, UUID id) {
		return new PushSender.Push(title, body, Map.of("type", type, "requestId", id.toString()));
	}
}
