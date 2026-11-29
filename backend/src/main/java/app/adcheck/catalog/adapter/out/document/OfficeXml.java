package app.adcheck.catalog.adapter.out.document;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import app.adcheck.catalog.domain.DocumentFacts.Page;

/**
 * 오피스 문서(DOCX·PPTX·XLSX)는 XML을 담은 zip이다. 필요한 XML만 꺼내 글자만 읽는다 (서식·그림은 보지 않는다).
 * 바깥 파일을 끌어오는 XML 기능(DTD·외부 엔티티)은 끄고, 압축을 푼 크기에 한도를 둔다.
 */
final class OfficeXml {

	/** 압축을 푼 XML 하나의 한도와 전체 한도 (압축 폭탄 막기) */
	private static final int MAX_ENTRY = 40 * 1024 * 1024;
	private static final long MAX_TOTAL = 120L * 1024 * 1024;
	/** 시트 하나에서 읽는 글자 수 */
	private static final int MAX_SHEET_CHARS = 60_000;
	private static final String CELL_GAP = " | ";
	private static final Pattern SLIDE = Pattern.compile("ppt/slides/slide(\\d+)\\.xml");

	private OfficeXml() {
	}

	/** 본문 전체를 문단마다 한 줄로 */
	static String docx(byte[] bytes) throws IOException, XMLStreamException {
		byte[] body = entries(bytes, "word/document.xml"::equals).get("word/document.xml");
		if (body == null) throw new IOException("word/document.xml 없음");
		return paragraphs(body);
	}

	/** 슬라이드 번호 순서대로. 발표자 메모는 읽지 않는다 */
	static List<Page> pptx(byte[] bytes) throws IOException, XMLStreamException {
		var slides = entries(bytes, name -> SLIDE.matcher(name).matches());
		var names = new ArrayList<>(slides.keySet());
		names.sort(Comparator.comparingInt(OfficeXml::slideNumber));
		var out = new ArrayList<Page>();
		for (int i = 0; i < names.size(); i++) out.add(new Page("슬라이드 " + (i + 1), paragraphs(slides.get(names.get(i)))));
		return out;
	}

	/** 시트마다 한 쪽. 줄은 칸을 " | "로 이어 한 줄로 */
	static List<Page> xlsx(byte[] bytes) throws IOException, XMLStreamException {
		var files = entries(bytes, name -> name.equals("xl/workbook.xml") || name.equals("xl/_rels/workbook.xml.rels")
				|| name.equals("xl/sharedStrings.xml") || name.startsWith("xl/worksheets/"));
		byte[] workbook = files.get("xl/workbook.xml");
		if (workbook == null) throw new IOException("xl/workbook.xml 없음");
		List<String> shared = files.containsKey("xl/sharedStrings.xml") ? sharedStrings(files.get("xl/sharedStrings.xml")) : List.of();
		Map<String, String> targets = files.containsKey("xl/_rels/workbook.xml.rels") ? relations(files.get("xl/_rels/workbook.xml.rels")) : Map.of();
		var out = new ArrayList<Page>();
		for (var sheet : sheets(workbook).entrySet()) {
			String target = targets.getOrDefault(sheet.getValue(), "");
			String path = target.startsWith("/") ? target.substring(1) : "xl/" + target;
			byte[] xml = files.get(path);
			out.add(new Page("시트 " + sheet.getKey(), xml == null ? "" : rows(xml, shared)));
		}
		return out;
	}

	private static int slideNumber(String name) {
		Matcher m = SLIDE.matcher(name);
		return m.matches() ? Integer.parseInt(m.group(1)) : 0;
	}

	/** 문단(p)마다 그 안의 글자(t)를 이어 한 줄로. 워드와 파워포인트가 이름공간만 다르고 같은 모양이다 */
	private static String paragraphs(byte[] xml) throws XMLStreamException {
		var out = new StringBuilder();
		var line = new StringBuilder();
		XMLStreamReader r = safeFactory().createXMLStreamReader(new ByteArrayInputStream(xml));
		boolean inText = false;
		while (r.hasNext()) {
			int event = r.next();
			if (event == XMLStreamConstants.START_ELEMENT) {
				String name = r.getLocalName();
				if (name.equals("t")) inText = true;
				else if (name.equals("tab") || name.equals("br") || name.equals("tc")) line.append(' ');
			} else if (event == XMLStreamConstants.CHARACTERS && inText) {
				line.append(r.getText());
			} else if (event == XMLStreamConstants.END_ELEMENT) {
				String name = r.getLocalName();
				if (name.equals("t")) inText = false;
				else if (name.equals("p")) {
					if (!line.toString().isBlank()) out.append(line).append('\n');
					line.setLength(0);
				}
			}
		}
		return out.toString();
	}

	/** 공유 문자열 표: si 하나가 문자열 하나 (서식 조각 t를 잇는다) */
	private static List<String> sharedStrings(byte[] xml) throws XMLStreamException {
		var out = new ArrayList<String>();
		var current = new StringBuilder();
		XMLStreamReader r = safeFactory().createXMLStreamReader(new ByteArrayInputStream(xml));
		boolean inText = false;
		boolean phonetic = false;
		while (r.hasNext()) {
			int event = r.next();
			if (event == XMLStreamConstants.START_ELEMENT) {
				if (r.getLocalName().equals("rPh")) phonetic = true; // 읽는 법(후리가나)은 뺀다
				else if (r.getLocalName().equals("t")) inText = !phonetic;
			} else if (event == XMLStreamConstants.CHARACTERS && inText) {
				current.append(r.getText());
			} else if (event == XMLStreamConstants.END_ELEMENT) {
				String name = r.getLocalName();
				if (name.equals("t")) inText = false;
				else if (name.equals("rPh")) phonetic = false;
				else if (name.equals("si")) {
					out.add(current.toString());
					current.setLength(0);
				}
			}
		}
		return out;
	}

