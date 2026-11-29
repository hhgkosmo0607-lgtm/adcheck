package app.adcheck.ad.domain;

import static org.assertj.core.api.Assertions.*;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import app.adcheck.ad.domain.brief.BriefAssembly;
import app.adcheck.ad.domain.context.*;
import app.adcheck.ad.domain.look.*;
import app.adcheck.ad.domain.photo.PhotoSelection;
import app.adcheck.shared.domain.ProductSpecs;
import app.adcheck.shared.domain.error.BadRequestException;
import app.adcheck.support.Samples;
import tools.jackson.databind.json.JsonMapper;

/** 혼합형 조합·자료·저장·편집 규격을 실제 브리프 조립으로 확인한다. */
class MixedFlowTest {
    static CreativeEvidence.Review review() { return new CreativeEvidence.Review(Samples.PRODUCT_ID, "가볍고 쓰기 편해요", "https://example.com/review", true); }
    static CreativeEvidence.Offer offer(LocalDate end) { return new CreativeEvidence.Offer(Samples.PRODUCT_ID, 29000L, 19000L, end.minusDays(1), end, "조건 없음", "https://example.com/offer", "https://example.com/shop", true); }
    static Look look(AdExtras extras) { return new Look(null, null, null, null, null, null, null, null, extras); }
    static BriefAssembly input(Look look, AdSubject subject) {
        return new BriefAssembly(Samples.PRODUCT_ID, "", Goal.PURCHASE, TemplateType.MIXED, "fact_01", null, null, look, Genre.GOODS, null, Samples.BRAND_ID, subject);
    }
    @Test void allTwentyFourCombinationsComputeCountAndOrderAndKeepEvidence() {
        for (int facts : new int[]{1, 3, 5}) for (boolean scene : new boolean[]{false, true})
            for (boolean review : new boolean[]{false, true}) for (boolean offer : new boolean[]{false, true}) {
                var extras = new AdExtras(review ? review() : null, offer ? offer(LocalDate.now().plusDays(2)) : null);
                var factList = java.util.stream.IntStream.rangeClosed(1, facts).mapToObj(i -> new AdFact(null, "fact_%02d".formatted(i), "특징 " + i, "등록 자료")).toList();
                var photo = new AdPhoto(UUID.randomUUID(), Samples.BRAND_ID, Samples.PRODUCT_ID, AdPhoto.Kind.SCENE, "scene", "image/jpeg", "scene");
                var ctx = new AdContext(Samples.brand(), Samples.product(), factList, scene ? List.of(photo) : List.of());
                var draft = input(look(extras), null).productDraft(null, ctx.product(), ctx, java.time.LocalDate.of(2026, 10, 22));
                var single = new AdSubject(AdSubject.Mode.PRODUCTS, null, null, List.of(Samples.PRODUCT_ID), List.of());
                var subjectDraft = input(look(extras), single).subjectDraft(ctx, java.time.LocalDate.of(2026, 10, 22));
                assertThat(subjectDraft.cardCount()).isEqualTo(draft.cardCount());
                assertThat(subjectDraft.mixedLayout()).isEqualTo(draft.mixedLayout());
                assertThat(draft.notes()).isEmpty();
                assertThat(draft.mixedLayout().features()).isEqualTo(Math.min(3, facts));
                // 예시 제품에는 상세 정보가 없어 상세 카드는 늘 빠진다
                // 사진이 3장보다 적어 글 없는 사진 카드도 빠진다
                assertThat(draft.mixedLayout().omitted()).hasSize((scene ? 0 : 1) + 1 + (review ? 0 : 1) + (offer ? 0 : 1) + 1);
                var b = draft.toBuilder(); b.evidence = List.of("fact_01");
                var brief = b.build().toBrief();
                assertThat(brief.specs()).hasSize(2 + Math.min(3, facts) + (scene ? 1 : 0) + (review ? 1 : 0));
                assertThat(brief.specs().stream().filter(s -> s.role() == CardRole.BENEFIT)).hasSize(Math.min(3, facts));
                assertThat(brief.specs().stream().anyMatch(s -> s.role() == CardRole.SCENE)).isEqualTo(scene);
                assertThat(brief.specs().stream().anyMatch(s -> s.role() == CardRole.QUOTE)).isEqualTo(review);
                assertThat(brief.specs().getLast().role()).isEqualTo(offer ? CardRole.TERMS : CardRole.CTA);
                var applied = CreativeMaterials.applyLookForNew(ctx, brief.look(), null, LocalDate.now());
                assertThat(applied.facts()).hasSize(facts + (review ? 1 : 0) + (offer ? 1 : 0));
            }
    }
    /** 상세 정보 있음/없음 × 장면 있음/없음: 순서·장수·빠진 카드 이유, 브리프에 남는 상세 정보 사본 */
    @Test void specsAndSceneCombinationsPlaceSpecCardAfterScene() {
        var specs = new ProductSpecs(List.of(new ProductSpecs.SpecLine("용량", "350ml"), new ProductSpecs.SpecLine("무게", "320g")));
        var mapper = JsonMapper.builder().findAndAddModules().build();
        for (boolean scene : new boolean[]{false, true}) for (boolean hasSpecs : new boolean[]{false, true}) {
            var photo = new AdPhoto(UUID.randomUUID(), Samples.BRAND_ID, Samples.PRODUCT_ID, AdPhoto.Kind.SCENE, "scene", "image/jpeg", "scene");
            var product = Samples.product().withSpecs(hasSpecs ? specs : ProductSpecs.NONE);
            var ctx = new AdContext(Samples.brand(), product, Samples.facts(), scene ? List.of(photo) : List.of());
            var draft = input(Look.NONE, null).productDraft(null, product, ctx, java.time.LocalDate.of(2026, 10, 22));
            var roles = new java.util.ArrayList<>(List.of(CardRole.COVER, CardRole.BENEFIT, CardRole.BENEFIT));
            if (scene) roles.add(CardRole.SCENE);
            roles.add(CardRole.BENEFIT);
            if (hasSpecs) roles.add(CardRole.SPEC);
            roles.add(CardRole.CTA);
            var b = draft.toBuilder(); b.evidence = List.of("fact_01");
            var brief = mapper.readValue(mapper.writeValueAsString(b.build().toBrief()), Brief.class);
            assertThat(brief.specs()).extracting(CardSpec::role).containsExactlyElementsOf(roles);
            assertThat(draft.cardCount()).isEqualTo(roles.size()).isEqualTo(CardCount.forMixed(3, scene, hasSpecs, null).value());
            assertThat(brief.mixedLayout().specs()).isEqualTo(hasSpecs ? specs : ProductSpecs.NONE);
            var omitted = draft.mixedLayout().omitted().stream().filter(o -> o.role() == CardRole.SPEC).toList();
            if (hasSpecs) assertThat(omitted).isEmpty();
            else assertThat(omitted).singleElement().extracting(MixedLayout.Omitted::reason).isEqualTo("상세 정보가 없어 상세 카드는 빠져요");
        }
        // 상세 카드는 디테일 사진 자리. AI는 제목만 쓴다
        assertThat(MixedFlow.spec(CardRole.SPEC).photoKind()).isEqualTo(PhotoKind.DETAIL);
        assertThat(MixedFlow.spec(CardRole.SPEC).slots()).extracting(SlotSpec::name).containsExactly("title");
    }
    /** 룩북·소개·정보·사진을 섞은 순서와 장수 줄일 때 빼는 순서 (사진 카드는 상세 정보 다음에 빠진다) */
    @Test void mixedCarouselInterleavesPhotoAndInfoCards() {
        assertThat(MixedFlow.specs(3, true, true, true, null, null)).extracting(CardSpec::role).containsExactly(
                CardRole.COVER, CardRole.BENEFIT, CardRole.PHOTO, CardRole.BENEFIT, CardRole.SCENE, CardRole.BENEFIT, CardRole.SPEC, CardRole.CTA);
        var specs = MixedFlow.specs(3, true, true, true, null, null);
        assertThat(specs.get(1).photoKind()).isEqualTo(PhotoKind.DETAIL);
        assertThat(specs.get(2).slots()).isEmpty();
        assertThat(specs.get(3).photoKind()).as("정보형 특징은 사진 없이 글만").isNull();
        assertThat(CardRole.BENEFIT.bleedsAsFeature(3)).isTrue();
        assertThat(CardRole.BENEFIT.bleedsAsFeature(1)).isFalse();
        assertThat(MixedFlow.specs(3, true, true, true, null, 6)).extracting(CardSpec::role).containsExactly(
                CardRole.COVER, CardRole.BENEFIT, CardRole.PHOTO, CardRole.BENEFIT, CardRole.SCENE, CardRole.CTA);
        assertThat(MixedFlow.specs(3, true, true, true, null, 5)).extracting(CardSpec::role).containsExactly(
                CardRole.COVER, CardRole.BENEFIT, CardRole.BENEFIT, CardRole.SCENE, CardRole.CTA);
    }

