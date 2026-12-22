package app.adcheck.page.adapter.out.ai;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import app.adcheck.catalog.application.api.ProductSheet;
import app.adcheck.page.application.BlogPhotos;
import app.adcheck.page.application.port.PageWriterAi;
import app.adcheck.page.domain.Block;
import app.adcheck.page.domain.BlockType;
import app.adcheck.page.domain.Finding;
import app.adcheck.page.domain.PageDraft;
import app.adcheck.page.domain.PageKind;
import app.adcheck.page.domain.PageOptions;
import app.adcheck.page.domain.Section;
import app.adcheck.page.domain.SectionKind;
import app.adcheck.platform.ai.LlmClient;
import app.adcheck.platform.ai.LlmJson;

/**
 * PageWriterAi 구현. AI 답(JSON)을 글 값으로 옮기기만 한다.
 * 호출이 실패하면 LlmException이 실패한 시도의 사용량 줄을 지닌 채 올라간다 (completeRecorded). 답을 읽지 못한 실패는 이번 답까지의 줄을 지닌다 (LlmJson.parse).
 * 답을 믿을지는 여기서 정하지 않는다: 사실 잠금과 규칙 검수가 application·domain에서 걸러 낸다.
 */
@Component
public class PageWriter implements PageWriterAi {

	private record WriteDto(String title, List<SectionDto> sections) {
	}

	private record SectionDto(String kind, String heading, String sceneQuery, List<BlockDto> blocks) {
	}

	private record BlockDto(String type, String text, List<String> factIds) {
	}

	private record RepairDto(List<FixDto> blocks) {
	}

	private record FixDto(Integer sectionIndex, Integer blockIndex, String text, List<String> factIds) {
	}

	private record ReviewDto(List<RemarkDto> findings) {
	}

	private record RemarkDto(String sentence, String problem) {
	}

	private final LlmClient llm;
	private final PagePrompts prompts;
	private final JsonMapper mapper;

	public PageWriter(LlmClient llm, PagePrompts prompts, JsonMapper mapper) {
		this.llm = llm;
		this.prompts = prompts;
		this.mapper = mapper;
	}

	@Override
	public Written write(PageKind kind, ProductSheet context, PageOptions options) {
		var res = llm.completeRecorded(prompts.write(kind, context, options));
		WriteDto dto = LlmJson.parse(mapper, res, WriteDto.class);
		var sections = new ArrayList<Section>();
		for (SectionDto s : orEmpty(dto.sections())) {
			if (s == null) continue;
			var blocks = orEmpty(s.blocks()).stream().filter(b -> b != null && b.text() != null && !b.text().isBlank())
					.map(b -> new Block(BlockType.read(b.type()), b.text(), b.factIds())).toList();
			String scene = kind.rendered() ? null : BlogPhotos.scene(s.sceneQuery(), context.brand().name(), context.product().name());
			sections.add(new Section(SectionKind.read(s.kind(), kind, options.category()), s.heading(), null, blocks, scene, null));
		}
		return new Written(new PageDraft(dto.title(), sections), res.usages());
	}

	@Override
	public Repaired repair(ProductSheet context, PageDraft draft, List<Finding> failed) {
		var res = llm.completeRecorded(prompts.repair(context, draft, failed));
		RepairDto dto = LlmJson.parse(mapper, res, RepairDto.class);
		var fixes = new ArrayList<Fix>();
		for (FixDto f : orEmpty(dto.blocks())) {
			if (f == null || f.sectionIndex() == null || f.blockIndex() == null || f.text() == null || f.text().isBlank()) continue;
			// 블록 모양(문단·목록)은 원래 것을 지킨다
			draft.block(f.sectionIndex(), f.blockIndex()).ifPresent(old -> fixes.add(new Fix(f.sectionIndex(), f.blockIndex(),
					new Block(old.type(), f.text(), f.factIds()))));
		}
		return new Repaired(fixes, res.usages());
	}

	@Override
	public Reviewed review(ProductSheet context, PageDraft draft) {
		var res = llm.completeRecorded(prompts.review(context, draft));
		ReviewDto dto = LlmJson.parse(mapper, res, ReviewDto.class);
		return new Reviewed(orEmpty(dto.findings()).stream().filter(r -> r != null).map(r -> new Remark(r.sentence(), r.problem())).toList(),
				res.usages());
	}

	private static <T> List<T> orEmpty(List<T> list) {
		return list == null ? List.of() : list;
	}
}
