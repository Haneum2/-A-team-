package org.mnu.controller;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import javax.servlet.http.HttpSession;

import org.mnu.dao.InvestDao;
import org.mnu.disclosure.DisclosureItem;
import org.mnu.disclosure.DisclosureService;
import org.mnu.invest.InvestResult;
import org.mnu.invest.InvestType;
import org.mnu.news.NewsItem;
import org.mnu.news.NewsService;
import org.mnu.news.NewsService.NewsResult;
import org.mnu.news.sentiment.SentimentAnalyzer;
import org.mnu.news.sentiment.SentimentTag;
import org.mnu.portfolio.PortfolioService;
import org.mnu.portfolio.PortfolioService.Summary;
import org.mnu.watchlist.WatchItem;
import org.mnu.watchlist.WatchlistService;
import org.mnu.watchlist.WatchlistView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;

/**
 * 홈 대시보드: 포트폴리오 요약, 관심종목 시세, 내 종목 뉴스·공시, 투자성향 맞춤 정보를 한 화면에 모은다.
 *
 * 섹션마다 따로 데이터를 가져오고, 한 섹션이 실패해도(시세 서버·RSS·DART·DB 오류) 나머지 섹션은 그대로 보여 준다.
 * 실패한 섹션에는 xxxError 모델 속성으로 안내 문구를 넣는다.
 */
@Controller
public class HomeController {

	private static final Logger logger = LoggerFactory.getLogger(HomeController.class);

	/** 각 목록 섹션에 보여 줄 최대 건수 */
	static final int LIST_LIMIT = 5;
	/** 공시를 조회할 최대 종목 수 (DART 호출 수 제한) */
	static final int DISCLOSURE_STOCK_LIMIT = 10;

	static final String SECTION_ERROR_MSG = "정보를 불러오지 못했습니다. 잠시 후 새로고침해 주세요.";

	@Autowired private InvestDao investDao;
	@Autowired private PortfolioService portfolioService;
	@Autowired private WatchlistService watchlistService;
	@Autowired private NewsService newsService;
	@Autowired private SentimentAnalyzer sentimentAnalyzer;
	@Autowired private DisclosureService disclosureService;

	@RequestMapping(value = "/", method = RequestMethod.GET)
	public String home(Model model, HttpSession session) {
		String userId = (String) session.getAttribute("loginUser");
		if (userId == null) {
			return "redirect:/login";
		}

		// 1) 투자성향 (최근 진단 결과)
		InvestType investType = null;
		try {
			List<InvestResult> history = investDao.findByUser(userId);
			if (!history.isEmpty()) {
				InvestResult latest = history.get(0);
				investType = latest.getType();
				model.addAttribute("invest", latest);
			}
		} catch (RuntimeException e) {
			logger.error("Dashboard: invest result error", e);
		}

		// 2) 포트폴리오 요약
		Summary summary = null;
		try {
			summary = portfolioService.getSummary(userId);
			model.addAttribute("summary", summary);
		} catch (RuntimeException e) {
			logger.error("Dashboard: portfolio error", e);
			model.addAttribute("portfolioError", SECTION_ERROR_MSG);
		}

		// 3) 관심종목 시세
		WatchlistView watch = null;
		try {
			watch = watchlistService.getView(userId);
			model.addAttribute("watch", watch);
		} catch (RuntimeException e) {
			logger.error("Dashboard: watchlist error", e);
			model.addAttribute("watchError", SECTION_ERROR_MSG);
		}

		// 보유 종목을 먼저, 그다음 관심종목 (중복 제거)
		Set<String> myCodes = new LinkedHashSet<String>();
		Set<String> myNames = new LinkedHashSet<String>();
		if (summary != null) {
			for (PortfolioService.Item it : summary.getItems()) {
				myCodes.add(it.getStockCode());
				myNames.add(it.getStockName());
			}
		}
		if (watch != null) {
			for (WatchItem it : watch.getItems()) {
				myCodes.add(it.getStockCode());
				myNames.add(it.getStockName());
			}
		}
		boolean hasMyStocks = !myNames.isEmpty();
		model.addAttribute("hasMyStocks", hasMyStocks);

		// 4) 뉴스: 내 종목이 있으면 내 종목 뉴스, 없으면 경제 뉴스 전체
		List<NewsItem> news = Collections.emptyList();
		try {
			NewsResult result = hasMyStocks
					? newsService.getHoldingNews(new ArrayList<String>(myNames))
					: newsService.getAllNews();
			news = result.getItems();
			for (NewsItem item : news) {
				item.setSentiment(sentimentAnalyzer.analyze(item.getTitle()));
			}
			model.addAttribute("news", head(news, LIST_LIMIT));
			model.addAttribute("newsStale", result.isStale());
		} catch (RuntimeException e) {
			logger.error("Dashboard: news error", e);
			model.addAttribute("newsError", SECTION_ERROR_MSG);
		}

		// 5) 공시: 내 종목의 최근 공시 (DART 키가 있을 때만)
		List<DisclosureItem> disclosures = Collections.emptyList();
		if (!disclosureService.isApiKeyConfigured()) {
			model.addAttribute("disclosureKeyMissing", true);
		} else if (hasMyStocks) {
			try {
				disclosures = disclosureService.getDisclosuresFor(
						head(new ArrayList<String>(myCodes), DISCLOSURE_STOCK_LIMIT));
				model.addAttribute("disclosures", head(disclosures, LIST_LIMIT));
			} catch (RuntimeException e) {
				logger.error("Dashboard: disclosure error", e);
				model.addAttribute("disclosureError", SECTION_ERROR_MSG);
			}
		}

		// 6) 투자성향 맞춤 정보
		if (investType != null) {
			addPersonalPick(model, investType, watch, news, disclosures);
		}

		return "home";
	}

