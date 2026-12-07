package com.frcalderon.shiftplanner.schedule.application.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.frcalderon.shiftplanner.schedule.domain.ScheduledShift;
import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;
import com.frcalderon.shiftplanner.schedule.domain.exception.ScheduleConflictsWithShiftsException;
import com.frcalderon.shiftplanner.schedule.domain.repository.ScheduledShiftsQuery;
import com.frcalderon.shiftplanner.schedule.domain.repository.StoreDefaultHoursRepository;
import com.frcalderon.shiftplanner.schedule.domain.repository.StoreScheduleRepository;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.domain.WeekLockGuard;

@Service
public class ScheduleChangeGuard {

	private final ScheduledShiftsQuery scheduledShifts;
	private final StoreScheduleRepository schedules;
	private final StoreDefaultHoursRepository defaultHours;
	private final WeekLockGuard weekLock;
	private final Clock clock;

	public ScheduleChangeGuard(ScheduledShiftsQuery scheduledShifts, StoreScheduleRepository schedules,
			StoreDefaultHoursRepository defaultHours, WeekLockGuard weekLock, Clock clock) {
		this.scheduledShifts = scheduledShifts;
		this.schedules = schedules;
		this.defaultHours = defaultHours;
		this.weekLock = weekLock;
		this.clock = clock;
	}

	public void checkDefaultHours(UUID storeId, WeeklyHours newDefault) {
		var from = IsoWeek.of(LocalDate.now(clock));
		var shifts = scheduledShifts.findByStoreFromWeek(storeId, from);
		var affectedWeeks = affectedWeeks(storeId, from, shifts);
		reject(shifts.stream().filter(shift -> affectedWeeks.contains(shift.week())).toList(), newDefault);
	}

	public void checkWeekOverride(UUID storeId, IsoWeek week, WeeklyHours newHours) {
		reject(scheduledShifts.findByStoreAndWeek(storeId, week), newHours);
	}

	public void checkOverrideRemoval(UUID storeId, IsoWeek week) {
		reject(scheduledShifts.findByStoreAndWeek(storeId, week),
				defaultHours.findByStoreId(storeId).orElseGet(WeeklyHours::allClosed));
	}

	// Weeks with their own override do not depend on the default hours; closed weeks are history
	private Set<IsoWeek> affectedWeeks(UUID storeId, IsoWeek from, List<ScheduledShift> shifts) {
		Set<IsoWeek> weeks = shifts.stream().map(ScheduledShift::week).collect(Collectors.toCollection(LinkedHashSet::new));
		if (weeks.isEmpty()) {
			return weeks;
		}
		weeks.removeAll(schedules.findOverrideWeeksFrom(storeId, from));
		weeks.removeAll(weekLock.closedWeeks(storeId, weeks));
		return weeks;
	}

	private void reject(List<ScheduledShift> shifts, WeeklyHours hours) {
		var conflicts = shifts.stream()
				.filter(shift -> !hours.forDay(shift.day()).contains(shift.startTime(), shift.endTime()))
				.map(ScheduledShift::shiftId).toList();
		if (!conflicts.isEmpty()) {
			throw new ScheduleConflictsWithShiftsException(conflicts);
		}
	}

}
