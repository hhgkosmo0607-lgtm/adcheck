package app.adcheck.ad.domain;

import static org.assertj.core.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import app.adcheck.ad.domain.render.RenderInput;
import app.adcheck.ad.domain.write.Plan;

/** 중첩 값도 원본 컬렉션과 바이트 배열을 공유하지 않는다. */
class DomainOwnershipTest {
    @Test void nestedPlanKeepsItsOwnFactIdsAndCards() {
        var ids = new ArrayList<>(List.of("fact"));
        var card = new Plan.PlanCard(1, CardRole.COVER, "표지", ids);
        var cards = new ArrayList<>(List.of(card));
        var plan = new Plan("방향", null, cards);
        ids.clear(); cards.clear();
        assertThat(plan.cards()).containsExactly(card);
        assertThat(plan.cards().getFirst().factIds()).containsExactly("fact");
        assertThatThrownBy(() -> card.factIds().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> plan.cards().clear()).isInstanceOf(UnsupportedOperationException.class);
    }
    @Test void imageCopiesInputAndOutputBytesAndKeepsNullableInput() {
        byte[] bytes = {1, 2};
        var image = new RenderInput.Image(bytes, "image/png");
        bytes[0] = 9;
        image.bytes()[1] = 9;
        assertThat(image.bytes()).containsExactly(1, 2);
        assertThat(new RenderInput.Image(null, null).bytes()).isNull();
    }
    @Test void nullableCollectionsStayNullable() {
        assertThat(new Plan(null, null, null).cards()).isNull();
        assertThat(new Plan.PlanCard(1, null, null, null).factIds()).isNull();
    }
}
