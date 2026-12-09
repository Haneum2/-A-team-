package org.mnu.disclosure;

import static org.junit.Assert.assertTrue;

import java.lang.reflect.Field;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.junit.Test;

/**
 * DisclosureService 종료 처리 테스트 (네트워크·Spring Context 불필요).
 */
public class DisclosureServiceTest {

	@Test
	public void API키가_없으면_destroy는_아무것도_하지않음() {
		DisclosureService service = new DisclosureService();
		service.afterPropertiesSet(); // 키 미설정 → 스케줄러 생성 안 함
		service.destroy();            // NPE 없이 끝나야 함
	}

	@Test
	public void destroy시_스케줄러_스레드가_종료됨() throws Exception {
		DisclosureService service = new DisclosureService();
		ScheduledExecutorService sched = Executors.newSingleThreadScheduledExecutor();
		sched.scheduleWithFixedDelay(() -> { }, 24L, 24L, TimeUnit.HOURS);

		Field f = DisclosureService.class.getDeclaredField("scheduler");
		f.setAccessible(true);
		f.set(service, sched);

		service.destroy();

		assertTrue(sched.isShutdown());
		assertTrue(sched.isTerminated());
	}
}
