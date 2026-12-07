package com.frcalderon.shiftplanner.schedule.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.schedule.domain.DayHours;
import com.frcalderon.shiftplanner.schedule.domain.EffectiveSchedule.Source;
import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;
import com.frcalderon.shiftplanner.schedule.domain.repository.StoreDefaultHoursRepository;
import com.frcalderon.shiftplanner.schedule.domain.repository.StoreScheduleRepository;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;

@ExtendWith(MockitoExtension.class)
class StoreScheduleResolverTest {

	@Mock
	private StoreScheduleRepository schedules;

	@Mock
	private StoreDefaultHoursRepository defaultHours;

	@InjectMocks
	private StoreScheduleResolver resolver;

	private final UUID storeId = UUID.randomUUID();
	private final IsoWeek week = new IsoWeek(2026, 43);

	private static WeeklyHours open(int fromHour, int toHour) {
		return new WeeklyHours(Arrays.stream(DayOfWeek.values())
				.map(d -> DayHours.open(d, LocalTime.of(fromHour, 0), LocalTime.of(toHour, 0))).toList());
	}

	@Test
	void usesTheOverrideAndDoesNotReadTheDefaultHours() {
		given(schedules.find(storeId, week)).willReturn(Optional.of(open(10, 14)));

		var result = resolver.resolve(storeId, week);

		assertThat(result.source()).isEqualTo(Source.OVERRIDE);
		assertThat(result.hours()).isEqualTo(open(10, 14));
		assertThat(result.week()).isEqualTo(week);
		verifyNoInteractions(defaultHours);
	}

	@Test
	void fallsBackToTheConfiguredDefaultHours() {
		given(schedules.find(storeId, week)).willReturn(Optional.empty());
		given(defaultHours.findByStoreId(storeId)).willReturn(Optional.of(open(9, 18)));

		var result = resolver.resolve(storeId, week);

		assertThat(result.source()).isEqualTo(Source.DEFAULT);
		assertThat(result.hours()).isEqualTo(open(9, 18));
	}

	@Test
	void fallsBackToAllClosedWhenNothingIsConfigured() {
		given(schedules.find(storeId, week)).willReturn(Optional.empty());
		given(defaultHours.findByStoreId(storeId)).willReturn(Optional.empty());

		var result = resolver.resolve(storeId, week);

		assertThat(result.source()).isEqualTo(Source.DEFAULT);
		assertThat(result.hours()).isEqualTo(WeeklyHours.allClosed());
	}

}