    @Test void selectedCountsKeepOriginalOrderAndOmittedReasonsAndSpecsSnapshot() {
        var extras = new AdExtras(review(), offer(LocalDate.now().plusDays(2)));
        var specs = new ProductSpecs(List.of(new ProductSpecs.SpecLine("용량", "350ml")));
        var expected = List.of(
                List.of(CardRole.COVER, CardRole.BENEFIT, CardRole.TERMS),
                List.of(CardRole.COVER, CardRole.BENEFIT, CardRole.QUOTE, CardRole.TERMS),
                List.of(CardRole.COVER, CardRole.BENEFIT, CardRole.SCENE, CardRole.QUOTE, CardRole.TERMS),
                List.of(CardRole.COVER, CardRole.BENEFIT, CardRole.BENEFIT, CardRole.SCENE, CardRole.QUOTE, CardRole.TERMS),
                List.of(CardRole.COVER, CardRole.BENEFIT, CardRole.BENEFIT, CardRole.SCENE, CardRole.SPEC, CardRole.QUOTE, CardRole.TERMS),
                // 섞인 순서: 특징 1(소개) → 특징 2(정보) → 생활 장면 → 특징 3(룩북)
                List.of(CardRole.COVER, CardRole.BENEFIT, CardRole.BENEFIT, CardRole.SCENE, CardRole.BENEFIT, CardRole.SPEC, CardRole.QUOTE, CardRole.TERMS));
        for (int count = 3; count <= 8; count++) {
            assertThat(MixedFlow.specs(3, true, true, false, extras, count)).extracting(CardSpec::role).containsExactlyElementsOf(expected.get(count - 3));
            var layout = MixedLayout.resolve(List.of("fact_01", "fact_02", "fact_03"), true, specs, extras, count);
            assertThat(layout.specs()).isEqualTo(specs);
            assertThat(layout.omitted().stream().filter(o -> o.role() != CardRole.PHOTO).toList())
                    .hasSize(8 - count).allMatch(o -> o.reason().equals("고른 장수에 맞춰 뺐어요"));
            var b = input(look(extras), null).productDraft(null, Samples.product(), Samples.ctx(), java.time.LocalDate.of(2026, 10, 22)).toBuilder();
            b.mixedLayout = layout; b.cardCount = count; b.evidence = List.of("fact_01");
            assertThat(b.build().toBrief().specs()).isEqualTo(MixedFlow.specs(3, true, true, false, extras, count));
        }
        assertThat(MixedFlow.specs(3, true, true, false, extras, 8)).isEqualTo(MixedFlow.specs(3, true, true, false, extras, null));
        assertThat(MixedFlow.specs(3, false, false, false, null, 3)).extracting(CardSpec::role)
                .containsExactly(CardRole.COVER, CardRole.BENEFIT, CardRole.CTA);
    }

