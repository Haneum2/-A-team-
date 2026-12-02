package org.mnu.portfolio.recommend;

import java.util.List;
import java.util.Set;

import org.mnu.invest.InvestResult;
import org.mnu.portfolio.Holding;

/** Claude 에게 보내는 프롬프트. 내용을 바꾸면 추천 결과가 달라지니 팀에서 함께 검토한다. */
final class RecommendPrompts {

	private RecommendPrompts() {
	}

	static final String SYSTEM =
			"당신은 개인 투자자용 정보 서비스 'pinmate'의 종목 추천 도우미입니다. "
			+ "사용자의 투자성향 진단 결과와 보유 종목 정보를 보고, 주어진 후보 목록 안에서만 성향에 맞는 종목을 고릅니다.\n\n"
			+ "투자성향 정의:\n"
			+ "- 단타형: 단기 시세 차익을 노림. 변동성이 크고 최근 많이 움직인 종목을 선호.\n"
			+ "- 장투형: 좋은 기업을 오래 보유. 성장성이 있는 대표 기업을 선호하고 과도한 변동성은 피함.\n"
			+ "- 배당형: 꾸준한 현금 흐름 중시. 배당을 꾸준히 주는 종목을 선호.\n"
			+ "- 안정형: 원금 보전 최우선. 변동성이 작은 종목을 선호하고 변동성이 큰 종목은 피함.\n\n"
			+ "규칙:\n"
			+ "- 반드시 후보 목록에 있는 종목코드만 사용합니다. 목록에 없는 종목은 고르지 않습니다.\n"
			+ "- 사용자가 이미 많이 가진 섹터에 몰리지 않도록 섹터를 나눠서 고릅니다.\n"
			+ "- 이유는 한국어 1~2문장으로, 후보 목록에 주어진 정보(섹터, 테마, 배당·성장·변동성, 등락률)만 근거로 씁니다. "
			+ "실적 수치, 목표 주가, 수익 보장처럼 주어지지 않은 정보나 단정적인 표현은 쓰지 않습니다.\n"
			+ "- 이 결과는 투자 권유가 아닌 참고 정보로 표시됩니다.";

	static String userPrompt(InvestResult invest, List<Holding> holdings, Set<String> heldSectors,
			List<Candidate> pool, int count) {
		StringBuilder sb = new StringBuilder();
		sb.append("## 사용자 투자성향\n");
		sb.append(invest.getType().getLabel()).append(" - ").append(invest.getType().getDescription()).append('\n');
		sb.append("진단 점수: ");
		for (InvestResult.ScoreItem s : invest.getScoreList()) {
			sb.append(s.getType().getLabel()).append(' ').append(s.getScore()).append("점 ");
		}
		sb.append("(총 ").append(invest.getTotal()).append("문항)\n\n");

		sb.append("## 보유 종목\n");
		if (holdings.isEmpty()) {
			sb.append("없음\n");
		} else {
			for (Holding h : holdings) {
				sb.append("- ").append(h.getStockName()).append(" (").append(h.getStockCode()).append(")\n");
			}
			sb.append("보유 섹터: ").append(heldSectors.isEmpty() ? "알 수 없음" : String.join(", ", heldSectors)).append('\n');
		}
		sb.append('\n');

		sb.append("## 후보 목록 (보유 종목 제외)\n");
		sb.append("종목코드 | 종목명 | 시장 | 섹터 | 테마 | 배당주 | 성장주 | 변동성(H/M/L) | 오늘 등락률\n");
		for (Candidate c : pool) {
			sb.append(c.getStockCode()).append(" | ")
					.append(c.getStockName()).append(" | ")
					.append(c.getMarket()).append(" | ")
					.append(c.getSector()).append(" | ")
					.append(c.getTheme()).append(" | ")
					.append(c.isDividend() ? "Y" : "N").append(" | ")
					.append(c.isGrowth() ? "Y" : "N").append(" | ")
					.append(c.getVolatility()).append(" | ")
					.append(c.getChangeRate() != null ? c.getChangeRate().toPlainString() + "%" : "알 수 없음")
					.append('\n');
		}
		sb.append('\n');
		sb.append("이 사용자의 투자성향에 가장 잘 맞는 종목을 ").append(count).append("개 골라 주세요.");
		return sb.toString();
	}
}
