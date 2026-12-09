package org.mnu.portfolio.recommend;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.Test;
import org.mnu.invest.InvestType;

public class StockRecommendServiceTest {

	private static Candidate c(String code, String sector, boolean dividend, boolean growth, String vol) {
		return new Candidate(code, "종목" + code, "KOSPI", sector, "테마", dividend, growth, vol);
	}

	private static Set<String> codes(List<RecommendResult.Item> items) {
		Set<String> s = new HashSet<String>();
		for (RecommendResult.Item it : items) {
			s.add(it.getStockCode());
		}
		return s;
	}

	@Test
	public void candidateFileLoadsWithoutDuplicates() throws Exception {
		List<Candidate> list = StockRecommendService.loadCandidates();
		assertTrue("후보가 30개 이상이어야 함", list.size() >= 30);
		Set<String> seen = new HashSet<String>();
		for (Candidate cand : list) {
			assertTrue("종목코드 6자리: " + cand.getStockCode(), cand.getStockCode().matches("\\d{6}"));
			assertTrue("중복 종목코드: " + cand.getStockCode(), seen.add(cand.getStockCode()));
			assertTrue("변동성 H/M/L: " + cand.getStockCode(), cand.getVolatility().matches("[HML]"));
		}
	}

	@Test
	public void csvSplitHandlesQuotedCommas() {
		List<String> f = StockRecommendService.splitCsv("005930,삼성전자,KOSPI,반도체,\"반도체, 스마트폰\",Y,Y,M");
		assertEquals(8, f.size());
		assertEquals("반도체, 스마트폰", f.get(4));
	}

	@Test
	public void dividendTypePrefersDividendStocks() {
		List<Candidate> pool = new ArrayList<Candidate>();
		pool.add(c("000001", "인터넷", false, true, "H"));
		pool.add(c("000002", "금융", true, false, "L"));
		pool.add(c("000003", "통신", true, false, "L"));
		List<RecommendResult.Item> items = StockRecommendService.rulePick(InvestType.DIVIDEND, pool, Collections.<String>emptySet());
		assertEquals("000002", items.get(0).getStockCode());
		assertTrue(items.get(1).isDividend());
	}

	@Test
	public void stableTypeAvoidsHighVolatility() {
		assertTrue(StockRecommendService.score(c("1", "게임", false, true, "H"), InvestType.STABLE, Collections.<String>emptySet())
				< StockRecommendService.score(c("2", "통신", true, false, "L"), InvestType.STABLE, Collections.<String>emptySet()));
	}

	@Test
	public void stableAndDividendDifferOnRealCandidates() throws Exception {
		List<Candidate> all = StockRecommendService.loadCandidates();
		Set<String> none = Collections.<String>emptySet();
		assertFalse("안정형과 배당형 추천이 완전히 같으면 안 됨",
				codes(StockRecommendService.rulePick(InvestType.STABLE, all, none))
						.equals(codes(StockRecommendService.rulePick(InvestType.DIVIDEND, all, none))));
	}

	@Test
	public void shortTypeRewardsBigMoves() {
		Candidate calm = c("1", "A", false, false, "H").withChangeRate(new BigDecimal("0.10"));
		Candidate moving = c("2", "B", false, false, "H").withChangeRate(new BigDecimal("-4.20"));
		Set<String> none = Collections.<String>emptySet();
		assertTrue(StockRecommendService.score(moving, InvestType.SHORT, none)
				> StockRecommendService.score(calm, InvestType.SHORT, none));
	}

	@Test
	public void atMostTwoPerSectorAndFiveTotal() {
		List<Candidate> pool = new ArrayList<Candidate>();
		for (int i = 0; i < 6; i++) {
			pool.add(c("10000" + i, "금융", true, false, "L"));
		}
		for (int i = 0; i < 6; i++) {
			pool.add(c("20000" + i, "통신" + i, false, false, "M"));
		}
		List<RecommendResult.Item> items = StockRecommendService.rulePick(InvestType.DIVIDEND, pool, Collections.<String>emptySet());
		assertEquals(StockRecommendService.PICK_COUNT, items.size());
		Map<String, Integer> perSector = new HashMap<String, Integer>();
		for (RecommendResult.Item it : items) {
			Integer n = perSector.get(it.getSector());
			perSector.put(it.getSector(), n == null ? 1 : n + 1);
		}
		assertTrue(perSector.get("금융") <= 2);
	}

	@Test
	public void heldSectorGetsPenalty() {
		Candidate cand = c("1", "반도체", false, true, "M");
		Set<String> held = new HashSet<String>(Collections.singletonList("반도체"));
		assertEquals(StockRecommendService.score(cand, InvestType.LONG, Collections.<String>emptySet()) - 1,
				StockRecommendService.score(cand, InvestType.LONG, held));
	}

	@Test
	public void everyRuleReasonIsNonEmpty() {
		Candidate cand = c("1", "통신", true, false, "L");
		for (InvestType t : InvestType.values()) {
			assertNotNull(StockRecommendService.ruleReason(cand, t));
			assertFalse(StockRecommendService.ruleReason(cand, t).isEmpty());
		}
	}

	@Test
	public void claudeRequestBuildsWithGeneratedSchema() {
		// 네트워크 호출 없이, AiAnswer 클래스로 JSON 스키마를 만들고 요청 파라미터가 만들어지는지만 확인한다.
		assertNotNull(ClaudeRecommender.buildParams("system", "user"));
	}
}
