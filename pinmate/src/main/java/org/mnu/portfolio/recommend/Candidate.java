package org.mnu.portfolio.recommend;

import java.math.BigDecimal;

/**
 * 추천 후보 종목 한 개. 정적 정보는 recommend-candidates.csv 에서 읽고,
 * 등락률(changeRate)은 추천할 때마다 시세로 채운다. (시세를 못 받으면 null)
 */
public class Candidate {

	private final String stockCode;
	private final String stockName;
	private final String market;
	private final String sector;
	private final String theme;
	private final boolean dividend;
	private final boolean growth;
	/** H / M / L */
	private final String volatility;

	private BigDecimal changeRate;

	public Candidate(String stockCode, String stockName, String market, String sector, String theme,
			boolean dividend, boolean growth, String volatility) {
		this.stockCode = stockCode;
		this.stockName = stockName;
		this.market = market;
		this.sector = sector;
		this.theme = theme;
		this.dividend = dividend;
		this.growth = growth;
		this.volatility = volatility;
	}

	/** 같은 정적 정보에 등락률만 새로 채운 사본 (후보 목록 원본은 여러 요청이 공유하므로 바꾸지 않는다). */
	Candidate withChangeRate(BigDecimal rate) {
		Candidate c = new Candidate(stockCode, stockName, market, sector, theme, dividend, growth, volatility);
		c.changeRate = rate;
		return c;
	}

	public String getStockCode() { return stockCode; }
	public String getStockName() { return stockName; }
	public String getMarket() { return market; }
	public String getSector() { return sector; }
	public String getTheme() { return theme; }
	public boolean isDividend() { return dividend; }
	public boolean isGrowth() { return growth; }
	public String getVolatility() { return volatility; }
	public BigDecimal getChangeRate() { return changeRate; }
}
