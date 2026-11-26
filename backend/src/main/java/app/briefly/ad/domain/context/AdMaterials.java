package app.briefly.ad.domain.context;

import java.util.ArrayList;
import java.util.List;

import app.briefly.ad.domain.AdSubject;

/** 제품별 원본 재료. 광고 구성은 조립할 때만 적용한다. */
public record AdMaterials(AdBrand brand, List<ProductMaterials> products, List<AdPhoto> assets) {
	public AdMaterials {
		products = List.copyOf(products);
		assets = List.copyOf(assets);
	}

	public record ProductMaterials(AdProduct product, List<AdFact> facts, List<AdPhoto> assets) {
		public ProductMaterials {
			facts = List.copyOf(facts);
			assets = List.copyOf(assets);
		}
	}

	public AdContext assemble(AdSubject subject) {
		var facts = new ArrayList<AdFact>();
		var photos = new ArrayList<AdPhoto>();
		for (int i = 0; i < products.size(); i++) {
			var material = products.get(i);
			String prefix = subject.grouped() || subject.mode() == AdSubject.Mode.TOPIC ? subject.prefix(i) : "";
			for (var fact : material.facts())
				facts.add(new AdFact(fact.id(), prefix + fact.code(), fact.content(), fact.evidence()));
			photos.addAll(material.assets());
		}
		if (subject.mode() == AdSubject.Mode.TOPIC)
			facts.add(new AdFact(null, "topic_01", subject.content(), "사용자가 제공한 주제 자료 (게시 전 확인 필요)"));
		photos.addAll(assets);
		return new AdContext(brand, subject.singleProduct() ? products.getFirst().product() : null, facts, photos,
				products.stream().map(ProductMaterials::product).toList());
	}
}
