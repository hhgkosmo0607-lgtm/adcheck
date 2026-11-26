package app.briefly.catalog.adapter.out.web;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.Flow;
import org.junit.jupiter.api.Test;

/** 큰 본문은 계속 받지 않고 취소한다. */
class PageBodyTest {
    @Test void capsBodyAndCancelsTheRemainingTransfer() {
        var subscription = mock(Flow.Subscription.class);
        var body = new PageBody(4); body.onSubscribe(subscription);
        body.onNext(List.of(ByteBuffer.wrap(new byte[100])));
        assertThat(body.getBody().toCompletableFuture().join()).hasSize(5);
        verify(subscription).cancel();
    }
}
