package com.frcalderon.shiftplanner.week.infrastructure.adapter.out.jpa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import com.frcalderon.shiftplanner.IntegrationTest;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.week.domain.WeekClosure;
import com.frcalderon.shiftplanner.week.domain.exception.WeekAlreadyClosedException;

@IntegrationTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class WeekClosureJpaAdapterIT {

	@Autowired
	private WeekClosureJpaAdapter adapter;

	@Autowired
	private JdbcTemplate jdbc;

	private UUID storeId;
	private final IsoWeek week = new IsoWeek(2026, 43);

	@BeforeEach
	void cleanAndCreateStore() {
		jdbc.execute("truncate table stores, employees cascade");
		storeId = UUID.randomUUID();
		jdbc.update("insert into stores (id, name, created_by, updated_by) values (?, 'Closure IT', 'test', 'test')",
				storeId);
	}

	@Test
	void savesWithGeneratedIdAndAuditedClosureAndFindsIt() {
		var saved = adapter.save(new WeekClosure(null, storeId, week, null, null));

		assertThat(saved.id()).isNotNull();
		assertThat(saved.closedAt()).isNotNull();
		assertThat(saved.closedBy()).isEqualTo("system");
		assertThat(adapter.find(storeId, week)).contains(saved);
		assertThat(adapter.find(storeId, new IsoWeek(2026, 44))).isEmpty();
		assertThat(adapter.find(UUID.randomUUID(), week)).isEmpty();
	}

	@Test
	void secondClosureOfTheSameWeekIsTranslatedToWeekAlreadyClosed() {
		adapter.save(new WeekClosure(null, storeId, week, null, null));

		assertThatThrownBy(() -> adapter.save(new WeekClosure(null, storeId, week, null, null)))
				.isInstanceOf(WeekAlreadyClosedException.class);
	}

	@Test
	void deletingTheStoreRemovesItsClosures() {
		adapter.save(new WeekClosure(null, storeId, week, null, null));

		jdbc.update("delete from stores where id = ?", storeId);

		assertThat(jdbc.queryForObject("select count(*) from week_closures", Integer.class)).isZero();
	}

}
