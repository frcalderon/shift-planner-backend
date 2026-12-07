package com.frcalderon.shiftplanner.week.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import com.frcalderon.shiftplanner.balance.application.usecase.ApplyBalanceMovementUseCase;
import com.frcalderon.shiftplanner.balance.domain.BalanceMovement;
import com.frcalderon.shiftplanner.balance.domain.BalanceMovementType;
import com.frcalderon.shiftplanner.planning.application.usecase.GetWeekPlanUseCase;
import com.frcalderon.shiftplanner.planning.domain.AssignmentHours;
import com.frcalderon.shiftplanner.planning.domain.WeekPlanEntry;
import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;
import com.frcalderon.shiftplanner.store.domain.exception.StoreNotFoundException;
import com.frcalderon.shiftplanner.week.domain.WeekClosure;
import com.frcalderon.shiftplanner.week.domain.event.WeekClosedEvent;
import com.frcalderon.shiftplanner.week.domain.exception.WeekAlreadyClosedException;
import com.frcalderon.shiftplanner.week.domain.exception.WeekNotEndedException;
import com.frcalderon.shiftplanner.week.domain.repository.WeekClosureRepository;

@ExtendWith(MockitoExtension.class)
class CloseWeekUseCaseTest {

	private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");

	@Mock
	private GetStoreUseCase getStore;

	@Mock
	private GetWeekPlanUseCase getWeekPlan;

	@Mock
	private ApplyBalanceMovementUseCase applyMovement;

	@Mock
	private WeekClosureRepository closures;

	@Mock
	private ApplicationEventPublisher events;

	private final UUID storeId = UUID.randomUUID();
	private final IsoWeek week = new IsoWeek(2026, 43);

	private CloseWeekUseCase useCase(String now) {
		var clock = Clock.fixed(Instant.parse(now), MADRID);
		return new CloseWeekUseCase(getStore, getWeekPlan, applyMovement, closures, events, clock);
	}

	private WeekPlanEntry entry(String contracted, String planned) {
		return entryOf(UUID.randomUUID(), contracted, planned);
	}

	private WeekPlanEntry entryOf(UUID employeeId, String contracted, String planned) {
		var assignment = new WeeklyAssignment(UUID.randomUUID(), storeId, employeeId, week,
				new BigDecimal(contracted), null);
		return new WeekPlanEntry(assignment, "Name", List.of(),
				new AssignmentHours(new BigDecimal(contracted), new BigDecimal(planned)));
	}

	private void applyReturnsTheMovementWithAnId() {
		given(applyMovement.apply(any())).willAnswer(invocation -> {
			var m = (BalanceMovement) invocation.getArgument(0);
			var saved = new BalanceMovement(UUID.randomUUID(), m.employeeId(), m.hoursAmount(), m.type(), m.reason(),
					m.year(), m.weekNumber(), m.storeId(), Instant.now(), "admin");
			return new ApplyBalanceMovementUseCase.Result(saved, BigDecimal.ZERO);
		});
	}

	private void closureIsSaved() {
		given(closures.save(any())).willAnswer(invocation -> {
			var c = (WeekClosure) invocation.getArgument(0);
			return new WeekClosure(UUID.randomUUID(), c.storeId(), c.week(), Instant.parse("2026-10-26T08:00:00Z"),
					"admin");
		});
	}

	@Test
	void locksChecksThePlanAppliesMovementsSavesAndPublishesInOrder() {
		var surplus = entry("10.00", "14.50");
		var deficit = entry("20.00", "5.75");
		given(closures.find(storeId, week)).willReturn(Optional.empty());
		given(getWeekPlan.get(storeId, week)).willReturn(List.of(surplus, deficit));
		applyReturnsTheMovementWithAnId();
		closureIsSaved();

		var result = useCase("2026-10-26T08:00:00Z").close(storeId, week);

		var order = inOrder(getStore, closures, getWeekPlan, applyMovement, events);
		order.verify(getStore).get(storeId);
		order.verify(closures).lockExclusive(storeId, week);
		order.verify(closures).find(storeId, week);
		order.verify(getWeekPlan).get(storeId, week);
		order.verify(applyMovement, org.mockito.Mockito.times(2)).apply(any());
		order.verify(closures).save(any());
		order.verify(events).publishEvent(any(WeekClosedEvent.class));
		assertThat(result.movements()).extracting(BalanceMovement::hoursAmount)
				.containsExactly(new BigDecimal("4.50"), new BigDecimal("-14.25"));
		assertThat(result.closure().closedBy()).isEqualTo("admin");
	}

