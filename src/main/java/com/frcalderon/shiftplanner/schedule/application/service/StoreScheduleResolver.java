package com.frcalderon.shiftplanner.schedule.application.service;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.schedule.domain.EffectiveSchedule;
import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;
import com.frcalderon.shiftplanner.schedule.domain.repository.StoreDefaultHoursRepository;
import com.frcalderon.shiftplanner.schedule.domain.repository.StoreScheduleRepository;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;

/**
 * Entry point for other contexts: it does not check that the store exists, the caller must have done it.
 */
@Service
@Transactional(readOnly = true)
public class StoreScheduleResolver {

	private final StoreScheduleRepository schedules;
	private final StoreDefaultHoursRepository defaultHours;

	public StoreScheduleResolver(StoreScheduleRepository schedules, StoreDefaultHoursRepository defaultHours) {
		this.schedules = schedules;
		this.defaultHours = defaultHours;
	}

	public EffectiveSchedule resolve(UUID storeId, IsoWeek week) {
		return schedules.find(storeId, week)
				.map(hours -> new EffectiveSchedule(week, EffectiveSchedule.Source.OVERRIDE, hours))
				.orElseGet(() -> new EffectiveSchedule(week, EffectiveSchedule.Source.DEFAULT,
						defaultHours.findByStoreId(storeId).orElseGet(WeeklyHours::allClosed)));
	}

}
