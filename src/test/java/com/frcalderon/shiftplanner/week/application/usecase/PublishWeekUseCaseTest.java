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
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import com.frcalderon.shiftplanner.planning.application.usecase.GetWeekPlanUseCase;
import com.frcalderon.shiftplanner.planning.domain.AssignmentHours;
import com.frcalderon.shiftplanner.planning.domain.PlannedHours;
import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.planning.domain.WeekPlanEntry;
import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.domain.exception.WeekClosedException;
import com.frcalderon.shiftplanner.shared.domain.security.CurrentUser;
import com.frcalderon.shiftplanner.shared.domain.security.CurrentUserProvider;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;
import com.frcalderon.shiftplanner.store.domain.exception.StoreAccessDeniedException;
import com.frcalderon.shiftplanner.week.domain.PublishedEmployee;
import com.frcalderon.shiftplanner.week.domain.WeekClosure;
import com.frcalderon.shiftplanner.week.domain.WeekPublication;
import com.frcalderon.shiftplanner.week.domain.event.WeekPublishedEvent;
import com.frcalderon.shiftplanner.week.domain.exception.WeekAlreadyEndedException;
import com.frcalderon.shiftplanner.week.domain.exception.WeekWithoutAssignmentsException;
import com.frcalderon.shiftplanner.week.domain.repository.WeekClosureRepository;
import com.frcalderon.shiftplanner.week.domain.repository.WeekPublicationRepository;

@ExtendWith(MockitoExtension.class)
class PublishWeekUseCaseTest {

	private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
	private static final String MONDAY_OF_WEEK_50 = "2026-12-07T09:00:00Z";

	@Mock
	private GetStoreUseCase getStore;

	@Mock
	private GetWeekPlanUseCase getWeekPlan;

	@Mock
	private WeekClosureRepository closures;

	@Mock
	private WeekPublicationRepository publications;

	@Mock
	private CurrentUserProvider currentUser;

	@Mock
	private ApplicationEventPublisher events;

	private final UUID storeId = UUID.randomUUID();
	private final IsoWeek week = new IsoWeek(2026, 50);

	private PublishWeekUseCase useCase(String now) {
		return new PublishWeekUseCase(getStore, getWeekPlan, closures, publications, currentUser, events,
				Clock.fixed(Instant.parse(now), MADRID));
	}

	private WeekPlanEntry entry(UUID employeeId, String contracted, boolean withShift) {
		var assignment = new WeeklyAssignment(UUID.randomUUID(), storeId, employeeId, week, new BigDecimal(contracted),
				null);
		var shifts = withShift ? List.of(new Shift(UUID.randomUUID(), assignment.id(), DayOfWeek.MONDAY,
				LocalTime.of(9, 0), LocalTime.of(13, 0), null)) : List.<Shift>of();
		return new WeekPlanEntry(assignment, "Name", shifts,
				new AssignmentHours(assignment.contractedHours(), PlannedHours.of(shifts)));
	}

	private void saveReturnsAnIdentifiedPublication() {
		given(publications.save(any())).willAnswer(invocation -> {
			var p = (WeekPublication) invocation.getArgument(0);
			return new WeekPublication(p.id() == null ? UUID.randomUUID() : p.id(), p.storeId(), p.week(),
					p.publishedAt(), p.publishedBy(), p.employees());
		});
	}

	@Test
	void checksStoreLocksChecksStateReadsThePlanSavesAndPublishesInOrder() {
		var ana = entry(UUID.randomUUID(), "8", true);
		given(closures.find(storeId, week)).willReturn(Optional.empty());
		given(publications.find(storeId, week)).willReturn(Optional.empty());
		given(getWeekPlan.get(storeId, week)).willReturn(List.of(ana));
		given(currentUser.current()).willReturn(Optional.of(new CurrentUser("sub", "laura", java.util.Set.of())));
		saveReturnsAnIdentifiedPublication();

		var result = useCase(MONDAY_OF_WEEK_50).publish(storeId, week);

		var order = inOrder(getStore, closures, publications, getWeekPlan, events);
		order.verify(getStore).get(storeId);
		order.verify(closures).lockExclusive(storeId, week);
		order.verify(closures).find(storeId, week);
		order.verify(publications).find(storeId, week);
		order.verify(getWeekPlan).get(storeId, week);
		order.verify(publications).save(any());
		order.verify(events).publishEvent(any(WeekPublishedEvent.class));
		assertThat(result.publication().publishedAt()).isEqualTo(Instant.parse(MONDAY_OF_WEEK_50));
		assertThat(result.publication().publishedBy()).isEqualTo("laura");
		assertThat(result.notifiedEmployeeIds()).containsExactly(ana.assignment().employeeId());
	}