	/**
	 * 투자성향별로 가장 먼저 봐야 할 정보를 고른다.
	 * 단타형: 등락률이 큰 관심종목 / 장투형: 핵심 공시(정기보고서·증자·실적) /
	 * 배당형: 배당 관련 공시 / 안정형: 내 종목 악재 뉴스
	 */
	private void addPersonalPick(Model model, InvestType type, WatchlistView watch,
			List<NewsItem> news, List<DisclosureItem> disclosures) {
		String kind;
		String title;
		String desc;
		List<?> items;

		switch (type) {
		case SHORT:
			kind = "WATCH";
			title = "오늘 크게 움직인 관심종목";
			desc = "전일 대비 등락률이 큰 순서입니다. 단기 변동을 빠르게 확인하세요.";
			items = topMovers(watch);
			break;
		case LONG:
			kind = "DISCLOSURE";
			title = "내 종목 핵심 공시";
			desc = "사업·분기보고서, 증자, 잠정실적처럼 기업 가치에 영향을 주는 공시입니다.";
			items = filterDisclosures(disclosures, null);
			break;
		case DIVIDEND:
			kind = "DISCLOSURE";
			title = "내 종목 배당 공시";
			desc = "제목에 '배당'이 들어간 공시입니다. 배당 결정·기준일을 놓치지 마세요.";
			items = filterDisclosures(disclosures, "배당");
			break;
		default: // STABLE
			kind = "NEWS";
			title = "내 종목 악재 뉴스";
			desc = "손실 위험을 먼저 확인할 수 있도록 악재로 분류된 뉴스만 모았습니다.";
			items = negativeNews(news);
			break;
		}

		model.addAttribute("pickKind", kind);
		model.addAttribute("pickTitle", title);
		model.addAttribute("pickDesc", desc);
		model.addAttribute("pickItems", items);
	}

	/** 등락률 절댓값이 큰 순서로 정렬한 관심종목 (등락률이 없는 종목은 제외). */
	static List<WatchItem> topMovers(WatchlistView watch) {
		List<WatchItem> movers = new ArrayList<WatchItem>();
		if (watch == null) {
			return movers;
		}
		for (WatchItem it : watch.getItems()) {
			if (it.isHasChange()) {
				movers.add(it);
			}
		}
		Collections.sort(movers, new Comparator<WatchItem>() {
			@Override
			public int compare(WatchItem a, WatchItem b) {
				return b.getChangeRate().abs().compareTo(a.getChangeRate().abs());
			}
		});
		return head(movers, LIST_LIMIT);
	}

	/** keyword 가 null 이면 핵심 공시(isKey)만, 아니면 제목에 keyword 가 들어간 공시만. */
	static List<DisclosureItem> filterDisclosures(List<DisclosureItem> all, String keyword) {
		List<DisclosureItem> picked = new ArrayList<DisclosureItem>();
		for (DisclosureItem d : all) {
			boolean match = keyword == null
					? d.isKey()
					: d.getTitle() != null && d.getTitle().contains(keyword);
			if (match) {
				picked.add(d);
			}
		}
		return head(picked, LIST_LIMIT);
	}

	static List<NewsItem> negativeNews(List<NewsItem> news) {
		List<NewsItem> picked = new ArrayList<NewsItem>();
		for (NewsItem n : news) {
			if (n.getSentiment() != null && n.getSentiment().getTag() == SentimentTag.NEGATIVE) {
				picked.add(n);
			}
		}
		return head(picked, LIST_LIMIT);
	}

	static <T> List<T> head(List<T> list, int n) {
		return list.size() <= n ? list : new ArrayList<T>(list.subList(0, n));
	}
}
