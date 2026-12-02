package org.mnu.portfolio.recommend;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.mnu.dao.PortfolioDao;
import org.mnu.dao.SectorDao;
import org.mnu.invest.InvestResult;
import org.mnu.invest.InvestType;
import org.mnu.portfolio.Holding;
import org.mnu.portfolio.StockSector;
import org.mnu.portfolio.TossPriceClient;
import org.mnu.portfolio.TossPriceClient.PriceResult;
import org.mnu.portfolio.TossPriceClient.Quote;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 투자성향 맞춤 종목 추천.
 *
 * 1) recommend-candidates.csv 의 후보 중 이미 보유한 종목을 뺀다.
 * 2) 시세를 받을 수 있으면 등락률을 채운다.
 * 3) Claude API 키가 있으면 AI 가 고르고, 없거나 실패하면 규칙 기반 점수로 고른다.
 * 결과는 회원별로 1시간 캐시한다. (API 비용·시세 호출 수 절약)
 */
@Service
public class StockRecommendService implements InitializingBean {

	private static final Logger logger = LoggerFactory.getLogger(StockRecommendService.class);

	static final String CANDIDATE_FILE = "recommend-candidates.csv";
	static final int PICK_COUNT = 5;
	static final long CACHE_TTL_MS = 60 * 60_000L;
	/** '다시 추천'을 눌러도 이 시간 안이면 캐시를 쓴다 (연타로 API 비용이 나가지 않게). */
	static final long MIN_REFRESH_MS = 60_000L;

	private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

	/** 경기 방어주로 보는 섹터 (안정형 가산점) */
	static final Set<String> DEFENSIVE_SECTORS = Collections.unmodifiableSet(new HashSet<String>(
			java.util.Arrays.asList("통신", "필수소비재", "식품", "보험", "유틸리티")));

	static final String NO_KEY_MSG = "AI 키가 아직 설정되지 않아 규칙 기반으로 추천했습니다.";
	static final String AI_FAIL_MSG = "AI 추천을 받지 못해 규칙 기반으로 추천했습니다.";

	@Autowired private PortfolioDao portfolioDao;
	@Autowired private SectorDao sectorDao;
	@Autowired private TossPriceClient priceClient;
	@Autowired private ClaudeRecommender claude;

	private List<Candidate> candidates = Collections.emptyList();

	private final Map<String, Cached> cache = new ConcurrentHashMap<String, Cached>();

	private static class Cached {
		final String signature;
		final long createdAt;
		final RecommendResult result;

		Cached(String signature, long createdAt, RecommendResult result) {
			this.signature = signature;
			this.createdAt = createdAt;
			this.result = result;
		}
	}

	@Override
	public void afterPropertiesSet() throws Exception {
		candidates = loadCandidates();
		logger.info("종목 추천 후보 {}개 로딩", candidates.size());
	}

	public boolean isAiConfigured() {
		return claude.isConfigured();
	}

	/**
	 * @param invest  회원의 최근 투자성향 진단 결과 (null 이면 안 됨)
	 * @param refresh true 면 캐시를 무시하고 새로 추천 (단, MIN_REFRESH_MS 안이면 캐시 사용)
	 */
	public RecommendResult recommend(String userId, InvestResult invest, boolean refresh) {
		List<Holding> holdings = portfolioDao.findByUser(userId);
		Set<String> heldCodes = new HashSet<String>();
		for (Holding h : holdings) {
			heldCodes.add(h.getStockCode());
		}
		Set<String> heldSectors = heldSectors(heldCodes);

		String signature = invest.getType().name() + "|" + new java.util.TreeSet<String>(heldCodes);
		long now = System.currentTimeMillis();
		Cached c = cache.get(userId);
		if (c != null && c.signature.equals(signature)) {
			long age = now - c.createdAt;
			if (age < MIN_REFRESH_MS || (!refresh && age < CACHE_TTL_MS)) {
				return c.result;
			}
		}

		List<Candidate> pool = withChangeRates(excludeHeld(heldCodes));
		RecommendResult result = pickWithAiOrRules(invest, pool, holdings, heldSectors);
		cache.put(userId, new Cached(signature, now, result));
		return result;
	}

	// ---- 추천 ----

	private RecommendResult pickWithAiOrRules(InvestResult invest, List<Candidate> pool,
			List<Holding> holdings, Set<String> heldSectors) {
		String generatedAt = LocalDateTime.now().format(TIME_FMT);
		String fallbackReason = NO_KEY_MSG;

		if (claude.isConfigured()) {
			try {
				List<RecommendResult.Item> items = aiPick(invest, pool, holdings, heldSectors);
				if (!items.isEmpty()) {
					return new RecommendResult(items, RecommendResult.Source.AI, null, generatedAt);
				}
				logger.warn("Claude 추천 결과가 비어 있거나 후보에 없는 종목뿐이라 규칙 기반으로 대신합니다.");
			} catch (RuntimeException e) {
				logger.error("Claude 추천 호출 실패: {}", e.toString());
			}
			fallbackReason = AI_FAIL_MSG;
		}
		List<RecommendResult.Item> items = rulePick(invest.getType(), pool, heldSectors);
		return new RecommendResult(items, RecommendResult.Source.RULE, fallbackReason, generatedAt);
	}

