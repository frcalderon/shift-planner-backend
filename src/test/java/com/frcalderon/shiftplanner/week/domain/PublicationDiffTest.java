package com.frcalderon.shiftplanner.week.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.frcalderon.shiftplanner.planning.domain.AssignmentHours;
import com.frcalderon.shiftplanner.planning.domain.PlannedHours;
import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.planning.domain.WeekPlanEntry;
import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.week.domain.PublicationDiff.Status;

class PublicationDiffTest {

	private final UUID storeId = UUID.randomUUID();
	private final IsoWeek week = new IsoWeek(2026, 50);
	private final UUID ana = UUID.randomUUID();
	private final UUID bea = UUID.randomUUID();

	private Shift shift(UUID assignmentId, DayOfWeek day, String start, String end) {
		return new Shift(UUID.randomUUID(), assignmentId, day, LocalTime.parse(start), LocalTime.parse(end), null);
	}

	private WeekPlanEntry entry(UUID employeeId, String contracted, Shift... shifts) {
		var assignment = new WeeklyAssignment(UUID.randomUUID(), storeId, employeeId, week, new BigDecimal(contracted),
				null);
		var list = List.of(shifts);
		return new WeekPlanEntry(assignment, "Name", list,
				new AssignmentHours(assignment.contractedHours(), PlannedHours.of(list)));
	}

	private WeekPublication publication(WeekPlanEntry... entries) {
		return new WeekPublication(UUID.randomUUID(), storeId, week, null, "admin",
				java.util.Arrays.stream(entries).map(PublishedEmployee::from).toList());
	}

	private Status statusOf(PublicationDiff diff, UUID employeeId) {
		return diff.changes().stream().filter(c -> c.employeeId().equals(employeeId)).findFirst().orElseThrow()
				.status();
	}

	@Test
	void withoutAPreviousPublicationEveryoneIsNew() {
		var plan = List.of(entry(ana, "8"), entry(bea, "10"));

		var diff = PublicationDiff.of(Optional.empty(), plan);

		assertThat(diff.changes()).extracting(PublicationDiff.Change::status).containsOnly(Status.NEW);
		assertThat(diff.notified()).hasSize(2);
		assertThat(diff.snapshot()).hasSize(2);
	}

	@Test
	void unchangedContentIsNotNotified() {
		var before = entry(ana, "8", shift(UUID.randomUUID(), DayOfWeek.MONDAY, "09:00", "13:00"));
		var now = entry(ana, "8", shift(UUID.randomUUID(), DayOfWeek.MONDAY, "09:00", "13:00"));

		var diff = PublicationDiff.of(Optional.of(publication(before)), List.of(now));

		assertThat(statusOf(diff, ana)).isEqualTo(Status.UNCHANGED);
		assertThat(diff.notified()).isEmpty();
		assertThat(diff.snapshot()).hasSize(1);
	}

	@Test
	void shiftsDeletedAndRecreatedIdenticalCountAsUnchanged() {
		var assignmentId = UUID.randomUUID();
		var before = entry(ana, "8", shift(assignmentId, DayOfWeek.TUESDAY, "10:00", "14:00"));
		var recreated = entry(ana, "8", shift(assignmentId, DayOfWeek.TUESDAY, "10:00", "14:00"));

		assertThat(statusOf(PublicationDiff.of(Optional.of(publication(before)), List.of(recreated)), ana))
				.isEqualTo(Status.UNCHANGED);
	}

	@Test
	void movedAddedOrDeletedShiftsAreUpdated() {
		var a = UUID.randomUUID();
		var before = entry(ana, "8", shift(a, DayOfWeek.MONDAY, "09:00", "13:00"));
		var published = Optional.of(publication(before));

		var moved = entry(ana, "8", shift(a, DayOfWeek.MONDAY, "09:15", "13:00"));
		var added = entry(ana, "8", shift(a, DayOfWeek.MONDAY, "09:00", "13:00"),
				shift(a, DayOfWeek.WEDNESDAY, "09:00", "13:00"));
		var deleted = entry(ana, "8");

		assertThat(statusOf(PublicationDiff.of(published, List.of(moved)), ana)).isEqualTo(Status.UPDATED);
		assertThat(statusOf(PublicationDiff.of(published, List.of(added)), ana)).isEqualTo(Status.UPDATED);
		assertThat(statusOf(PublicationDiff.of(published, List.of(deleted)), ana)).isEqualTo(Status.UPDATED);
	}

	@Test
	void contractedHoursDifferByValueNotByScale() {
		var published = Optional.of(publication(entry(ana, "30")));

		assertThat(statusOf(PublicationDiff.of(published, List.of(entry(ana, "30.00"))), ana))
				.isEqualTo(Status.UNCHANGED);
		assertThat(statusOf(PublicationDiff.of(published, List.of(entry(ana, "30.25"))), ana))
				.isEqualTo(Status.UPDATED);
	}

	@Test
	void shiftOrderDoesNotMatter() {
		var a = UUID.randomUUID();
		var before = entry(ana, "8", shift(a, DayOfWeek.MONDAY, "09:00", "13:00"),
				shift(a, DayOfWeek.MONDAY, "17:00", "21:00"));
		var reordered = entry(ana, "8", shift(a, DayOfWeek.MONDAY, "17:00", "21:00"),
				shift(a, DayOfWeek.MONDAY, "09:00", "13:00"));

		assertThat(statusOf(PublicationDiff.of(Optional.of(publication(before)), List.of(reordered)), ana))
				.isEqualTo(Status.UNCHANGED);
	}

	@Test
	void anEmployeeWithoutAssignmentAnymoreIsRemovedAndNotified() {
		var published = Optional.of(publication(entry(ana, "8"), entry(bea, "10")));

		var diff = PublicationDiff.of(published, List.of(entry(ana, "8")));

		var removed = diff.changes().stream().filter(c -> c.status() == Status.REMOVED).toList();
		assertThat(removed).singleElement().satisfies(change -> {
			assertThat(change.employeeId()).isEqualTo(bea);
			assertThat(change.entry()).isNull();
			assertThat(change.current()).isNull();
		});
		assertThat(diff.notified()).extracting(PublicationDiff.Change::employeeId).containsExactly(bea);
		assertThat(diff.snapshot()).extracting(PublishedEmployee::employeeId).containsExactly(ana);
	}

	@Test
	void newEmployeesAreNewAndEmptyPlanRemovesEveryone() {
		var published = Optional.of(publication(entry(ana, "8")));

		var added = PublicationDiff.of(published, List.of(entry(ana, "8"), entry(bea, "10")));
		var emptied = PublicationDiff.of(published, List.of());

		assertThat(statusOf(added, bea)).isEqualTo(Status.NEW);
		assertThat(statusOf(added, ana)).isEqualTo(Status.UNCHANGED);
		assertThat(emptied.changes()).extracting(PublicationDiff.Change::status).containsExactly(Status.REMOVED);
		assertThat(emptied.snapshot()).isEmpty();
	}

}
