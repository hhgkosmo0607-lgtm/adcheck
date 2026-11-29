package app.adcheck.catalog.adapter.out.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

import app.adcheck.catalog.application.port.DocumentReader;
import app.adcheck.catalog.domain.DocumentFacts.Page;

/** 형식별 글 뽑기. 견본 파일은 테스트가 직접 만든다 (오피스 문서는 XML을 담은 zip). */
class OfficeDocumentReaderTest {

	private final OfficeDocumentReader reader = new OfficeDocumentReader();

	@Test
	void textAndMarkdownAreOnePageWithCleanedLines() {
		var text = reader.read("메모.txt", "﻿보온   12시간\n\n\t무게 280g  \n".getBytes(StandardCharsets.UTF_8));
		assertThat(text.pages()).containsExactly(new Page("본문", "보온 12시간\n무게 280g"));
		assertThat(text.totalPages()).isEqualTo(1);
		assertThat(reader.read("README.MD", "# 제목\n정가 29,000원".getBytes(StandardCharsets.UTF_8)).pages().getFirst().text())
				.isEqualTo("# 제목\n정가 29,000원");
		// 예전 한글 윈도우 인코딩도 읽는다
		assertThat(reader.read("옛.txt", "보온 12시간".getBytes(Charset.forName("x-windows-949"))).pages().getFirst().text()).isEqualTo("보온 12시간");
	}

	@Test
	void longTextIsSplitIntoNumberedParts() {
		var text = reader.read("긴 글.txt", ("가나다라마바사아자차 ".repeat(100) + "\n").repeat(12).getBytes(StandardCharsets.UTF_8));
		assertThat(text.pages()).hasSizeGreaterThan(1);
		assertThat(text.pages().getFirst().locator()).isEqualTo("본문 1/" + text.pages().size());
		assertThat(text.pages()).allSatisfy(p -> assertThat(p.text().length()).isLessThanOrEqualTo(OfficeDocumentReader.PART_CHARS));
	}

