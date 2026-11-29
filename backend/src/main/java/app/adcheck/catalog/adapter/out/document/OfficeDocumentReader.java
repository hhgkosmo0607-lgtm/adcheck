package app.adcheck.catalog.adapter.out.document;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;
import javax.xml.stream.XMLStreamException;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import app.adcheck.catalog.application.port.DocumentReader;
import app.adcheck.catalog.domain.DocumentFacts;
import app.adcheck.catalog.domain.DocumentFacts.Page;
import app.adcheck.catalog.domain.ProductDocument;

/**
 * 문서 파일에서 쪽별 글 뽑기. PDF는 PDFBox, DOCX·PPTX·XLSX는 zip 안의 XML을 직접 읽고(OfficeXml), TXT·MD는 그대로 읽는다.
 * 위치 표시: PDF "3쪽", PPTX "슬라이드 2", XLSX "시트 이름", DOCX·TXT·MD "본문"(길면 "본문 1/4"처럼 나눈다), 사진 "사진".
 * 사진 파일(JPG·PNG·WEBP)과 글이 거의 없는 PDF 쪽(스캔)은 이미지로 돌려주고, 글자 읽기는 AI(ImageTextAi)가 한다.
 * 실패 문구에는 파일 내용을 담지 않는다.
 */
@Component
public class OfficeDocumentReader implements DocumentReader {

	static final String BROKEN = "문서를 열지 못했어요. 파일이 깨졌거나 암호가 걸려 있는지 확인해 주세요";
	static final String NO_TEXT = "문서에서 글이나 그림으로 된 쪽을 찾지 못했어요";
	static final String UNSUPPORTED = "PDF, DOCX, PPTX, XLSX, TXT, MD, JPG, PNG 파일만 읽을 수 있어요";
	/** 이보다 글자가 적은 PDF 쪽은 스캔으로 보고 이미지로 넘긴다 */
	static final int SCAN_BELOW_CHARS = 5;
	/** 한 문서에서 이미지로 읽는 쪽 수. 넘는 쪽은 못 읽은 쪽으로 센다 */
	static final int MAX_SCANS = 10;
	/** 스캔 쪽을 그리는 해상도 (A4가 긴 변 약 1,650픽셀) */
	static final float SCAN_DPI = 140f;
	/** 쪽으로 나뉘지 않는 글(DOCX·TXT·MD)을 나누는 크기. 한 묶음(12,000자)에 두 덩이가 들어간다 */
	static final int PART_CHARS = 6_000;
	/** AI에 보낼 수 있는 분량을 넘으면 그 뒤 쪽은 글을 뽑지 않고 쪽 수만 센다 */
	static final int TEXT_BUDGET = DocumentFacts.CHUNK_CHARS * DocumentFacts.MAX_CHUNKS;

	@Override
	public Text read(String fileName, byte[] bytes) {
		String extension = ProductDocument.extension(fileName);
		if (ProductDocument.IMAGE_EXTENSIONS.contains(extension)) {
			return new Text(List.of(), List.of(new Scan("사진", bytes, imageType(extension))), 1);
		}
		if (extension.equals("pdf")) return pdf(bytes);
		List<Page> all;
		try {
			all = switch (extension) {
				case "docx" -> parts(OfficeXml.docx(bytes));
				case "pptx" -> OfficeXml.pptx(bytes);
				case "xlsx" -> OfficeXml.xlsx(bytes);
				case "txt", "md" -> parts(decode(bytes));
				default -> throw new Unreadable(UNSUPPORTED);
			};
		} catch (Unreadable e) {
			throw e;
		} catch (IOException | XMLStreamException | RuntimeException e) {
			throw new Unreadable(BROKEN);
		}
		var pages = all.stream().map(p -> new Page(p.locator(), clean(p.text()))).filter(p -> !p.text().isEmpty()).toList();
		if (pages.isEmpty()) throw new Unreadable(NO_TEXT);
		return new Text(pages, all.size());
	}

	/** 글이 있는 쪽은 글로, 글이 거의 없는 쪽(스캔)은 최대 MAX_SCANS쪽까지 이미지로 */
	private static Text pdf(byte[] bytes) {
		var pages = new ArrayList<Page>();
		var scans = new ArrayList<Scan>();
		int total;
		try (PDDocument document = Loader.loadPDF(bytes)) {
			var stripper = new PDFTextStripper();
			var renderer = new PDFRenderer(document);
			total = document.getNumberOfPages();
			int read = 0;
			for (int number = 1; number <= total; number++) {
				if (read > TEXT_BUDGET) continue;
				stripper.setStartPage(number);
				stripper.setEndPage(number);
				String text = clean(stripper.getText(document));
				read += text.length();
				if (text.replaceAll("\\s", "").length() >= SCAN_BELOW_CHARS) pages.add(new Page(number + "쪽", text));
				else if (scans.size() < MAX_SCANS) scans.add(new Scan(number + "쪽", png(renderer.renderImageWithDPI(number - 1, SCAN_DPI, ImageType.RGB)), "image/png"));
			}
		} catch (IOException | RuntimeException e) {
			throw new Unreadable(BROKEN);
		}
		if (pages.isEmpty() && scans.isEmpty()) throw new Unreadable(NO_TEXT);
		return new Text(pages, scans, total);
	}

	private static byte[] png(BufferedImage image) throws IOException {
		var out = new ByteArrayOutputStream();
		ImageIO.write(image, "png", out);
		return out.toByteArray();
	}

	private static String imageType(String extension) {
		return switch (extension) {
			case "png" -> "image/png";
			case "webp" -> "image/webp";
			default -> "image/jpeg";
		};
	}

	/** 쪽이 없는 긴 글을 줄 경계에서 PART_CHARS씩 나눈다. 한 덩이면 "본문", 여럿이면 "본문 1/4" */
	static List<Page> parts(String text) {
		var chunks = new ArrayList<String>();
		var current = new StringBuilder();
		for (String line : clean(text).split("\n")) {
			if (current.length() > 0 && current.length() + line.length() > PART_CHARS) {
				chunks.add(current.toString());
				current.setLength(0);
			}
			// 줄 하나가 한도보다 길면 그 줄만 잘라 넣는다
			for (int at = 0; at < line.length(); at += PART_CHARS) {
				String piece = line.substring(at, Math.min(line.length(), at + PART_CHARS));
				if (current.length() > 0 && current.length() + piece.length() > PART_CHARS) {
					chunks.add(current.toString());
					current.setLength(0);
				}
				current.append(piece).append('\n');
			}
		}
		if (!current.toString().isBlank()) chunks.add(current.toString());
		var out = new ArrayList<Page>();
		for (int i = 0; i < chunks.size(); i++) {
			out.add(new Page(chunks.size() == 1 ? "본문" : "본문 " + (i + 1) + "/" + chunks.size(), chunks.get(i)));
		}
		return out;
	}

	/** UTF-8로 읽고, 맞지 않으면 한글 윈도우 인코딩(MS949)으로 읽는다 */
	static String decode(byte[] bytes) {
		try {
			String text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
					.onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
			return text.startsWith("﻿") ? text.substring(1) : text;
		} catch (CharacterCodingException e) {
			return new String(bytes, Charset.forName("x-windows-949"));
		}
	}

	/** 줄마다 빈칸을 하나로 줄이고 빈 줄을 뺀다 */
	static String clean(String text) {
		var out = new StringBuilder();
		for (String line : text.split("\\R")) {
			String trimmed = line.replaceAll("[ \\t\\u00a0]+", " ").strip();
			if (!trimmed.isEmpty()) out.append(trimmed).append('\n');
		}
		return out.toString().strip();
	}
}
