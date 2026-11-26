package app.briefly.ad.domain.look;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import app.briefly.ad.domain.Genre;
import app.briefly.ad.domain.Goal;
import app.briefly.ad.domain.render.Palette;

/** 글꼴·색·장식·배치 성향과 자동 선택 규칙. 실제 AI 호출 없이 브리프의 뜻을 고른다. */
public enum CardStyle {
    AUTO("자동", "Pretendard", 800, ColorUse.PHOTO, Decoration.NONE, Placement.BALANCED, List.of()),
    CLEAN("깔끔", "Pretendard", 700, ColorUse.PHOTO, Decoration.NONE, Placement.SPLIT, List.of("깔끔", "미니멀", "전문적")),
    PREMIUM("고급", "Noto Serif KR", 500, ColorUse.CALM, Decoration.LINE, Placement.SPLIT, List.of("고급", "명품", "우아", "차분")),
    BOLD("강렬", "Black Han Sans", 400, ColorUse.CONTRAST, Decoration.NUMBER, Placement.BALANCED, List.of("강렬", "대담", "임팩트", "파격")),
    CASUAL("캐주얼", "Jua", 400, ColorUse.PASTEL, Decoration.BADGE, Placement.SPLIT, List.of("캐주얼", "발랄", "귀여", "둥근")),
    EMOTIONAL("감성", "Gowun Batang", 400, ColorUse.WARM, Decoration.LINE, Placement.PHOTO, List.of("감성", "서정", "따뜻", "손글씨"));

    public enum ColorUse {
        PHOTO("사진에서 뽑은 색"), PASTEL("밝은 파스텔"), CALM("차분한 회색·베이지"), WARM("따뜻한 베이지·갈색"), CONTRAST("검정 바탕의 강한 대비");
        private final String label;
        ColorUse(String label) { this.label = label; }
        public String label() { return label; }
    }
    public enum Decoration {
        NONE("장식 없이"), LINE("얇은 선"), NUMBER("큰 번호"), BADGE("둥근 배지·칩");
        private final String label;
        Decoration(String label) { this.label = label; }
        public String label() { return label; }
    }
    public enum Placement { BALANCED, SPLIT, PHOTO }
    private static final Map<Genre, CardStyle> GENRES = Map.of(
            Genre.FASHION, EMOTIONAL, Genre.BEAUTY, PREMIUM, Genre.APP, CLEAN);
    private final String label, titleFont;
    private final int titleWeight;
    private final ColorUse colorUse;
    private final Decoration decoration;
    private final Placement placement;
    private final List<String> keywords;

    CardStyle(String label, String titleFont, int titleWeight, ColorUse colorUse,
            Decoration decoration, Placement placement, List<String> keywords) {
        this.label = label;
        this.titleFont = titleFont;
        this.titleWeight = titleWeight;
        this.colorUse = colorUse;
        this.decoration = decoration;
        this.placement = placement;
        this.keywords = keywords;
    }
    public String label() { return label; }
    public String titleFont() { return titleFont; }
    public String bodyFont() { return "Pretendard"; }
    public int titleWeight() { return titleWeight; }
    public int bodyWeight() { return 500; }
    public Placement placement() { return placement; }
    public Decoration decoration() { return decoration; }
    /**
     * AI 카드 디자인에 넘기는 분위기 설명. 자동이면 빈 글 (AI가 사진·장르로 정한다).
     * 배치 성향은 넘기지 않는다: 사진·글 배치는 사용자의 글 배치 옵션과 디자인 규칙(사진 크게)이 정한다
     */
    public String designBrief() {
        if (this == AUTO) return "";
        return "분위기: " + label + "\n제목 글꼴: \"" + titleFont + "\" " + titleWeight + " (본문은 Pretendard)\n색: "
                + colorUse.label() + "\n장식: " + decoration.label();
    }
    public String cssClass() { return this == AUTO ? "" : " style-" + name().toLowerCase(Locale.ROOT); }
    public String typography() {
        return this == AUTO ? "" : "--title-font:'" + titleFont + "';--title-weight:" + titleWeight
                + ";--body-font:'" + bodyFont() + "';--body-weight:" + bodyWeight() + ";";
    }
    public Palette palette(Palette photo, String brand) {
        return switch (colorUse) {
            case PHOTO -> photo;
            case PASTEL -> (brand == null ? photo : Palette.forBrand(brand)).light();
            case CALM -> new Palette("#F2F1EE", "#56534D");
            case WARM -> new Palette("#F6EBDD", "#674C38");
            case CONTRAST -> Palette.forBrand("#171717");
        };
    }
    /** 직접 선택 → 요청 글 → 말투 → 목적 → 장르 → 깔끔. 요청 글이 말투보다 우선이다. */
    public static CardStyle choose(CardStyle picked, Genre genre, String tone, String request, Goal goal) {
        if (picked != null && picked != AUTO) return picked;
        for (String text : List.of(request == null ? "" : request, tone == null ? "" : tone)) {
            for (CardStyle style : values())
                if (style.keywords.stream().anyMatch(text::contains)) return style;
        }
        if (goal == Goal.EVENT) return BOLD;
        return GENRES.getOrDefault(Genre.orDefault(genre), CLEAN);
    }
}