	@Test
	void pdfIsReadPageByPageAndPagesWithoutTextBecomeImages() throws Exception {
		var text = reader.read("spec.pdf", pdf("Warm for 12 hours", "", "Price 29,000 KRW"));
		assertThat(text.pages()).containsExactly(new Page("1쪽", "Warm for 12 hours"), new Page("3쪽", "Price 29,000 KRW"));
		// 글이 없는 쪽은 스캔으로 보고 그림으로 넘긴다 (글자 읽기는 AI)
		assertThat(text.scans()).singleElement().satisfies(scan -> {
			assertThat(scan.locator()).isEqualTo("2쪽");
			assertThat(scan.contentType()).isEqualTo("image/png");
			assertThat(javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(scan.image())).getWidth()).isGreaterThan(1000);
		});
		assertThat(text.totalPages()).isEqualTo(3);
	}

	@Test
	void scannedPdfAndPhotoFilesAreReturnedAsImages() throws Exception {
		var scanned = reader.read("스캔.pdf", pdf("", ""));
		assertThat(scanned.pages()).isEmpty();
		assertThat(scanned.scans()).extracting(DocumentReader.Scan::locator).containsExactly("1쪽", "2쪽");
		byte[] photo = { 1, 2, 3 };
		var label = reader.read("라벨.JPG", photo);
		assertThat(label.pages()).isEmpty();
		assertThat(label.scans()).singleElement().satisfies(scan -> {
			assertThat(scan.locator()).isEqualTo("사진");
			assertThat(scan.image()).isEqualTo(photo);
			assertThat(scan.contentType()).isEqualTo("image/jpeg");
		});
		assertThat(label.totalPages()).isEqualTo(1);
	}

	@Test
	void docxParagraphsAndTableCellsBecomeLines() throws Exception {
		String body = """
				<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>
				<w:p><w:r><w:t>온기로 텀블러 </w:t></w:r><w:r><w:t>소개</w:t></w:r></w:p>
				<w:p><w:r><w:t>보온 유지 시간: 24시간</w:t></w:r></w:p>
				<w:tbl><w:tr><w:tc><w:p><w:r><w:t>무게</w:t></w:r></w:p></w:tc><w:tc><w:p><w:r><w:t>280g</w:t></w:r></w:p></w:tc></w:tr></w:tbl>
				<w:p></w:p>
				</w:body></w:document>""";
		var text = reader.read("소개서.docx", zip(Map.of("word/document.xml", body)));
		assertThat(text.pages()).containsExactly(new Page("본문", "온기로 텀블러 소개\n보온 유지 시간: 24시간\n무게\n280g"));
	}

	@Test
	void pptxSlidesComeInNumberOrder() throws Exception {
		var files = new LinkedHashMap<String, String>();
		files.put("ppt/slides/slide10.xml", slide("열 번째"));
		files.put("ppt/slides/slide2.xml", slide("둘째: 정가 32,000원"));
		files.put("ppt/slides/slide1.xml", slide("첫째"));
		files.put("ppt/notesSlides/notesSlide1.xml", slide("발표자 메모"));
		var text = reader.read("발표.pptx", zip(files));
		assertThat(text.pages()).containsExactly(new Page("슬라이드 1", "첫째"), new Page("슬라이드 2", "둘째: 정가 32,000원"),
				new Page("슬라이드 3", "열 번째"));
	}

	@Test
	void xlsxSheetsBecomePagesWithJoinedCells() throws Exception {
		var files = new LinkedHashMap<String, String>();
		files.put("xl/workbook.xml", """
				<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
				  xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>
				<sheet name="가격표" sheetId="1" r:id="rId1"/><sheet name="빈 시트" sheetId="2" r:id="rId2"/></sheets></workbook>""");
		files.put("xl/_rels/workbook.xml.rels", """
				<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
				<Relationship Id="rId1" Type="t" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="t" Target="worksheets/sheet2.xml"/>
				</Relationships>""");
		files.put("xl/sharedStrings.xml", """
				<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><si><t>품목</t></si><si><r><t>텀</t></r><r><t>블러</t></r></si></sst>""");
		files.put("xl/worksheets/sheet1.xml", """
				<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>
				<row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="inlineStr"><is><t>정가</t></is></c></row>
				<row r="2"><c r="A2" t="s"><v>1</v></c><c r="B2"><f>1+1</f><v>29000</v></c></row></sheetData></worksheet>""");
		files.put("xl/worksheets/sheet2.xml", """
				<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData/></worksheet>""");
		var text = reader.read("가격.xlsx", zip(files));
		assertThat(text.pages()).containsExactly(new Page("시트 가격표", "품목 | 정가\n텀블러 | 29000"));
		assertThat(text.totalPages()).isEqualTo(2);
	}

	@Test
	void hugeSharedStringRepeatedAcrossCellsStaysWithinTheSheetLimit() throws Exception {
		// 긴 공유 문자열 하나를 칸 2,000개가 가리킨다: 그대로 이으면 수백 MB가 된다
		var files = new LinkedHashMap<String, String>();
		files.put("xl/workbook.xml", """
				<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
				  xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>
				<sheet name="표" sheetId="1" r:id="rId1"/></sheets></workbook>""");
		files.put("xl/_rels/workbook.xml.rels", """
				<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
				<Relationship Id="rId1" Type="t" Target="worksheets/sheet1.xml"/></Relationships>""");
		files.put("xl/sharedStrings.xml", "<sst xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><si><t>"
				+ "가".repeat(200_000) + "</t></si></sst>");
		files.put("xl/worksheets/sheet1.xml", "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData><row r=\"1\">"
				+ "<c t=\"s\"><v>0</v></c>".repeat(2_000) + "</row></sheetData></worksheet>");
		var text = reader.read("큰표.xlsx", zip(files));
		assertThat(text.pages()).allSatisfy(page -> assertThat(page.text().length()).isLessThanOrEqualTo(60_100));
	}

	@Test
	void brokenEmptyAndUnsupportedFilesAreUnreadableWithoutLeakingContent() throws Exception {
		assertThatThrownBy(() -> reader.read("깨짐.pdf", "비밀 내용".getBytes(StandardCharsets.UTF_8)))
				.isInstanceOf(DocumentReader.Unreadable.class).hasMessage(OfficeDocumentReader.BROKEN);
		assertThatThrownBy(() -> reader.read("깨짐.docx", new byte[] { 1, 2, 3 })).hasMessage(OfficeDocumentReader.BROKEN);
		assertThatThrownBy(() -> reader.read("다른것.docx", zip(Map.of("other.xml", "<a/>")))).hasMessage(OfficeDocumentReader.BROKEN);
		assertThatThrownBy(() -> reader.read("빈.txt", "  \n ".getBytes(StandardCharsets.UTF_8))).hasMessage(OfficeDocumentReader.NO_TEXT);
		assertThatThrownBy(() -> reader.read("사진.hwp", new byte[] { 1 })).hasMessage(OfficeDocumentReader.UNSUPPORTED);
	}

	@Test
	void externalEntitiesInOfficeXmlAreNotResolved() throws Exception {
		String body = """
				<?xml version="1.0"?><!DOCTYPE d [<!ENTITY x SYSTEM "file:///etc/hosts">]>
				<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>
				<w:p><w:r><w:t>&x;</w:t></w:r></w:p></w:body></w:document>""";
		assertThatThrownBy(() -> reader.read("공격.docx", zip(Map.of("word/document.xml", body))))
				.isInstanceOf(DocumentReader.Unreadable.class);
	}

	private static String slide(String text) {
		return "<p:sld xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\" "
				+ "xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\"><p:cSld><p:spTree><p:sp><p:txBody>"
				+ "<a:p><a:r><a:t>" + text + "</a:t></a:r></a:p></p:txBody></p:sp></p:spTree></p:cSld></p:sld>";
	}

	static byte[] zip(Map<String, String> files) throws Exception {
		var out = new ByteArrayOutputStream();
		try (var zip = new ZipOutputStream(out)) {
			for (var file : files.entrySet()) {
				zip.putNextEntry(new ZipEntry(file.getKey()));
				zip.write(file.getValue().getBytes(StandardCharsets.UTF_8));
				zip.closeEntry();
			}
		}
		return out.toByteArray();
	}

	/** 쪽마다 한 줄을 적은 PDF. 빈 글이면 빈 쪽이다 (내장 글꼴이라 영문만 쓴다) */
	static byte[] pdf(String... pages) throws Exception {
		var out = new ByteArrayOutputStream();
		try (var document = new PDDocument()) {
			for (String text : pages) {
				var page = new PDPage();
				document.addPage(page);
				if (text.isEmpty()) continue;
				try (var content = new PDPageContentStream(document, page)) {
					content.beginText();
					content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 14);
					content.newLineAtOffset(72, 700);
					content.showText(text);
					content.endText();
				}
			}
			document.save(out);
		}
		return out.toByteArray();
	}
}