	@Test
	void withoutUserThePublisherIsSystem() {
		given(closures.find(storeId, week)).willReturn(Optional.empty());
		given(publications.find(storeId, week)).willReturn(Optional.empty());
		given(getWeekPlan.get(storeId, week)).willReturn(List.of(entry(UUID.randomUUID(), "8", true)));
		given(currentUser.current()).willReturn(Optional.empty());
		saveReturnsAnIdentifiedPublication();

		assertThat(useCase(MONDAY_OF_WEEK_50).publish(storeId, week).publication().publishedBy()).isEqualTo("system");
	}

	@Test
	void anInaccessibleStoreTouchesNothingElse() {
		org.mockito.Mockito.doThrow(new StoreAccessDeniedException()).when(getStore).get(storeId);

		assertThatThrownBy(() -> useCase(MONDAY_OF_WEEK_50).publish(storeId, week))
				.isInstanceOf(StoreAccessDeniedException.class);

		verifyNoInteractions(closures, publications, getWeekPlan, events);
	}

	@Test
	void aClosedWeekIsRejectedBeforeCheckingThatItEndedAndSavesNothing() {
		given(closures.find(storeId, week)).willReturn(Optional.of(new WeekClosure(UUID.randomUUID(), storeId, week,
				Instant.parse("2026-12-01T00:00:00Z"), "admin")));

		// the clock is past the week: WEEK_CLOSED must win over WEEK_ALREADY_ENDED
		assertThatThrownBy(() -> useCase("2026-12-20T09:00:00Z").publish(storeId, week))
				.isInstanceOf(WeekClosedException.class);

		verify(closures).lockExclusive(storeId, week);
		verifyNoInteractions(publications, getWeekPlan, events);
	}

	@Test
	void anEndedWeekIsRejectedWithoutReadingOrSaving() {
		given(closures.find(storeId, week)).willReturn(Optional.empty());

		assertThatThrownBy(() -> useCase("2026-12-14T09:00:00Z").publish(storeId, week))
				.isInstanceOf(WeekAlreadyEndedException.class);

		verifyNoInteractions(publications, getWeekPlan, events);
	}

	@Test
	void publishingOnTheSundayIsAllowed() {
		given(closures.find(storeId, week)).willReturn(Optional.empty());
		given(publications.find(storeId, week)).willReturn(Optional.empty());
		given(getWeekPlan.get(storeId, week)).willReturn(List.of(entry(UUID.randomUUID(), "8", true)));
		given(currentUser.current()).willReturn(Optional.empty());
		saveReturnsAnIdentifiedPublication();

		useCase("2026-12-13T21:00:00Z").publish(storeId, week);

		verify(publications).save(any());
	}

	@Test
	void aWeekNeverPublishedWithoutAssignmentsIsRejected() {
		given(closures.find(storeId, week)).willReturn(Optional.empty());
		given(publications.find(storeId, week)).willReturn(Optional.empty());
		given(getWeekPlan.get(storeId, week)).willReturn(List.of());

		assertThatThrownBy(() -> useCase(MONDAY_OF_WEEK_50).publish(storeId, week))
				.isInstanceOf(WeekWithoutAssignmentsException.class);

		verify(publications, never()).save(any());
		verifyNoInteractions(events);
	}

	@Test
	void recipientsAreFirstTimeOnlyWhenTheyHadNoPublishedSchedule() {
		var updated = UUID.randomUUID();
		var added = UUID.randomUUID();
		var previous = new WeekPublication(UUID.randomUUID(), storeId, week, Instant.EPOCH, "admin",
				List.of(PublishedEmployee.from(entry(updated, "10", true))));
		given(closures.find(storeId, week)).willReturn(Optional.empty());
		given(publications.find(storeId, week)).willReturn(Optional.of(previous));
		given(getWeekPlan.get(storeId, week)).willReturn(List.of(entry(updated, "12", true), entry(added, "8", false)));
		given(currentUser.current()).willReturn(Optional.empty());
		saveReturnsAnIdentifiedPublication();

		useCase(MONDAY_OF_WEEK_50).publish(storeId, week);

		var event = ArgumentCaptor.forClass(WeekPublishedEvent.class);
		verify(events).publishEvent(event.capture());
		assertThat(event.getValue().recipients()).extracting(WeekPublishedEvent.Recipient::employeeId,
				WeekPublishedEvent.Recipient::firstTime).containsExactlyInAnyOrder(
						org.assertj.core.groups.Tuple.tuple(updated, false), org.assertj.core.groups.Tuple.tuple(added, true));
	}