	@Test
	void appliesMovementsInEmployeeIdOrderWhateverThePlanOrderButReportsInPlanOrder() {
		var low = UUID.fromString("00000000-0000-7000-8000-000000000001");
		var high = UUID.fromString("7fffffff-0000-7000-8000-000000000001");
		var zed = entryOf(high, "10.00", "12.00");
		var ana = entryOf(low, "10.00", "13.00");
		given(closures.find(storeId, week)).willReturn(Optional.empty());
		applyReturnsTheMovementWithAnId();
		closureIsSaved();
		var planOrderHighFirst = List.of(zed, ana);
		given(getWeekPlan.get(storeId, week)).willReturn(planOrderHighFirst);

		var result = useCase("2026-10-26T08:00:00Z").close(storeId, week);

		var captor = ArgumentCaptor.forClass(BalanceMovement.class);
		verify(applyMovement, org.mockito.Mockito.times(2)).apply(captor.capture());
		assertThat(captor.getAllValues()).extracting(BalanceMovement::employeeId).containsExactly(low, high);
		assertThat(result.movements()).extracting(BalanceMovement::employeeId).containsExactly(high, low);
	}

	@Test
	void aMovementUniqueViolationIsReportedAsAlreadyClosed() {
		given(closures.find(storeId, week)).willReturn(Optional.empty());
		given(getWeekPlan.get(storeId, week)).willReturn(List.of(entry("10.00", "12.00")));
		given(applyMovement.apply(any())).willThrow(new com.frcalderon.shiftplanner.balance.domain.exception
				.WeekClosureMovementAlreadyExistsException(UUID.randomUUID(), storeId, 2026, 43));

		assertThatThrownBy(() -> useCase("2026-10-26T08:00:00Z").close(storeId, week))
				.isInstanceOf(WeekAlreadyClosedException.class);
		verifyNoInteractions(events);
	}

	@Test
	void movementCarriesSignWeekStoreAndReason() {
		var surplus = entry("10.00", "14.50");
		given(closures.find(storeId, week)).willReturn(Optional.empty());
		given(getWeekPlan.get(storeId, week)).willReturn(List.of(surplus));
		applyReturnsTheMovementWithAnId();
		closureIsSaved();

		useCase("2026-10-26T08:00:00Z").close(storeId, week);

		var captor = ArgumentCaptor.forClass(BalanceMovement.class);
		verify(applyMovement).apply(captor.capture());
		var movement = captor.getValue();
		assertThat(movement.employeeId()).isEqualTo(surplus.assignment().employeeId());
		assertThat(movement.hoursAmount()).isEqualByComparingTo("4.50");
		assertThat(movement.type()).isEqualTo(BalanceMovementType.WEEK_CLOSURE);
		assertThat(movement.year()).isEqualTo(2026);
		assertThat(movement.weekNumber()).isEqualTo(43);
		assertThat(movement.storeId()).isEqualTo(storeId);
		assertThat(movement.reason()).isEqualTo("Week closure 2026-W43");
	}

	@Test
	void zeroDifferenceGetsNoMovementButIsInTheEvent() {
		var exact = entry("10.00", "10.00");
		var deficit = entry("8.00", "0.00");
		given(closures.find(storeId, week)).willReturn(Optional.empty());
		given(getWeekPlan.get(storeId, week)).willReturn(List.of(exact, deficit));
		applyReturnsTheMovementWithAnId();
		closureIsSaved();

		var result = useCase("2026-10-26T08:00:00Z").close(storeId, week);

		assertThat(result.movements()).hasSize(1);
		assertThat(result.movements().getFirst().hoursAmount()).isEqualByComparingTo("-8.00");
		var captor = ArgumentCaptor.forClass(WeekClosedEvent.class);
		verify(events).publishEvent(captor.capture());
		var event = captor.getValue();
		assertThat(event.closureId()).isEqualTo(result.closure().id());
		assertThat(event.storeId()).isEqualTo(storeId);
		assertThat(event.week()).isEqualTo(week);
		assertThat(event.entries()).hasSize(2);
		assertThat(event.entries().get(0)).isEqualTo(new WeekClosedEvent.Entry(exact.assignment().id(),
				exact.assignment().employeeId(), null));
		assertThat(event.entries().get(1).movementId()).isEqualTo(result.movements().getFirst().id());
	}