    @Test void mixedRangeAndReplyUseSelectedCount() {
        var ctx = Samples.ctx();
        var b = input(Look.NONE, null).productDraft(null, ctx.product(), ctx, java.time.LocalDate.of(2026, 10, 22)).toBuilder();
        for (int count : new int[]{2, 6}) {
            b.cardCount = count;
            assertThatThrownBy(() -> BriefAssembly.resolvePhotos(b.build(), ctx, java.time.LocalDate.of(2026, 10, 22)))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessage("지금 자료로는 혼합형을 3~5장으로 만들 수 있어요");
        }
        b.cardCount = 3;
        assertThat(BriefAssembly.resolvePhotos(b.build(), ctx, java.time.LocalDate.of(2026, 10, 22)).cardCount()).isEqualTo(3);
        var single = new AdSubject(AdSubject.Mode.PRODUCTS, null, null, List.of(Samples.PRODUCT_ID), List.of());
        var request = new BriefAssembly(Samples.PRODUCT_ID, "", Goal.PURCHASE, TemplateType.MIXED, "fact_01", null, null, Look.NONE, Genre.GOODS, 3, Samples.BRAND_ID, single);
        assertThat(request.subjectDraft(ctx, java.time.LocalDate.of(2026, 10, 22)).cardCount()).isEqualTo(3);
        assertThat(request.productDraft(null, ctx.product(), ctx, java.time.LocalDate.of(2026, 10, 22)).cardCount()).isEqualTo(3);
    }

