package org.mnu.controller;

import java.util.List;

import javax.servlet.http.HttpSession;

import org.mnu.dao.InvestDao;
import org.mnu.invest.InvestResult;
import org.mnu.portfolio.recommend.StockRecommendService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;

/** 투자성향 맞춤 종목 추천 화면. */
@Controller
public class RecommendController {

	private static final Logger logger = LoggerFactory.getLogger(RecommendController.class);

	@Autowired private InvestDao investDao;
	@Autowired private StockRecommendService recommendService;

	@RequestMapping(value = "/recommend", method = RequestMethod.GET)
	public String recommend(@RequestParam(value = "refresh", defaultValue = "false") boolean refresh,
			HttpSession session, Model model) {
		String userId = (String) session.getAttribute("loginUser");
		if (userId == null) {
			return "redirect:/login";
		}
		try {
			List<InvestResult> history = investDao.findByUser(userId);
			if (history.isEmpty()) {
				model.addAttribute("needSurvey", true);
				return "recommend";
			}
			InvestResult invest = history.get(0);
			model.addAttribute("invest", invest);
			model.addAttribute("result", recommendService.recommend(userId, invest, refresh));
		} catch (DataAccessException e) {
			logger.error("Recommend DB error", e);
			model.addAttribute("error", LoginController.DB_ERROR_MSG);
		}
		return "recommend";
	}
}
