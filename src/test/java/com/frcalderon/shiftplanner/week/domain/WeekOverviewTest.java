package com.frcalderon.shiftplanner.week.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.frcalderon.shiftplanner.planning.domain.AssignmentHours;
import com.frcalderon.shiftplanner.planning.domain.PlannedHours;
import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.planning.domain.WeekPlanEntry;
import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.schedule.domain.EffectiveSchedule;
import com.frcalderon.shiftplanner.schedule.domain.WeeklyHours;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;

import static java.time.DayOfWeek.FRIDAY;
import static java.time.DayOfWeek.MONDAY;
import static java.time.DayOfWeek.TUESDAY;

class WeekOverviewTest {

	private final UUID storeId = UUID.randomUUID();
	private final IsoWeek week = new IsoWeek(2026, 43);
	private final EffectiveSchedule schedule = new EffectiveSchedule(week, EffectiveSchedule.Source.DEFAULT,
			WeeklyHours.allClosed());

	private static BigDecimal hours(String value) {
		return new BigDecimal(value);
	}

	private static String[] shift(DayOfWeek day, String start, String end) {
		return new String[] { day.name(), start, end };
	}

	private WeekPlanEntry entry(String name, String contracted, String[]... shiftSpecs) {
		var assignment = new WeeklyAssignment(UUID.randomUUID(), storeId, UUID.randomUUID(), week, hours(contracted),
				null);
		List<Shift> shifts = new ArrayList<>();
		for (var spec : shiftSpecs) {
			shifts.add(new Shift(UUID.randomUUID(), assignment.id(), DayOfWeek.valueOf(spec[0]),
					LocalTime.parse(spec[1]), LocalTime.parse(spec[2]), null));
		}
		return new WeekPlanEntry(assignment, name, shifts,
				new AssignmentHours(assignment.contractedHours(), PlannedHours.of(shifts)));
	}

	@Test
	void emptyWeekHasSevenZeroDaysAndZeroTotals() {
		var overview = WeekOverview.of(storeId, schedule, List.of(), Optional.empty());

		assertThat(overview.assignments()).isEmpty();
		assertThat(overview.totals().days()).extracting(WeekOverview.DayTotal::day)
				.containsExactly(DayOfWeek.values());
		assertThat(overview.totals().days()).allSatisfy(d -> assertThat(d.plannedHours()).isEqualTo(hours("0.00")));
		assertThat(overview.totals().plannedHours()).isEqualTo(hours("0.00"));
		assertThat(overview.totals().contractedHours()).isEqualTo(hours("0.00"));
		assertThat(overview.totals().difference()).isEqualTo(hours("0.00"));
		assertThat(overview.week()).isEqualTo(week);
	}

	@Test
	void splitShiftsAddUpOnTheirDayAndCountAsOneDayWorked() {
		var ana = entry("Ana", "10", shift(MONDAY, "09:00", "13:00"), shift(MONDAY, "17:00", "21:00"));

		var overview = WeekOverview.of(storeId, schedule, List.of(ana), Optional.empty());

		var item = overview.assignments().getFirst();
		assertThat(item.hours().plannedHours()).isEqualTo(hours("8.00"));
		assertThat(item.daysWorked()).isEqualTo(1);
		assertThat(item.daysOff()).isEqualTo(6);
		assertThat(overview.totals().days().getFirst().plannedHours()).isEqualTo(hours("8.00"));
		assertThat(overview.totals().days().get(1).plannedHours()).isEqualTo(hours("0.00"));
	}

	@Test
	void quarterHoursKeepTwoDecimalsAndTotalsSumAcrossEmployees() {
		var ana = entry("Ana", "10", shift(MONDAY, "09:45", "14:00"), shift(FRIDAY, "10:00", "10:15"));
		var bea = entry("Bea", "20.50", shift(MONDAY, "09:00", "13:00"), shift(TUESDAY, "09:00", "10:30"));
		var carlos = entry("Carlos", "5");

		var overview = WeekOverview.of(storeId, schedule, List.of(ana, bea, carlos), Optional.empty());

		var days = overview.totals().days();
		assertThat(days.get(0).plannedHours()).isEqualTo(hours("8.25"));
		assertThat(days.get(1).plannedHours()).isEqualTo(hours("1.50"));
		assertThat(days.get(4).plannedHours()).isEqualTo(hours("0.25"));
		assertThat(overview.totals().plannedHours()).isEqualTo(hours("10.00"));
		assertThat(overview.totals().contractedHours()).isEqualTo(hours("35.50"));
		assertThat(overview.totals().difference()).isEqualTo(hours("-25.50"));
		assertThat(overview.assignments()).extracting(WeekOverview.AssignmentOverview::daysWorked)
				.containsExactly(2, 2, 0);
	}

	@Test
	void employeeWithoutShiftsHasZeroPlannedAllDaysOffAndFullNegativeDifference() {
		var overview = WeekOverview.of(storeId, schedule, List.of(entry("Ana", "30")), Optional.empty());

		var item = overview.assignments().getFirst();
		assertThat(item.hours().plannedHours()).isEqualTo(hours("0.00"));
		assertThat(item.hours().difference()).isEqualTo(hours("-30.00"));
		assertThat(item.daysWorked()).isZero();
		assertThat(item.daysOff()).isEqualTo(7);
	}

	@Test
	void keepsTheScheduleAndTheOrderOfTheEntries() {
		var zoe = entry("Zoe", "1");
		var ana = entry("Ana", "1");

		var overview = WeekOverview.of(storeId, schedule, List.of(zoe, ana), Optional.empty());

		assertThat(overview.schedule()).isSameAs(schedule);
		assertThat(overview.assignments()).extracting(WeekOverview.AssignmentOverview::employeeName)
				.containsExactly("Zoe", "Ana");
	}

}