    @Test void legacyLayoutJsonWithoutSpecsReadsAsEmpty() {
        var mapper = JsonMapper.builder().findAndAddModules().build();
        var legacy = mapper.readValue("{\"features\":2,\"scene\":true,\"omitted\":[]}", MixedLayout.class);
        assertThat(legacy.specs()).isEqualTo(ProductSpecs.NONE);
        assertThat(legacy.hasSpecs()).isFalse();
    }
    @Test void storedLayoutSurvivesDraftBuilderAndBriefJsonAndIgnoresNotes() {
        var draft = input(Look.NONE, null).productDraft(null, Samples.product(), Samples.ctx(), java.time.LocalDate.of(2026, 10, 22));
        var b = draft.toBuilder();
        b.evidence = List.of("fact_01");
        b.notes = List.of("사용자 참고 사항", "생활 장면 사진을 광고에 사용해요");
        b.cardCount = draft.cardCount();
        var mapper = JsonMapper.builder().findAndAddModules().build();
        var saved = mapper.readValue(mapper.writeValueAsString(b.build()), BriefDraft.class);
        assertThat(saved.mixedLayout()).isEqualTo(draft.mixedLayout());
        var brief = mapper.readValue(mapper.writeValueAsString(saved.toBrief()), Brief.class);
        assertThat(brief.mixedLayout()).isEqualTo(draft.mixedLayout());
        assertThat(brief.specs()).hasSize(5);
        assertThat(brief.specs()).noneMatch(spec -> spec.role() == CardRole.SCENE);
        var oldJson = mapper.readTree(mapper.writeValueAsString(brief));
        ((tools.jackson.databind.node.ObjectNode) oldJson).remove("mixedLayout");
        var legacy = mapper.readValue(oldJson.toString(), Brief.class);
        assertThat(legacy.mixedLayout()).isNull();
        assertThat(legacy.specs()).hasSize(3);
        var oldDraft = mapper.readTree(mapper.writeValueAsString(saved));
        ((tools.jackson.databind.node.ObjectNode) oldDraft).remove("mixedLayout");
        assertThat(mapper.readValue(oldDraft.toString(), BriefDraft.class).mixedLayout()).isNull();
    }

