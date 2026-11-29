package app.adcheck.account.domain;

/** 돌아갈 주소는 서버 설정에서만 정한다. */
public enum AiReturnTo {
    WEB, APP;

    public String url(String webOrigin, String appUrl) {
        return this == APP ? appUrl : webOrigin + "/account/ai";
    }
}