	private List<RecommendResult.Item> aiPick(InvestResult invest, List<Candidate> pool,
			List<Holding> holdings, Set<String> heldSectors) {
		Map<String, Candidate> byCode = new LinkedHashMap<String, Candidate>();
		for (Candidate c : pool) {
			byCode.put(c.getStockCode(), c);
		}

		List<ClaudeRecommender.AiPick> picks = claude.pick(RecommendPrompts.SYSTEM,
				RecommendPrompts.userPrompt(invest, holdings, heldSectors, pool, PICK_COUNT));

		// AI 가 후보에 없는 종목을 지어내거나 같은 종목을 두 번 고른 경우는 버린다.
		List<RecommendResult.Item> items = new ArrayList<RecommendResult.Item>();
		Set<String> seen = new HashSet<String>();
		for (ClaudeRecommender.AiPick p : picks) {
			if (p == null || p.stockCode == null) {
				continue;
			}
			String code = p.stockCode.trim();
			Candidate c = byCode.get(code);
			if (c == null || !seen.add(code)) {
				continue;
			}
			String reason = p.reason != null && !p.reason.trim().isEmpty() ? p.reason.trim() : ruleReason(c, invest.getType());
			items.add(new RecommendResult.Item(c, reason));
			if (items.size() >= PICK_COUNT) {
				break;
			}
		}
		return items;
	}

	/** 규칙 기반: 성향별 점수가 높은 순서. 같은 섹터는 최대 2개까지만 골라 분산한다. */
	static List<RecommendResult.Item> rulePick(final InvestType type, List<Candidate> pool, final Set<String> heldSectors) {
		List<Candidate> sorted = new ArrayList<Candidate>(pool);
		final Map<String, Integer> scores = new HashMap<String, Integer>();
		for (Candidate c : sorted) {
			scores.put(c.getStockCode(), score(c, type, heldSectors));
		}
		Collections.sort(sorted, new Comparator<Candidate>() {
			@Override
			public int compare(Candidate a, Candidate b) {
				return scores.get(b.getStockCode()) - scores.get(a.getStockCode());
			}
		});

		List<RecommendResult.Item> items = new ArrayList<RecommendResult.Item>();
		Map<String, Integer> perSector = new HashMap<String, Integer>();
		for (Candidate c : sorted) {
			Integer n = perSector.get(c.getSector());
			if (n != null && n >= 2) {
				continue;
			}
			perSector.put(c.getSector(), n == null ? 1 : n + 1);
			items.add(new RecommendResult.Item(c, ruleReason(c, type)));
			if (items.size() >= PICK_COUNT) {
				break;
			}
		}
		return items;
	}

	/** 성향별 점수. 이미 보유한 섹터는 분산을 위해 1점 뺀다. */
	static int score(Candidate c, InvestType type, Set<String> heldSectors) {
		String v = c.getVolatility();
		int s = 0;
		switch (type) {
		case SHORT:
			s += "H".equals(v) ? 3 : ("M".equals(v) ? 1 : 0);
			if (c.getChangeRate() != null) {
				// 오늘 많이 움직인 종목일수록 가산 (최대 3점)
				s += Math.min(3, c.getChangeRate().abs().setScale(0, RoundingMode.DOWN).intValue());
			}
			break;
		case LONG:
			s += c.isGrowth() ? 3 : 0;
			s += "H".equals(v) ? 0 : 1;
			break;
		case DIVIDEND:
			s += c.isDividend() ? 4 : 0;
			s += "L".equals(v) ? 1 : 0;
			break;
		default: // STABLE
			s += "L".equals(v) ? 3 : ("H".equals(v) ? -3 : 0);
			// 경기에 덜 민감한 업종을 우대한다 (배당형과 같은 종목만 나오지 않도록)
			s += DEFENSIVE_SECTORS.contains(c.getSector()) ? 2 : 0;
			break;
		}
		if (heldSectors.contains(c.getSector())) {
			s -= 1;
		}
		return s;
	}

	static String ruleReason(Candidate c, InvestType type) {
		switch (type) {
		case SHORT:
			return c.getChangeRate() != null
					? "변동성이 " + volWord(c) + " 종목으로, 오늘 " + c.getChangeRate().setScale(2, RoundingMode.HALF_UP).toPlainString() + "% 움직였습니다."
					: "주가 변동성이 " + volWord(c) + " 편이라 단기 매매 관점에서 살펴볼 만합니다.";
		case LONG:
			return c.isGrowth()
					? c.getSector() + " 분야의 성장주로, 장기 보유 관점에서 살펴볼 만합니다."
					: c.getSector() + " 분야의 대표 종목으로, 장기 보유 관점에서 살펴볼 만합니다.";
		case DIVIDEND:
			return c.isDividend()
					? "꾸준히 배당을 주는 편인 " + c.getSector() + " 종목입니다."
					: c.getSector() + " 종목으로, 배당 외 다른 관점에서 분산용으로 살펴볼 만합니다.";
		default:
			return DEFENSIVE_SECTORS.contains(c.getSector())
					? "경기에 덜 민감한 " + c.getSector() + " 업종이고, 주가 변동성이 " + volWord(c) + " 편입니다."
					: "주가 변동성이 " + volWord(c) + " 편인 " + c.getSector() + " 종목입니다.";
		}
	}

