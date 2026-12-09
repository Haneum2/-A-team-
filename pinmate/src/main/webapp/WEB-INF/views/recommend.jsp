<%@ page language="java" contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib uri="http://java.sun.com/jsp/jstl/core" prefix="c" %>
<%@ taglib uri="http://java.sun.com/jsp/jstl/fmt" prefix="fmt" %>
<!DOCTYPE html>
<html lang="ko">
<head>
	<meta charset="UTF-8">
	<meta name="viewport" content="width=device-width, initial-scale=1">
	<title>종목 추천 - pinmate</title>
	<link rel="stylesheet" href="${pageContext.request.contextPath}/resources/css/style.css">
	<style>
		.rec-head { display: flex; justify-content: space-between; align-items: center; gap: 12px; flex-wrap: wrap; }
		.rec-head .type-badge { font-size: 14px; padding: 3px 10px; margin: 0 8px 0 0; vertical-align: middle; }
		.source-badge { display: inline-block; padding: 2px 8px; border-radius: 10px; font-size: 12px; font-weight: bold; }
		.source-ai { background: #e8eaf6; color: #283593; }
		.source-rule { background: #eceff1; color: #455a64; }
		.rec-list { margin: 0; padding: 0; list-style: none; counter-reset: rec; }
		.rec-list li { position: relative; padding: 14px 0 14px 40px; border-bottom: 1px solid #eee; }
		.rec-list li:last-child { border-bottom: none; }
		.rec-list li::before { counter-increment: rec; content: counter(rec); position: absolute; left: 0; top: 14px;
			width: 26px; height: 26px; border-radius: 50%; background: #2c3e50; color: #fff; text-align: center; line-height: 26px; font-size: 13px; }
		.rec-name { font-size: 16px; font-weight: bold; }
		.rec-name a { color: #2c3e50; text-decoration: none; }
		.rec-name a:hover { text-decoration: underline; }
		.rec-meta { margin: 4px 0 6px; display: flex; flex-wrap: wrap; gap: 6px; align-items: center; font-size: 13px; }
		.rec-reason { margin: 0; font-size: 14px; color: #444; line-height: 1.5; }
		.disclaimer { margin: 16px 0 0; padding: 10px 12px; background: #fafafa; border: 1px solid #eee; border-radius: 4px; font-size: 12px; color: #888; line-height: 1.6; }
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
		<a class="back-link" href="${ctx}/">&larr; 홈으로</a>

		<c:if test="${not empty error}"><p class="error"><c:out value="${error}"/></p></c:if>

		<c:choose>
			<c:when test="${needSurvey}">
				<div class="card">
					<h2>투자성향 맞춤 종목 추천</h2>
					<p class="info-msg">종목을 추천하려면 먼저 투자성향 진단이 필요합니다.</p>
					<p><a class="btn" href="${ctx}/survey">투자성향 진단하기</a></p>
				</div>
			</c:when>
			<c:when test="${not empty result}">
				<div class="card">
					<div class="rec-head">
						<h2><span class="type-badge"><c:out value="${invest.type.label}"/></span>맞춤 종목 추천</h2>
						<c:choose>
							<c:when test="${result.ai}"><span class="source-badge source-ai">AI 분석</span></c:when>
							<c:otherwise><span class="source-badge source-rule">기본 추천</span></c:otherwise>
						</c:choose>
					</div>
					<p class="muted" style="margin-top:0;font-size:13px;"><c:out value="${invest.type.description}"/></p>

					<c:if test="${not empty result.fallbackReason}">
						<div class="stale-banner"><c:out value="${result.fallbackReason}"/></div>
					</c:if>

					<c:choose>
						<c:when test="${empty result.items}">
							<p class="info-msg">지금은 추천할 종목이 없습니다.</p>
						</c:when>
						<c:otherwise>
							<ol class="rec-list">
								<c:forEach items="${result.items}" var="it">
									<li>
										<div class="rec-name">
											<a href="${ctx}/stock/<c:out value='${it.stockCode}'/>"><c:out value="${it.stockName}"/></a>
											<small class="muted"><c:out value="${it.stockCode}"/></small>
										</div>
										<div class="rec-meta">
											<span class="tag"><c:out value="${it.sector}"/></span>
											<c:if test="${it.dividend}"><span class="tag">배당주</span></c:if>
											<span class="tag"><c:out value="${it.volatilityLabel}"/></span>
											<c:if test="${it.hasChange}">
												<span class="${it.changeClass}">오늘 <fmt:formatNumber value="${it.changeRate}" pattern="+0.00;-0.00"/>%</span>
											</c:if>
										</div>
										<p class="rec-reason"><c:out value="${it.reason}"/></p>
									</li>
								</c:forEach>
							</ol>
						</c:otherwise>
					</c:choose>

					<p class="dart-footer">
						추천 시각: <c:out value="${result.generatedAt}"/> · 같은 결과를 1시간 동안 보여 줍니다.
						<a href="${ctx}/recommend?refresh=true">다시 추천받기</a>
					</p>
					<p class="disclaimer">
						이 추천은 투자성향과 종목의 일반적인 특성(섹터, 배당, 변동성 등)을 바탕으로 한 <strong>참고용 정보이며 투자 권유가 아닙니다.</strong>
						<c:if test="${result.ai}">AI가 작성한 설명은 사실과 다를 수 있습니다. </c:if>
						투자 결정과 그 결과에 대한 책임은 투자자 본인에게 있습니다.
					</p>
				</div>
			</c:when>
		</c:choose>
	</main>
</body>
</html>
