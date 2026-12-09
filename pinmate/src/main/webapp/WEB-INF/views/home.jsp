<%@ page language="java" contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib uri="http://java.sun.com/jsp/jstl/core" prefix="c" %>
<%@ taglib uri="http://java.sun.com/jsp/jstl/fmt" prefix="fmt" %>
<!DOCTYPE html>
<html lang="ko">
<head>
	<meta charset="UTF-8">
	<meta name="viewport" content="width=device-width, initial-scale=1">
	<title>홈 - pinmate</title>
	<link rel="stylesheet" href="${pageContext.request.contextPath}/resources/css/style.css">
	<style>
		.dash-grid { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: 20px; }
		.dash-grid .card { margin-bottom: 0; min-width: 0; }
		.dash-grid .card.full { grid-column: 1 / -1; }
		.card-head { display: flex; justify-content: space-between; align-items: baseline; gap: 12px; }
		.card-head h2 { margin-bottom: 12px; }
		.card-head a { font-size: 13px; white-space: nowrap; }
		.dash-list { margin: 0; padding: 0; list-style: none; }
		.dash-list li { display: flex; justify-content: space-between; align-items: baseline; gap: 12px; padding: 8px 0; border-bottom: 1px solid #eee; font-size: 14px; }
		.dash-list li:last-child { border-bottom: none; }
		.dash-list .main-text { flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
		.dash-list .side-text { flex-shrink: 0; color: #888; font-size: 12px; }
		.pick-card { border-left: 4px solid #2c3e50; }
		.pick-card .type-badge { font-size: 14px; padding: 3px 10px; margin: 0 8px 0 0; vertical-align: middle; }
		.badge { display: inline-block; padding: 1px 7px; border-radius: 3px; font-size: 11px; font-weight: bold; margin-right: 4px; }
		.badge-positive { background: #d4edda; color: #155724; }
		.badge-negative { background: #f8d7da; color: #721c24; }
		.empty-msg { margin: 0; color: #888; font-size: 14px; }
		.rec-cta { margin: 0 0 12px; }
		@media (max-width: 720px) { .dash-grid { grid-template-columns: minmax(0, 1fr); } }
	</style>
</head>
<body>
	<header>
		<h1>pinmate</h1>
		<nav>
			<a href="${pageContext.request.contextPath}/">홈</a>
			<a href="${pageContext.request.contextPath}/mypage">마이페이지</a>
			<a href="${pageContext.request.contextPath}/stock/search">종목</a>
			<a href="${pageContext.request.contextPath}/watchlist">관심종목</a>
			<a href="${pageContext.request.contextPath}/portfolio">포트폴리오</a>
			<a href="${pageContext.request.contextPath}/news">뉴스</a>
			<a href="${pageContext.request.contextPath}/disclosure">공시</a>
			<a href="${pageContext.request.contextPath}/notifications">알림<c:if test="${unreadNotiCount > 0}"><span class="noti-badge">${unreadNotiCount > 99 ? '99+' : unreadNotiCount}</span></c:if></a>
			<a href="${pageContext.request.contextPath}/logout">로그아웃</a>
		</nav>
	</header>

	<c:set var="ctx" value="${pageContext.request.contextPath}" />

	<main class="container wide">
		<h2><c:out value="${sessionScope.loginUser}"/>님, 환영합니다.</h2>

		<div class="dash-grid">

			<%-- 투자성향 맞춤 정보 --%>
			<section class="card full pick-card" aria-labelledby="pick-title">
				<c:choose>
					<c:when test="${empty invest}">
						<h2 id="pick-title">투자성향 맞춤 정보</h2>
						<p class="empty-msg">아직 투자성향 진단을 하지 않았습니다.
							<a href="${ctx}/survey">진단하기</a>를 하면 성향에 맞는 정보를 먼저 보여 드립니다.</p>
					</c:when>
					<c:otherwise>
						<div class="card-head">
							<h2 id="pick-title"><span class="type-badge"><c:out value="${invest.type.label}"/></span><c:out value="${pickTitle}"/></h2>
							<a href="${ctx}/survey">다시 진단</a>
						</div>
						<p class="muted" style="margin-top:0;font-size:13px;"><c:out value="${pickDesc}"/></p>
						<p class="rec-cta"><a class="btn small" href="${ctx}/recommend">내 성향에 맞는 종목 추천받기 &rarr;</a></p>
						<c:choose>
							<c:when test="${not hasMyStocks}">
								<p class="empty-msg">보유 종목이나 관심종목을 추가하면 여기에 맞춤 정보가 표시됩니다.</p>
							</c:when>
							<c:when test="${empty pickItems}">
								<p class="empty-msg">지금은 해당하는 정보가 없습니다.</p>
							</c:when>
							<c:when test="${pickKind == 'WATCH'}">
								<ul class="dash-list">
									<c:forEach items="${pickItems}" var="it">
										<li>
											<a class="main-text" href="${ctx}/stock/<c:out value='${it.stockCode}'/>"><c:out value="${it.stockName}"/></a>
											<span class="${it.changeClass}"><fmt:formatNumber value="${it.changeRate}" pattern="+0.00;-0.00"/>%</span>
										</li>
									</c:forEach>
								</ul>
							</c:when>
							<c:when test="${pickKind == 'DISCLOSURE'}">
								<ul class="dash-list">
									<c:forEach items="${pickItems}" var="d">
										<li>
											<a class="main-text" href="<c:out value='${d.dartUrl}'/>" target="_blank" rel="noopener noreferrer">[<c:out value="${d.corpName}"/>] <c:out value="${d.title}"/></a>
											<span class="side-text"><c:out value="${d.receiptDate}"/></span>
										</li>
									</c:forEach>
								</ul>
							</c:when>
							<c:otherwise>
								<ul class="dash-list">
									<c:forEach items="${pickItems}" var="n">
										<li>
											<a class="main-text" href="<c:out value='${n.link}'/>" target="_blank" rel="noopener noreferrer"><span class="badge badge-negative">악재</span><c:out value="${n.title}"/></a>
											<span class="side-text"><c:out value="${n.source}"/></span>
										</li>
									</c:forEach>
								</ul>
							</c:otherwise>
						</c:choose>
					</c:otherwise>
				</c:choose>
			</section>

			<%-- 포트폴리오 요약 --%>
			<section class="card" aria-labelledby="pf-title">
				<div class="card-head">
					<h2 id="pf-title">내 포트폴리오</h2>
					<a href="${ctx}/portfolio">전체 보기</a>
				</div>
				<c:choose>
					<c:when test="${not empty portfolioError}">
						<p class="error"><c:out value="${portfolioError}"/></p>
					</c:when>
					<c:when test="${summary.noHoldings}">
						<p class="empty-msg">보유 종목이 없습니다. <a href="${ctx}/portfolio">포트폴리오</a>에서 수량과 평단가를 입력해 보세요.</p>
					</c:when>
					<c:when test="${not summary.hasPrice}">
						<p class="empty-msg">보유 종목 <c:out value="${summary.items.size()}"/>개 · 시세를 불러오지 못해 평가금액을 계산할 수 없습니다.</p>
					</c:when>
					<c:otherwise>
						<div class="summary-grid">
							<div><span class="label">평가금액</span><strong><fmt:formatNumber value="${summary.totalEval}" pattern="#,##0"/>원</strong></div>
							<div><span class="label">평가손익</span><strong class="${summary.totalProfitClass}"><fmt:formatNumber value="${summary.totalProfit}" pattern="+#,##0;-#,##0"/>원</strong></div>
							<div><span class="label">수익률</span><strong class="${summary.totalProfitClass}"><fmt:formatNumber value="${summary.totalRate}" pattern="+0.00;-0.00"/>%</strong></div>
						</div>
						<c:if test="${summary.unpricedCount > 0}">
							<p class="muted" style="font-size:12px;">시세를 받지 못한 <c:out value="${summary.unpricedCount}"/>개 종목은 합계에서 빠졌습니다.</p>
						</c:if>
						<c:if test="${summary.stale}">
							<p class="muted" style="font-size:12px;">시세 서버 연결이 불안정해 마지막으로 받은 시세 기준입니다.</p>
						</c:if>
					</c:otherwise>
				</c:choose>
			</section>

			<%-- 관심종목 시세 --%>
			<section class="card" aria-labelledby="watch-title">
				<div class="card-head">
					<h2 id="watch-title">관심종목</h2>
					<a href="${ctx}/watchlist">전체 보기</a>
				</div>
				<c:choose>
					<c:when test="${not empty watchError}">
						<p class="error"><c:out value="${watchError}"/></p>
					</c:when>
					<c:when test="${watch.noItems}">
						<p class="empty-msg">관심종목이 없습니다. <a href="${ctx}/stock/search">종목 검색</a>에서 추가해 보세요.</p>
					</c:when>
					<c:otherwise>
						<ul class="dash-list">
							<c:forEach items="${watch.items}" var="it" end="4">
								<li>
									<a class="main-text" href="${ctx}/stock/<c:out value='${it.stockCode}'/>"><c:out value="${it.stockName}"/></a>
									<c:choose>
										<c:when test="${it.hasChange}">
											<span><fmt:formatNumber value="${it.price}" pattern="#,##0.##"/>
												<span class="${it.changeClass}">(<fmt:formatNumber value="${it.changeRate}" pattern="+0.00;-0.00"/>%)</span></span>
										</c:when>
										<c:when test="${it.priced}">
											<span><fmt:formatNumber value="${it.price}" pattern="#,##0.##"/></span>
										</c:when>
										<c:otherwise>
											<span class="muted">-</span>
										</c:otherwise>
									</c:choose>
								</li>
							</c:forEach>
						</ul>
					</c:otherwise>
				</c:choose>
			</section>

			<%-- 뉴스 --%>
			<section class="card" aria-labelledby="news-title">
				<div class="card-head">
					<h2 id="news-title"><c:out value="${hasMyStocks ? '내 종목 뉴스' : '오늘의 경제 뉴스'}"/></h2>
					<a href="${ctx}/news${hasMyStocks ? '?tab=holding' : ''}">전체 보기</a>
				</div>
				<c:choose>
					<c:when test="${not empty newsError}">
						<p class="error"><c:out value="${newsError}"/></p>
					</c:when>
					<c:when test="${empty news}">
						<p class="empty-msg">표시할 뉴스가 없습니다.</p>
					</c:when>
					<c:otherwise>
						<ul class="dash-list">
							<c:forEach items="${news}" var="n">
								<li>
									<a class="main-text" href="<c:out value='${n.link}'/>" target="_blank" rel="noopener noreferrer">
										<c:if test="${n.sentiment.tag == 'POSITIVE'}"><span class="badge badge-positive">호재</span></c:if>
										<c:if test="${n.sentiment.tag == 'NEGATIVE'}"><span class="badge badge-negative">악재</span></c:if>
										<c:out value="${n.title}"/>
									</a>
									<span class="side-text"><c:out value="${n.source}"/></span>
								</li>
							</c:forEach>
						</ul>
						<c:if test="${newsStale}">
							<p class="muted" style="font-size:12px;">일부 언론사 연결이 불안정해 이전에 받은 뉴스가 섞여 있을 수 있습니다.</p>
						</c:if>
					</c:otherwise>
				</c:choose>
			</section>

			<%-- 공시 --%>
			<section class="card" aria-labelledby="dis-title">
				<div class="card-head">
					<h2 id="dis-title">내 종목 공시</h2>
					<a href="${ctx}/disclosure">공시 검색</a>
				</div>
				<c:choose>
					<c:when test="${disclosureKeyMissing}">
						<p class="empty-msg">DART API 키가 설정되지 않아 공시를 불러올 수 없습니다.</p>
					</c:when>
					<c:when test="${not empty disclosureError}">
						<p class="error"><c:out value="${disclosureError}"/></p>
					</c:when>
					<c:when test="${not hasMyStocks}">
						<p class="empty-msg">보유 종목이나 관심종목을 추가하면 최근 3개월 공시가 표시됩니다.</p>
					</c:when>
					<c:when test="${empty disclosures}">
						<p class="empty-msg">최근 3개월 동안 내 종목의 공시가 없습니다.</p>
					</c:when>
					<c:otherwise>
						<ul class="dash-list">
							<c:forEach items="${disclosures}" var="d">
								<li>
									<a class="main-text" href="<c:out value='${d.dartUrl}'/>" target="_blank" rel="noopener noreferrer">
										<c:if test="${d.key}"><span class="key-badge">핵심</span></c:if>
										[<c:out value="${d.corpName}"/>] <c:out value="${d.title}"/>
									</a>
									<span class="side-text"><c:out value="${d.receiptDate}"/></span>
								</li>
							</c:forEach>
						</ul>
					</c:otherwise>
				</c:choose>
			</section>

		</div>
	</main>

	<footer>
		<small>&copy; pinmate · 시세 토스증권 Open API · 공시 DART · 뉴스 각 언론사 RSS (원문 링크 제공)</small>
	</footer>
</body>
</html>
