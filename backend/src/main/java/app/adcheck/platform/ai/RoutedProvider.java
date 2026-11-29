package app.adcheck.platform.ai;

/** 단계별 경로(LlmRouter)가 부르는 제공자 하나. Claude·OpenAI·자체 GPU가 각각 구현한다. */
interface RoutedProvider {

	/** 부를 수 있게 설정됐는지 (키·주소·모델) */
	boolean configured();

	/** 설정이 모자라면 무엇이 없는지 (시작 로그용). 다 있으면 null */
	String missing();

	/** 경로표의 모델 칸이 비었을 때 부를 모델 */
	String defaultModel();

	/** 이미지를 함께 보낼 수 있는지 */
	boolean images();

	/** 한 번 부른다. 실패는 LlmException으로 알린다 */
	LlmResult complete(LlmCall call, String model);
}