	/** 시트 이름 → 관계 ID (통합 문서에 적힌 순서대로) */
	private static Map<String, String> sheets(byte[] xml) throws XMLStreamException {
		var out = new LinkedHashMap<String, String>();
		XMLStreamReader r = safeFactory().createXMLStreamReader(new ByteArrayInputStream(xml));
		while (r.hasNext()) {
			if (r.next() == XMLStreamConstants.START_ELEMENT && r.getLocalName().equals("sheet")) {
				String id = null;
				for (int i = 0; i < r.getAttributeCount(); i++) {
					if (r.getAttributeLocalName(i).equals("id") && r.getAttributePrefix(i) != null && !r.getAttributePrefix(i).isEmpty()) id = r.getAttributeValue(i);
				}
				out.put(String.valueOf(r.getAttributeValue(null, "name")), id == null ? "" : id);
			}
		}
		return out;
	}

	/** 관계 ID → 파일 위치 */
	private static Map<String, String> relations(byte[] xml) throws XMLStreamException {
		var out = new HashMap<String, String>();
		XMLStreamReader r = safeFactory().createXMLStreamReader(new ByteArrayInputStream(xml));
		while (r.hasNext()) {
			if (r.next() == XMLStreamConstants.START_ELEMENT && r.getLocalName().equals("Relationship"))
				out.put(r.getAttributeValue(null, "Id"), r.getAttributeValue(null, "Target"));
		}
		return out;
	}

	/** 시트의 줄: 칸의 값(공유 문자열·바로 적은 글·숫자)을 " | "로 잇는다. 수식은 저장된 계산 결과를 읽는다 */
	private static String rows(byte[] xml, List<String> shared) throws XMLStreamException {
		var out = new StringBuilder();
		var cells = new ArrayList<String>();
		var value = new StringBuilder();
		String type = "";
		boolean inValue = false;
		int rowChars = 0;
		XMLStreamReader r = safeFactory().createXMLStreamReader(new ByteArrayInputStream(xml));
		while (r.hasNext() && out.length() < MAX_SHEET_CHARS) {
			int event = r.next();
			if (event == XMLStreamConstants.START_ELEMENT) {
				String name = r.getLocalName();
				if (name.equals("c")) {
					type = String.valueOf(r.getAttributeValue(null, "t"));
					value.setLength(0);
				} else if (name.equals("v") || name.equals("t")) inValue = true;
			} else if (event == XMLStreamConstants.CHARACTERS && inValue) {
				value.append(r.getText());
			} else if (event == XMLStreamConstants.END_ELEMENT) {
				String name = r.getLocalName();
				if (name.equals("v") || name.equals("t")) inValue = false;
				else if (name.equals("c")) {
					String text = value.toString().strip();
					if (type.equals("s") && !text.isEmpty()) text = sharedAt(shared, text);
					// 칸마다 남은 글자 수만큼만 담는다. 긴 공유 문자열을 칸 수천 개가 가리키면 한 줄이 기가바이트로 불어난다
					int room = MAX_SHEET_CHARS - out.length() - rowChars;
					if (!text.isEmpty() && room > 0) {
						if (text.length() > room) text = text.substring(0, room);
						cells.add(text);
						rowChars += text.length() + CELL_GAP.length();
					}
				} else if (name.equals("row")) {
					if (!cells.isEmpty()) out.append(String.join(CELL_GAP, cells)).append('\n');
					cells.clear();
					rowChars = 0;
				}
			}
		}
		return out.toString();
	}

	private static String sharedAt(List<String> shared, String index) {
		try {
			int at = Integer.parseInt(index);
			return at >= 0 && at < shared.size() ? shared.get(at).strip() : "";
		} catch (NumberFormatException e) {
			return "";
		}
	}

	/** zip에서 필요한 파일만 꺼낸다 */
	private static Map<String, byte[]> entries(byte[] bytes, Predicate<String> wanted) throws IOException {
		var out = new LinkedHashMap<String, byte[]>();
		long total = 0;
		try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
			boolean any = false;
			for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
				any = true;
				if (entry.isDirectory() || !wanted.test(entry.getName())) continue;
				var buffer = new ByteArrayOutputStream();
				byte[] chunk = new byte[8192];
				for (int n = zip.read(chunk); n >= 0; n = zip.read(chunk)) {
					buffer.write(chunk, 0, n);
					total += n;
					if (buffer.size() > MAX_ENTRY || total > MAX_TOTAL) throw new IOException("압축을 푼 크기가 한도를 넘음");
				}
				out.put(entry.getName(), buffer.toByteArray());
			}
			if (!any) throw new IOException("zip 형식이 아님");
		}
		return out;
	}

	private static XMLInputFactory safeFactory() {
		XMLInputFactory factory = XMLInputFactory.newFactory();
		factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
		factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
		factory.setProperty(XMLInputFactory.IS_NAMESPACE_AWARE, true);
		factory.setProperty(XMLInputFactory.IS_COALESCING, true);
		return factory;
	}
}