	@Test
	void weekWithoutAssignmentsClosesWithNoMovements() {
		given(closures.find(storeId, week)).willReturn(Optional.empty());
		given(getWeekPlan.get(storeId, week)).willReturn(List.of());
		closureIsSaved();

		var result = useCase("2026-10-26T08:00:00Z").close(storeId, week);

		assertThat(result.movements()).isEmpty();
		verifyNoInteractions(applyMovement);
		verify(closures).save(any());
	}

	@Test
	void unknownStoreIsReportedBeforeAnythingElse() {
		given(getStore.get(storeId)).willThrow(new StoreNotFoundException(storeId));

		assertThatThrownBy(() -> useCase("2026-10-26T08:00:00Z").close(storeId, week))
				.isInstanceOf(StoreNotFoundException.class);
		verifyNoInteractions(closures, getWeekPlan, applyMovement, events);
	}

	@Test
	void weekThatHasNotEndedIsRejectedWithoutLocking() {
		// Sunday 2026-10-25 23:59:59 in Madrid (CET, UTC+1)
		var useCase = useCase(java.time.ZonedDateTime.of(2026, 10, 25, 23, 59, 59, 0, MADRID).toInstant().toString());

		assertThatThrownBy(() -> useCase.close(storeId, week)).isInstanceOf(WeekNotEndedException.class)
				.hasMessage("The week has not ended yet");
		verifyNoInteractions(closures, getWeekPlan, applyMovement, events);
	}

	@Test
	void theWeekEndsAtMidnightOfSundayInTheApplicationZone() {
		given(closures.find(storeId, week)).willReturn(Optional.empty());
		given(getWeekPlan.get(storeId, week)).willReturn(List.of());
		closureIsSaved();

		// Monday 2026-10-26 00:00 in Madrid is still Sunday 23:00 UTC: the zone, not UTC, decides
		var midnight = java.time.ZonedDateTime.of(2026, 10, 26, 0, 0, 0, 0, MADRID).toInstant();
		assertThat(midnight.atOffset(ZoneOffset.UTC).getDayOfMonth()).isEqualTo(25);

		assertThat(useCase(midnight.toString()).close(storeId, week).closure()).isNotNull();
	}

	@Test
	void alreadyClosedWeekIsRejectedAfterTheLockAndBeforeReadingThePlan() {
		given(closures.find(storeId, week))
				.willReturn(Optional.of(new WeekClosure(UUID.randomUUID(), storeId, week, Instant.now(), "admin")));

		assertThatThrownBy(() -> useCase("2026-10-26T08:00:00Z").close(storeId, week))
				.isInstanceOf(WeekAlreadyClosedException.class);

		var order = inOrder(closures);
		order.verify(closures).lockExclusive(storeId, week);
		order.verify(closures).find(storeId, week);
		verifyNoInteractions(getWeekPlan, applyMovement, events);
		verify(closures, never()).save(any());
		verifyNoMoreInteractions(events);
	}

	@Test
	void aFailureWhileSavingPublishesNothing() {
		given(closures.find(storeId, week)).willReturn(Optional.empty());
		given(getWeekPlan.get(storeId, week)).willReturn(List.of());
		given(closures.save(any())).willThrow(new WeekAlreadyClosedException(storeId, week));

		assertThatThrownBy(() -> useCase("2026-10-26T08:00:00Z").close(storeId, week))
				.isInstanceOf(WeekAlreadyClosedException.class);
		verifyNoInteractions(events);
	}

}
