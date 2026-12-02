package org.mnu.portfolio.recommend;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.StructuredMessageCreateParams;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;

/**
 * Claude API 로 투자성향에 맞는 종목을 고른다.
 *
 * API 키는 api.properties 의 anthropic.api.key (없으면 환경 변수 ANTHROPIC_API_KEY) 에서 읽는다.
 * 키가 없으면 isConfigured() 가 false 이고, StockRecommendService 가 규칙 기반 추천으로 대신한다.
 */
@Component
public class ClaudeRecommender implements InitializingBean {

	private static final Logger logger = LoggerFactory.getLogger(ClaudeRecommender.class);

	static final String MODEL = "claude-opus-5-5";

	@Value("${anthropic.api.key:}")
	private String apiKey;

	private AnthropicClient client;

	// ---- 응답 형식 (structured output: 이 클래스 구조대로 JSON 이 돌아온다) ----

	public static class AiAnswer {
		@JsonPropertyDescription("추천 종목 목록. 추천 순서대로.")
		public List<AiPick> picks;
	}

	public static class AiPick {
		@JsonPropertyDescription("후보 목록에 있는 6자리 종목코드")
		public String stockCode;

		@JsonPropertyDescription("이 투자자에게 맞는 이유. 한국어 1~2문장, 주어진 데이터만 근거로.")
		public String reason;
	}

	@Override
	public void afterPropertiesSet() {
		String key = apiKey != null ? apiKey.trim() : "";
		if (key.isEmpty()) {
			String env = System.getenv("ANTHROPIC_API_KEY");
			key = env != null ? env.trim() : "";
		}
		if (key.isEmpty()) {
			logger.warn("Claude API 키가 설정되지 않았습니다. 종목 추천은 규칙 기반으로 동작합니다. (api.properties 의 anthropic.api.key)");
			return;
		}
		client = AnthropicOkHttpClient.builder()
				.apiKey(key)
				.timeout(Duration.ofSeconds(90))
				.maxRetries(1)
				.build();
		logger.info("Claude API 종목 추천 사용 (model={})", MODEL);
	}

	public boolean isConfigured() {
		return client != null;
	}

	/**
	 * Claude 에게 추천을 요청한다. 거절(refusal)이나 빈 응답이면 빈 목록을 돌려준다.
	 * 네트워크·API 오류는 RuntimeException 으로 올라가며, 호출한 쪽에서 규칙 기반으로 대신한다.
	 */
	public List<AiPick> pick(String systemPrompt, String userPrompt) {
		if (client == null) {
			throw new IllegalStateException("Claude API 키가 설정되지 않았습니다.");
		}
		StructuredMessageCreateParams<AiAnswer> params = buildParams(systemPrompt, userPrompt);

		final List<AiPick> picks = new ArrayList<AiPick>();
		client.messages().create(params).content().forEach(block ->
				block.text().ifPresent(typed -> {
					AiAnswer answer = typed.text();
					if (answer != null && answer.picks != null) {
						picks.addAll(answer.picks);
					}
				}));
		return picks;
	}

	/** 요청 파라미터. 응답 JSON 스키마는 AiAnswer 클래스에서 자동으로 만들어진다. (테스트에서 네트워크 없이 확인) */
	static StructuredMessageCreateParams<AiAnswer> buildParams(String systemPrompt, String userPrompt) {
		return MessageCreateParams.builder()
				.model(MODEL)
				.maxTokens(16000L)
				// 안전 분류기가 요청을 거절하면 서버가 다른 모델로 자동 재시도한다.
				.putAdditionalHeader("anthropic-beta", "server-side-fallback-2026-07-01")
				.putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
				.system(systemPrompt)
				.addUserMessage(userPrompt)
				.outputConfig(AiAnswer.class)
				.build();
	}
}
