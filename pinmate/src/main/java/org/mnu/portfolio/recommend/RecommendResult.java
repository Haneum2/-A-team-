package org.mnu.portfolio.recommend;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 추천 결과 전체. 화면(recommend.jsp)에서 쓴다. */
public class RecommendResult {

	/** AI: Claude 가 고른 결과 / RULE: AI 를 쓸 수 없어 규칙 기반 점수로 고른 결과 */
	public enum Source { AI, RULE }

	/** 추천 종목 한 줄. */
	public static class Item {
		private final Candidate candidate;
		private final String reason;

		Item(Candidate candidate, String reason) {
			this.candidate = candidate;
			this.reason = reason;
		}

		public String getStockCode() { return candidate.getStockCode(); }
		public String getStockName() { return candidate.getStockName(); }
		public String getSector() { return candidate.getSector(); }
		public String getTheme() { return candidate.getTheme(); }
		public boolean isDividend() { return candidate.isDividend(); }
		public String getVolatilityLabel() {
			String v = candidate.getVolatility();
			return "H".equals(v) ? "변동성 큼" : ("L".equals(v) ? "변동성 작음" : "변동성 보통");
		}
		public BigDecimal getChangeRate() { return candidate.getChangeRate(); }
		public boolean isHasChange() { return candidate.getChangeRate() != null; }
		public String getChangeClass() {
			BigDecimal r = candidate.getChangeRate();
			if (r == null || r.signum() == 0) {
				return "flat";
			}
			return r.signum() > 0 ? "up" : "down";
		}
		public String getReason() { return reason; }
	}

	private final List<Item> items;
	private final Source source;
	/** AI 를 못 쓴 이유 (키 없음, 호출 실패 등). AI 결과면 null. */
	private final String fallbackReason;
	private final String generatedAt;

	RecommendResult(List<Item> items, Source source, String fallbackReason, String generatedAt) {
		this.items = Collections.unmodifiableList(new ArrayList<Item>(items));
		this.source = source;
		this.fallbackReason = fallbackReason;
		this.generatedAt = generatedAt;
	}

	public List<Item> getItems() { return items; }
	public Source getSource() { return source; }
	public boolean isAi() { return source == Source.AI; }
	public String getFallbackReason() { return fallbackReason; }
	public String getGeneratedAt() { return generatedAt; }
}