	private static String volWord(Candidate c) {
		String v = c.getVolatility();
		return "H".equals(v) ? "큰" : ("L".equals(v) ? "작은" : "보통인");
	}

	// ---- 데이터 준비 ----

	private List<Candidate> excludeHeld(Set<String> heldCodes) {
		List<Candidate> pool = new ArrayList<Candidate>();
		for (Candidate c : candidates) {
			if (!heldCodes.contains(c.getStockCode())) {
				pool.add(c);
			}
		}
		return pool;
	}

	/** 시세로 등락률을 채운다. 시세를 못 받으면 등락률 없이 그대로 쓴다. */
	private List<Candidate> withChangeRates(List<Candidate> pool) {
		if (pool.isEmpty() || !priceClient.isConfigured()) {
			return pool;
		}
		try {
			List<String> codes = new ArrayList<String>();
			for (Candidate c : pool) {
				codes.add(c.getStockCode());
			}
			PriceResult prices = priceClient.getQuotes(codes);
			Map<String, Quote> quotes = prices.getQuotes();
			Map<String, BigDecimal> prev = priceClient.getPreviousCloses(quotes);

			List<Candidate> out = new ArrayList<Candidate>();
			for (Candidate c : pool) {
				Quote q = quotes.get(c.getStockCode());
				BigDecimal p = prev.get(c.getStockCode());
				if (q != null && p != null && p.signum() > 0) {
					BigDecimal rate = q.getPrice().subtract(p).multiply(BigDecimal.valueOf(100)).divide(p, 2, RoundingMode.HALF_UP);
					out.add(c.withChangeRate(rate));
				} else {
					out.add(c);
				}
			}
			return out;
		} catch (RuntimeException e) {
			logger.warn("추천 후보 시세 조회 실패, 등락률 없이 진행: {}", e.toString());
			return pool;
		}
	}

	private Set<String> heldSectors(Set<String> heldCodes) {
		Set<String> sectors = new HashSet<String>();
		if (heldCodes.isEmpty()) {
			return sectors;
		}
		// 후보 목록에 있는 보유 종목은 후보의 섹터를, 아니면 STOCK_SECTOR 테이블의 섹터를 쓴다.
		Set<String> unknown = new HashSet<String>(heldCodes);
		for (Candidate c : candidates) {
			if (heldCodes.contains(c.getStockCode())) {
				sectors.add(c.getSector());
				unknown.remove(c.getStockCode());
			}
		}
		if (!unknown.isEmpty()) {
			try {
				for (StockSector s : sectorDao.findByCodes(unknown).values()) {
					if (s.getSector() != null) {
						sectors.add(s.getSector());
					}
				}
			} catch (RuntimeException e) {
				logger.warn("보유 종목 섹터 조회 실패: {}", e.toString());
			}
		}
		return sectors;
	}

	static List<Candidate> loadCandidates() throws Exception {
		InputStream in = StockRecommendService.class.getClassLoader().getResourceAsStream(CANDIDATE_FILE);
		if (in == null) {
			logger.error("{} 파일을 찾을 수 없습니다. 종목 추천 후보가 없습니다.", CANDIDATE_FILE);
			return Collections.emptyList();
		}
		List<Candidate> list = new ArrayList<Candidate>();
		try (BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
			String line;
			while ((line = br.readLine()) != null) {
				line = line.trim();
				if (line.startsWith("﻿")) {
					line = line.substring(1);
				}
				if (line.isEmpty() || line.startsWith("#")) {
					continue;
				}
				List<String> f = splitCsv(line);
				if (f.size() < 8) {
					logger.warn("추천 후보 형식 오류로 건너뜀: {}", line);
					continue;
				}
				list.add(new Candidate(f.get(0), f.get(1), f.get(2), f.get(3), f.get(4),
						"Y".equalsIgnoreCase(f.get(5)), "Y".equalsIgnoreCase(f.get(6)), f.get(7).toUpperCase()));
			}
		}
		return Collections.unmodifiableList(list);
	}

	/** 큰따옴표로 감싼 칸(안에 쉼표 포함 가능)을 지원하는 간단한 CSV 분리. */
	static List<String> splitCsv(String line) {
		List<String> out = new ArrayList<String>();
		StringBuilder cur = new StringBuilder();
		boolean quoted = false;
		for (int i = 0; i < line.length(); i++) {
			char ch = line.charAt(i);
			if (ch == '"') {
				quoted = !quoted;
			} else if (ch == ',' && !quoted) {
				out.add(cur.toString().trim());
				cur.setLength(0);
			} else {
				cur.append(ch);
			}
		}
		out.add(cur.toString().trim());
		return out;
	}
}