    @Test void rejectsTopicMultipleProductsAndLegacyChoice() {
        var topic = new AdSubject(AdSubject.Mode.TOPIC, "주제", "자료", List.of(), List.of());
        var group = new AdSubject(AdSubject.Mode.PRODUCTS, null, null, List.of(Samples.PRODUCT_ID, UUID.randomUUID()), List.of());
        for (var subject : List.of(topic, group)) assertThatThrownBy(() -> input(Look.NONE, subject).validateCreative(Samples.ctx(), LocalDate.now())).hasMessageContaining("제품 하나");
        var choice = new CreativeChoice("choice-v1", CreativeChoice.Direction.PHOTO, Set.of(CreativeChoice.Preference.FLOW), CreativeChoice.Layout.PHOTO_FIRST);
        assertThatThrownBy(() -> input(new Look(null, null, null, null, null, null, null, choice), null).validateCreative(Samples.ctx(), LocalDate.now())).hasMessageContaining("예시 선택");
    }
    @Test void reusesApprovalLengthProductAndExpiredOfferChecks() {
        assertThatThrownBy(() -> new CreativeEvidence.Review(Samples.PRODUCT_ID, "후기", "https://example.com", false)).hasMessageContaining("확인");
        assertThatThrownBy(() -> new AdExtras(new CreativeEvidence.Review(Samples.PRODUCT_ID, "가".repeat(121), "https://example.com", true), null)).hasMessageContaining("120");
        var look = look(new AdExtras(review(), offer(LocalDate.now().minusDays(2))));
        assertThatThrownBy(() -> input(look, null).validateCreative(Samples.ctx(), LocalDate.now())).hasMessageContaining("끝난 혜택");
        assertThat(CreativeMaterials.applyLook(Samples.ctx(), look, null, LocalDate.now()).facts()).hasSize(Samples.facts().size() + 2);
        var other = new CreativeEvidence.Review(UUID.randomUUID(), "실제 후기", "https://example.com", true);
        assertThatThrownBy(() -> input(look(new AdExtras(other, null)), null).validateCreative(Samples.ctx(), LocalDate.now())).hasMessageContaining("해당 제품 하나");
    }
    @Test void jsonRoundTripAndEditedCopyKeepRolesLimitsAndExtras() {
        var look = look(new AdExtras(review(), offer(LocalDate.now().plusDays(2))));
        var mapper = JsonMapper.builder().findAndAddModules().build();
        var copy = mapper.readValue(mapper.writeValueAsString(look), Look.class);
        assertThat(copy).isEqualTo(look);
        var specs = MixedFlow.specs(1, true, false, false, copy.extras(), null);
        var cards = java.util.stream.IntStream.range(0, specs.size()).mapToObj(i -> new CardCopy(i + 1, specs.get(i).role(), specs.get(i).photoKind(), List.of())).toList();
        var result = new CopyResult(TemplateType.MIXED, cards, "캡션", List.of());
        assertThat(result.withCards(cards).specs()).isEqualTo(specs);
        assertThat(result.withCaption("고친 캡션").specs()).isEqualTo(specs);
        var photos = List.of(new AdPhoto(UUID.randomUUID(), Samples.BRAND_ID, Samples.PRODUCT_ID, AdPhoto.Kind.SCENE, "scene", "image/jpeg", "scene"));
        var plan = new PhotoSelection(result, photos).forMixed();
        // 사진이 한 장뿐이면 맨 앞 사진이라 표지에 쓰고, 한 번만 쓰므로 장면 카드는 비운다
        assertThat(plan.cards()).containsOnlyKeys(1);
        assertThat(plan.cards().values()).doesNotHaveDuplicates();
    }
    @Test void scenePhotoEditsRejectWrongKindAndAlreadyUsedPhoto() {
        var specs = MixedFlow.specs(1, true, false, false, null, null);
        var cards = java.util.stream.IntStream.range(0, specs.size()).mapToObj(i -> new CardCopy(i + 1, specs.get(i).role(), specs.get(i).photoKind(), List.of())).toList();
        var copy = new CopyResult(TemplateType.MIXED, cards, "캡션", List.of());
        var scene = new AdPhoto(UUID.randomUUID(), Samples.BRAND_ID, Samples.PRODUCT_ID, AdPhoto.Kind.SCENE, "scene", "image/jpeg", "scene");
        var product = new AdPhoto(UUID.randomUUID(), Samples.BRAND_ID, Samples.PRODUCT_ID, AdPhoto.Kind.PRODUCT, "product", "image/jpeg", "product");
        var plan = new app.adcheck.ad.domain.photo.PhotoPlan(java.util.Map.of(1, product.id()), List.of(), false, null);
        assertThat(plan.replaceable(copy, 3, scene)).isTrue();
        assertThat(plan.replaceable(copy, 3, product)).isFalse();
        assertThat(plan.replaceable(copy, 2, product)).isFalse();
    }
    /** 특징 카드마다 서로 다른 사실을 코드가 정한다: 핵심 사실이 먼저, 장수를 줄이면 앞에서부터. 예전 구성은 정하지 않는다 */
    @Test void featureFactsAreAssignedPerCardWithKeyFactFirst() {
        var layout = MixedLayout.resolve(List.of("fact_01", "fact_02", "fact_03", "fact_04"), false, ProductSpecs.NONE, null);
        assertThat(layout.featureFacts("fact_03", 3)).containsExactly("fact_03", "fact_01", "fact_02");
        assertThat(layout.featureFacts("없는 번호", 2)).containsExactly("fact_01", "fact_02");
        assertThat(new MixedFlow(mixedBrief(layout, "fact_03", null)).featureFacts()).containsExactly(
                java.util.Map.entry(2, "fact_03"), java.util.Map.entry(3, "fact_01"), java.util.Map.entry(4, "fact_02"));
        // 4장: 특징 3·2가 빠져 특징 1장만 남는다
        assertThat(new MixedFlow(mixedBrief(layout, "fact_03", 3)).featureFacts()).containsExactly(java.util.Map.entry(2, "fact_03"));
        var mapper = JsonMapper.builder().findAndAddModules().build();
        assertThat(mapper.readValue(mapper.writeValueAsString(layout), MixedLayout.class)).isEqualTo(layout);
        var legacy = mapper.readValue("{\"features\":2,\"scene\":false,\"omitted\":[]}", MixedLayout.class);
        assertThat(legacy.facts()).isEmpty();
        assertThat(new MixedFlow(mixedBrief(legacy, "fact_01", null)).featureFacts()).isEmpty();
    }
    /** 정해 준 사실을 쓴 카드는 근거 번호를 그 사실 하나로 좁히고, 안 쓴 카드만 문제로 남긴다 */
    @Test void featureCardsAreNarrowedOrFlaggedByAssignedFact() {
        var brief = mixedBrief(MixedLayout.resolve(List.of("fact_01", "fact_02", "fact_03"), false, ProductSpecs.NONE, null), "fact_01", null);
        var copy = mixedCopy(brief, List.of(List.of("fact_01", "fact_02"), List.of("fact_01", "fact_02"), List.of("fact_01")));
        var kept = new MixedFlow(brief).keepFeatureFacts(copy);
        assertThat(kept.cards().get(1).slot("body").factIds()).containsExactly("fact_01");
        assertThat(kept.cards().get(1).slot("title").factIds()).containsExactly("fact_01");
        assertThat(kept.cards().get(2).slot("body").factIds()).containsExactly("fact_02");
        assertThat(kept.cards().get(2).slot("title").factIds()).isEmpty();
        // 4번 카드는 fact_03을 안 썼다: 바꿔 달지 않고 검사가 그 카드만 잡는다
        assertThat(kept.cards().get(3)).isEqualTo(copy.cards().get(3));
        assertThat(new MixedFlow(brief).validate(kept)).singleElement()
                .satisfies(p -> { assertThat(p.card()).isEqualTo(4); assertThat(p.reason()).contains("fact_03"); });
        // 예전 브리프는 겹침 규칙으로 본다
        var legacy = mixedBrief(new MixedLayout(3, false, null, null, null), "fact_01", null);
        assertThat(new MixedFlow(legacy).keepFeatureFacts(copy)).isEqualTo(copy);
        assertThat(new MixedFlow(legacy).validate(copy)).extracting(p -> p.card()).containsExactly(2, 3, 4);
    }
    static Brief mixedBrief(MixedLayout layout, String key, Integer count) {
        return Samples.createBrief(Samples.BRAND_ID, Samples.PRODUCT_ID, Goal.PURCHASE, TemplateType.MIXED, "핵심", key, List.of(key), null, null,
                List.of(), Look.NONE, Genre.GOODS, count, null, layout);
    }
    /** 특징 카드 제목에는 첫 사실, 본문에는 받은 사실 번호를 붙인 문안 */
    static CopyResult mixedCopy(Brief brief, List<List<String>> bodies) {
        var specs = brief.specs();
        var cards = new java.util.ArrayList<CardCopy>();
        int feature = 0;
        for (int i = 0; i < specs.size(); i++) {
            var role = specs.get(i).role();
            var ids = role == CardRole.BENEFIT ? bodies.get(feature++) : List.<String>of();
            cards.add(new CardCopy(i + 1, role, null, List.of(new SlotCopy("title", "제목", ids.isEmpty() ? List.of() : List.of(ids.getFirst()), false),
                    new SlotCopy("body", "본문", ids, false))));
        }
        return new CopyResult(TemplateType.MIXED, cards, "캡션", List.of());
    }
    @Test void genreDefaultsAndDesignPolicy() {
        for (var genre : List.of(Genre.GOODS, Genre.FASHION, Genre.BEAUTY)) assertThat(genre.template()).isEqualTo(TemplateType.MIXED);
        assertThat(Genre.APP.template()).isEqualTo(TemplateType.APP_SHOWCASE);
        assertThat(TemplateType.MIXED.aiDesign()).isFalse();
    }
}
