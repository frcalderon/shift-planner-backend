package com.frcalderon.shiftplanner.planning.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.store.application.StoreAccessGuard;
import com.frcalderon.shiftplanner.store.domain.exception.StoreAccessDeniedException;
import com.frcalderon.shiftplanner.planning.application.mapper.WeeklyAssignmentMapperImpl;
import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.planning.domain.exception.AssignmentNotFoundException;
import com.frcalderon.shiftplanner.planning.domain.exception.InvalidAssignmentException;
import com.frcalderon.shiftplanner.planning.domain.repository.WeeklyAssignmentRepository;
import com.frcalderon.shiftplanner.shared.domain.Audit;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.domain.WeekLockGuard;
import com.frcalderon.shiftplanner.shared.domain.exception.WeekClosedException;

@ExtendWith(MockitoExtension.class)
class UpdateAndDeleteAssignmentUseCaseTest {

	@Mock
	private StoreAccessGuard guard;

	@Mock
	private WeeklyAssignmentRepository assignments;

	@Mock
	private WeekLockGuard weekLock;

	private final Instant now = Instant.parse("2026-10-19T10:00:00Z");
	private final WeeklyAssignment existing = new WeeklyAssignment(UUID.randomUUID(), UUID.randomUUID(),
			UUID.randomUUID(), new IsoWeek(2026, 43), new BigDecimal("40.00"),
			new Audit(now, "system", now, "system", 2L));

	private WeeklyAssignment withHoursAndVersion(String hours, long version) {
		return new WeeklyAssignment(existing.id(), existing.storeId(), existing.employeeId(), existing.week(),
				new BigDecimal(hours), new Audit(now, "system", now, "system", version));
	}

	private UpdateAssignmentUseCase update() {
		return new UpdateAssignmentUseCase(assignments, new WeeklyAssignmentMapperImpl(), weekLock, guard);
	}

	private DeleteAssignmentUseCase delete() {
		return new DeleteAssignmentUseCase(assignments, new WeeklyAssignmentMapperImpl(), weekLock, guard);
	}

	@Test
	void updateSavesTheNewHoursWithTheClientVersion() {
		given(assignments.findById(existing.id())).willReturn(Optional.of(existing));
		given(assignments.save(any())).willAnswer(i -> i.getArgument(0));

		var updated = update().update(existing.id(), 5, new BigDecimal("24"));

		assertThat(updated).isEqualTo(withHoursAndVersion("24.00", 5));
		verify(assignments).save(withHoursAndVersion("24.00", 5));
	}

	@Test
	void updateAndDeleteOfAClosedWeekAreRejectedBeforeWriting() {
		given(assignments.findById(existing.id())).willReturn(Optional.of(existing));
		doThrow(new WeekClosedException(existing.storeId(), existing.week())).when(weekLock)
				.ensureOpen(existing.storeId(), existing.week());

		assertThatThrownBy(() -> update().update(existing.id(), 2, new BigDecimal("24")))
				.isInstanceOf(WeekClosedException.class);
		assertThatThrownBy(() -> delete().delete(existing.id(), 2)).isInstanceOf(WeekClosedException.class);
		verify(assignments, never()).save(any());
		verify(assignments, never()).delete(any());
	}

	@Test
	void invalidHoursAreRejectedBeforeTheWeekLock() {
		given(assignments.findById(existing.id())).willReturn(Optional.of(existing));

		assertThatThrownBy(() -> update().update(existing.id(), 2, new BigDecimal("-1")))
				.isInstanceOf(InvalidAssignmentException.class);
		verifyNoInteractions(weekLock);
	}

	@Test
	void updateTakesTheWeekLockBeforeSaving() {
		given(assignments.findById(existing.id())).willReturn(Optional.of(existing));
		given(assignments.save(any())).willAnswer(i -> i.getArgument(0));

		update().update(existing.id(), 5, new BigDecimal("24"));

		var order = org.mockito.Mockito.inOrder(weekLock, assignments);
		order.verify(weekLock).ensureOpen(existing.storeId(), existing.week());
		order.verify(assignments).save(any());
	}

	@Test
	void updateRejectsInvalidHours() {
		given(assignments.findById(existing.id())).willReturn(Optional.of(existing));

		assertThatThrownBy(() -> update().update(existing.id(), 2, new BigDecimal("-1")))
				.isInstanceOf(InvalidAssignmentException.class);
		verify(assignments, never()).save(any());
	}

	@Test
	void updateOfAMissingAssignmentIsReported() {
		var id = UUID.randomUUID();
		given(assignments.findById(id)).willReturn(Optional.empty());

		assertThatThrownBy(() -> update().update(id, 0, BigDecimal.ONE))
				.isInstanceOf(AssignmentNotFoundException.class);
	}

	@Test
	void deleteUsesTheClientVersion() {
		given(assignments.findById(existing.id())).willReturn(Optional.of(existing));

		delete().delete(existing.id(), 7);

		verify(assignments).delete(withHoursAndVersion("40.00", 7));
	}

	@Test
	void deleteOfAMissingAssignmentIsReported() {
		var id = UUID.randomUUID();
		given(assignments.findById(id)).willReturn(Optional.empty());

		assertThatThrownBy(() -> delete().delete(id, 0)).isInstanceOf(AssignmentNotFoundException.class);
		verify(assignments, never()).delete(any());
	}

	@Test
	void updateAndDeleteAreDeniedForAnInaccessibleStoreBeforeAnyWrite() {
		given(assignments.findById(existing.id())).willReturn(Optional.of(existing));
		doThrow(new StoreAccessDeniedException()).when(guard).ensureCanAccess(existing.storeId());

		assertThatThrownBy(() -> update().update(existing.id(), 2, new BigDecimal("30")))
				.isInstanceOf(StoreAccessDeniedException.class);
		assertThatThrownBy(() -> delete().delete(existing.id(), 2)).isInstanceOf(StoreAccessDeniedException.class);
		verify(assignments, never()).save(any());
		verify(assignments, never()).delete(any());
	}

}