	@Test
	void aPublishedWeekThatLostEveryAssignmentCanBeRepublishedToNotifyTheRemoved() {
		var bea = UUID.randomUUID();
		var previous = new WeekPublication(UUID.randomUUID(), storeId, week, Instant.EPOCH, "admin",
				List.of(PublishedEmployee.from(entry(bea, "10", true))));
		given(closures.find(storeId, week)).willReturn(Optional.empty());
		given(publications.find(storeId, week)).willReturn(Optional.of(previous));
		given(getWeekPlan.get(storeId, week)).willReturn(List.of());
		given(currentUser.current()).willReturn(Optional.empty());
		saveReturnsAnIdentifiedPublication();

		var result = useCase(MONDAY_OF_WEEK_50).publish(storeId, week);

		assertThat(result.notifiedEmployeeIds()).containsExactly(bea);
		assertThat(result.publication().id()).isEqualTo(previous.id());
		assertThat(result.publication().employees()).isEmpty();
		var event = ArgumentCaptor.forClass(WeekPublishedEvent.class);
		verify(events).publishEvent(event.capture());
		assertThat(event.getValue().recipients().getFirst().firstTime()).isFalse();
		assertThat(event.getValue().recipients()).singleElement().satisfies(recipient -> {
			assertThat(recipient.kind()).isEqualTo(WeekPublishedEvent.Kind.NO_SHIFTS);
			assertThat(recipient.published()).isNull();
			assertThat(recipient.hours()).isNull();
		});
	}

	@Test
	void republishingWithoutChangesSavesNewTimestampsAndPublishesNoEvent() {
		var ana = entry(UUID.randomUUID(), "8", true);
		var previous = new WeekPublication(UUID.randomUUID(), storeId, week, Instant.EPOCH, "admin",
				List.of(PublishedEmployee.from(ana)));
		given(closures.find(storeId, week)).willReturn(Optional.empty());
		given(publications.find(storeId, week)).willReturn(Optional.of(previous));
		given(getWeekPlan.get(storeId, week)).willReturn(List.of(ana));
		given(currentUser.current()).willReturn(Optional.empty());
		saveReturnsAnIdentifiedPublication();

		var result = useCase(MONDAY_OF_WEEK_50).publish(storeId, week);

		assertThat(result.notifiedEmployeeIds()).isEmpty();
		assertThat(result.publication().publishedAt()).isEqualTo(Instant.parse(MONDAY_OF_WEEK_50));
		verify(publications).save(any());
		verifyNoInteractions(events);
	}

	@Test
	void recipientsAreNewUpdatedAndRemovedWithTheKindOfTheirCurrentState() {
		var withShifts = entry(UUID.randomUUID(), "8", true);
		var withoutShifts = entry(UUID.randomUUID(), "6", false);
		var unchanged = entry(UUID.randomUUID(), "5", true);
		var gone = UUID.randomUUID();
		var previous = new WeekPublication(UUID.randomUUID(), storeId, week, Instant.EPOCH, "admin",
				List.of(PublishedEmployee.from(unchanged), PublishedEmployee.from(entry(gone, "4", true)),
						new PublishedEmployee(withoutShifts.assignment().employeeId(), new BigDecimal("6.00"),
								List.of(PublishedEmployee.from(entry(UUID.randomUUID(), "1", true)).shifts().getFirst()))));
		given(closures.find(storeId, week)).willReturn(Optional.empty());
		given(publications.find(storeId, week)).willReturn(Optional.of(previous));
		given(getWeekPlan.get(storeId, week)).willReturn(List.of(withShifts, withoutShifts, unchanged));
		given(currentUser.current()).willReturn(Optional.empty());
		saveReturnsAnIdentifiedPublication();

		var result = useCase(MONDAY_OF_WEEK_50).publish(storeId, week);

		var event = ArgumentCaptor.forClass(WeekPublishedEvent.class);
		verify(events).publishEvent(event.capture());
		var byEmployee = event.getValue().recipients().stream()
				.collect(java.util.stream.Collectors.toMap(WeekPublishedEvent.Recipient::employeeId, r -> r));
		assertThat(byEmployee).hasSize(3);
		assertThat(byEmployee.get(withShifts.assignment().employeeId()).kind())
				.isEqualTo(WeekPublishedEvent.Kind.SCHEDULE);
		assertThat(byEmployee.get(withShifts.assignment().employeeId()).hours()).isEqualTo(withShifts.hours());
		assertThat(byEmployee.get(withoutShifts.assignment().employeeId()).kind())
				.isEqualTo(WeekPublishedEvent.Kind.NO_SHIFTS);
		assertThat(byEmployee.get(gone).kind()).isEqualTo(WeekPublishedEvent.Kind.NO_SHIFTS);
		assertThat(event.getValue().publicationId()).isEqualTo(previous.id());
		assertThat(result.notifiedEmployeeIds()).containsExactlyInAnyOrder(withShifts.assignment().employeeId(),
				withoutShifts.assignment().employeeId(), gone);
		verifyNoMoreInteractions(events);
	}

}
