package app.adcheck.ad.application.content;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import app.adcheck.ad.application.port.ContentStore;
import app.adcheck.ad.application.write.CopyEngine;
import app.adcheck.ad.domain.*;
import app.adcheck.ad.domain.context.*;
import app.adcheck.ad.domain.photo.PhotoPlan;
import app.adcheck.ad.domain.write.ReviewRound;
import app.adcheck.shared.application.port.UnitOfWork;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.ai.LlmUsage;
import app.adcheck.support.Samples;

/** 생활 장면의 직접 수정·다시 쓰기·사진 교체·되돌리기는 같은 역할을 유지한다. */
class MixedContentTest {
    final UserId user = new UserId(UUID.randomUUID());
    final UUID id = UUID.randomUUID(), photo = UUID.randomUUID(), nextPhoto = UUID.randomUUID(), replacement = UUID.randomUUID();
    final List<CardSpec> specs = MixedFlow.specs(1, true, false, false, null, null);
    final CopyResult copy = new CopyResult(TemplateType.MIXED,
            java.util.stream.IntStream.range(0, specs.size()).mapToObj(i -> new CardCopy(i + 1, specs.get(i).role(), specs.get(i).photoKind(), specs.get(i).slots().stream()
                    .map(s -> new SlotCopy(s.name(), "원래 문장", List.of("fact_01"), false)).toList())).toList(), "원래 캡션", List.of());
    final PhotoPlan plan = new PhotoPlan(Map.of(1, photo, 3, nextPhoto), List.of(), false, null);
    final Content before = new Content(id, UUID.randomUUID(), 1, null, copy, List.of("1.jpg", "2.jpg", "3.jpg", "4.jpg"), true,
            List.of(), 0L, plan, Content.Origin.GENERATE, null, null, null);
    final FakeVersions versions = new FakeVersions();
    @Test void editsSceneWithoutChangingRoleOrPhotos() {
        var engine = mock(CopyEngine.class);
        when(engine.checkEdit(any(), any(), any(), any())).thenReturn(new CopyEngine.EditCheck(List.of(), List.of(), List.of()));
        new EditCopy(versions, engine).edit(user, id, new EditCopy.Edit(List.of(new EditCopy.CardEdit(3, Map.of("title", "바꾼 장면"))), null, null, false));
        assertThat(versions.savedCopy.cards().get(2).role()).isEqualTo(CardRole.SCENE);
        assertThat(versions.savedCopy.cards().get(2).text("title")).isEqualTo("바꾼 장면");
        assertThat(versions.savedPlan).isEqualTo(plan);
    }
    @Test void rewritesSceneAndPreservesPhotoPlan() {
        var engine = mock(CopyEngine.class);
        when(engine.rewriteCard(any(), any(), eq(copy), eq(3), any())).thenReturn(new CopyEngine.Rewrite(copy.withCaption("새 캡션"), List.of(), List.of()));
        new RewriteCard(versions, engine).rewrite(user, id, 3, "다시");
        assertThat(versions.savedCopy.cards().get(2).role()).isEqualTo(CardRole.SCENE);
        assertThat(versions.savedPlan).isEqualTo(plan);
    }
    @Test void swapsSceneOnlyToUnusedScene() {
        new SwapPhoto(versions, mock(ContentStore.class)).changePhoto(user, id, 3, replacement);
        assertThat(versions.savedCopy).isEqualTo(copy);
        assertThat(versions.savedPlan.cards()).containsEntry(3, replacement).containsEntry(1, photo);
        assertThatThrownBy(() -> new SwapPhoto(versions, mock(ContentStore.class)).changePhoto(user, id, 3, photo)).hasMessageContaining("사용 장면");
    }
    @Test void restoresSceneCopyAndPhotosExactly() {
        var contents = mock(ContentStore.class);
        when(contents.latest(user, before.requestId())).thenReturn(Optional.of(new Content(UUID.randomUUID(), before.requestId(), 2, null, copy.withCaption("나중 캡션"), List.of(), true, List.of(), 0L, null, Content.Origin.EDIT, null, null, null)));
        when(contents.nextVersion(user, before.requestId())).thenReturn(3);
        var work = new UnitOfWork() { public <T> T locked(UserId u, String scope, Supplier<T> action) { return action.get(); } };
        UUID restored = UUID.randomUUID();
        assertThat(new RestoreVersion(versions, contents, () -> restored, work).restore(user, id).version()).isEqualTo(3);
        verify(contents).insert(user, restored, before.requestId(), 3, null, copy, before.cardPaths(), List.of(), 0L, plan, true, Content.Origin.RESTORE, "v1(으)로 되돌림", null, List.of());
    }
    class FakeVersions extends ContentVersions {
        CopyResult savedCopy; PhotoPlan savedPlan;
        FakeVersions() { super(null, null, null, null, null, null, null, null, null, null); }
        @Override Content find(UserId user, UUID id) { return before; }
        @Override Source source(UserId user, Content c) {
            var ctx = Samples.ctx();
            var assets = List.of(new AdPhoto(photo, Samples.BRAND_ID, Samples.PRODUCT_ID, AdPhoto.Kind.PRODUCT, "a", "image/jpeg", "a"),
                    new AdPhoto(nextPhoto, Samples.BRAND_ID, Samples.PRODUCT_ID, AdPhoto.Kind.SCENE, "b", "image/jpeg", "b"),
                    new AdPhoto(replacement, Samples.BRAND_ID, Samples.PRODUCT_ID, AdPhoto.Kind.SCENE, "c", "image/jpeg", "c"));
            return new Source(Samples.brief(TemplateType.MIXED), new AdContext(ctx.brand(), ctx.product(), ctx.facts(), assets));
        }
        @Override Saved save(UserId user, Content prev, Source src, CopyResult copy, List<ReviewRound> reviews, List<LlmUsage> usages, Content.Origin origin, String note, PhotoPlan plan) {
            savedCopy = copy; savedPlan = plan; return new Saved(UUID.randomUUID(), 2);
        }
    }
}
