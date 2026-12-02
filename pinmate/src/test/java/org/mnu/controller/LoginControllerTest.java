package org.mnu.controller;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

import org.junit.Before;
import org.junit.Test;
import org.mnu.dao.MemberDao;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.ui.ExtendedModelMap;

/**
 * LoginController 세션 고정(Session Fixation) 방어 테스트 (Spring Context·DB 불필요).
 * Servlet 2.5 API 에 맞춘 최소한의 가짜 request/session 을 Proxy 로 만든다.
 */
public class LoginControllerTest {

	private static final String PW = "pass!word1";

	private LoginController controller;
	private FakeRequest req;

	@Before
	public void setUp() throws Exception {
		final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
		final String hash = encoder.encode(PW);

		MemberDao dao = new MemberDao() {
			@Override public String findPasswordHash(String userId) {
				return "user1".equals(userId) ? hash : null;
			}
			@Override public void insert(String userId, String passwordHash) { }
		};

		controller = new LoginController();
		inject(controller, "memberDao", dao);
		inject(controller, "passwordEncoder", encoder);
		req = new FakeRequest();
	}

	@Test
	public void 로그인_성공시_기존세션을_폐기하고_새세션을_발급() {
		FakeSession before = req.newSession();
		before.attrs.put("attackerPlanted", "x");

		String view = controller.login("user1", PW, req.proxy(), new ExtendedModelMap());

		assertEquals("redirect:/", view);
		assertTrue("기존 세션은 무효화되어야 함", before.invalidated);
		assertNotSame("세션 ID 가 바뀌어야 함", before, req.current);
		assertEquals("user1", req.current.attrs.get("loginUser"));
		assertNull("기존 세션 속성은 넘어오지 않아야 함", req.current.attrs.get("attackerPlanted"));
	}

	@Test
	public void 로그인_실패시_세션은_그대로() {
		FakeSession before = req.newSession();

		String view = controller.login("user1", "wrong!pass1", req.proxy(), new ExtendedModelMap());

		assertEquals("login", view);
		assertFalse(before.invalidated);
		assertNull(before.attrs.get("loginUser"));
	}

	@Test
	public void 회원가입_성공시에도_새세션을_발급() {
		FakeSession before = req.newSession();

		String view = controller.register("newbie", PW, PW, req.proxy(), new ExtendedModelMap());

		assertEquals("redirect:/survey", view);
		assertTrue(before.invalidated);
		assertEquals("newbie", req.current.attrs.get("loginUser"));
	}

	@Test
	public void 세션이_없을때도_정상_발급() {
		LoginController.startAuthenticatedSession(req.proxy(), "user1");

		assertEquals("user1", req.current.attrs.get("loginUser"));
	}

	// ── 테스트용 가짜 객체 ─────────────────────────────────────

	private static void inject(Object target, String field, Object value) throws Exception {
		Field f = target.getClass().getDeclaredField(field);
		f.setAccessible(true);
		f.set(target, value);
	}

	private static final AtomicInteger IDS = new AtomicInteger();

	private static final class FakeSession {
		final String id = "S" + IDS.incrementAndGet();
		final Map<String, Object> attrs = new HashMap<String, Object>();
		boolean invalidated;

		HttpSession proxy(final FakeRequest owner) {
			return (HttpSession) Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[] { HttpSession.class }, (p, m, args) -> {
						switch (m.getName()) {
						case "getId": return id;
						case "getAttribute": return attrs.get(args[0]);
						case "setAttribute": attrs.put((String) args[0], args[1]); return null;
						case "removeAttribute": attrs.remove(args[0]); return null;
						case "invalidate":
							invalidated = true;
							if (owner.current == this) owner.current = null;
							return null;
						default: throw new UnsupportedOperationException(m.getName());
						}
					});
		}
	}

	private static final class FakeRequest {
		FakeSession current;

		FakeSession newSession() {
			current = new FakeSession();
			return current;
		}

		HttpServletRequest proxy() {
			return (HttpServletRequest) Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[] { HttpServletRequest.class }, (p, m, args) -> {
						if ("getSession".equals(m.getName())) {
							boolean create = args == null || (Boolean) args[0];
							if (current == null && create) newSession();
							return current == null ? null : current.proxy(this);
						}
						throw new UnsupportedOperationException(m.getName());
					});
		}
	}
}
