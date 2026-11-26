package app.briefly.ad.domain.write;

import java.util.Arrays;
import java.util.stream.Collectors;

/** 표지 후보의 유형과 생성 힌트를 한 곳에 둔다. */
public enum CoverHook {
    QUESTION("질문형: 사실과 이어지는 타깃의 상황을 묻기"),
    NUMBER("숫자형: 근거의 숫자 그대로 앞세우기"),
    PAIN("고민 공감형: 사실과 연결되는 불편 짚기"),
    CONTRAST("전후 비교형: 제공된 전후 근거가 있을 때만 비교"),
    TWIST("반전형: 확인된 사실의 뜻밖의 쓰임, 새 효과 금지"),
    SCENE("상황 장면형: 타깃의 생활 장면에 말 걸기"),
    IDENTITY("취향형: 인기·유행을 지어내지 않고 취향에 말 걸기");

    private final String hint;
    CoverHook(String hint) { this.hint = hint; }
    public static String instructions() {
        return Arrays.stream(values()).map(h -> h.name() + " " + h.hint).collect(Collectors.joining("\n"));
    }
}
