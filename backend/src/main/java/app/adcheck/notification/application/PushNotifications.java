package app.adcheck.notification.application;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import app.adcheck.ad.application.port.AdNotifier;
import app.adcheck.notification.application.port.DeviceStore;
import app.adcheck.notification.application.port.PushSender;
import app.adcheck.notification.domain.Notice.Type;
import app.adcheck.notification.domain.Notice;
import app.adcheck.publishing.application.port.PostNotifier;
import app.adcheck.shared.domain.UserId;

/**
 * 광고 완성·실패, 게시 완료·실패를 그 사용자의 기기 전부에 알린다.
 * 알림이 실패해도 제작·게시는 그대로 끝나야 하므로 오류는 기록만 하고 넘긴다.
 */
public class PushNotifications implements AdNotifier, PostNotifier {

	private static final Logger log = LoggerFactory.getLogger(PushNotifications.class);

	private final DeviceStore devices;
	private final PushSender sender;

	public PushNotifications(DeviceStore devices, PushSender sender) {
		this.devices = devices;
		this.sender = sender;
	}

	@Override
	public void adDone(UserId user, UUID requestId, boolean autoPublished) {
		send(user, new Notice(Type.AD_DONE, requestId, autoPublished));
	}

	@Override
	public void adFailed(UserId user, UUID requestId) {
		send(user, new Notice(Type.AD_FAILED, requestId, false));
	}

	@Override
	public void postDone(UserId user, UUID requestId) {
		send(user, new Notice(Type.POST_DONE, requestId, false));
	}

	@Override
	public void postFailed(UserId user, UUID requestId) {
		send(user, new Notice(Type.POST_FAILED, requestId, false));
	}

	private void send(UserId user, Notice notice) {
		if (!sender.enabled()) return;
		try {
			var push = new PushSender.Push(notice.title(), notice.body(), notice.data());
			for (String token : devices.tokens(user)) {
				if (sender.send(token, push) == PushSender.Result.INVALID_TOKEN) devices.unregister(user, token);
			}
		} catch (RuntimeException e) {
			log.warn("폰 알림을 보내지 못했습니다 user={} type={}: {}", user.value(), notice.type(), e.getMessage());
		}
	}
}
