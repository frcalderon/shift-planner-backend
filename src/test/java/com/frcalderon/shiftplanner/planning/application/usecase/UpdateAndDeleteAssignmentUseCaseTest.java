package com.frcalderon.shiftplanner.planning.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.planning.application.mapper.WeeklyAssignmentMapperImpl;
import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.planning.domain.exception.AssignmentNotFoundException;
import com.frcalderon.shiftplanner.planning.domain.exception.InvalidAssignmentException;
import com.frcalderon.shiftplanner.planning.domain.repository.WeeklyAssignmentRepository;
import com.frcalderon.shiftplanner.shared.domain.Audit;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;

@ExtendWith(MockitoExtension.class)
class UpdateAndDeleteAssignmentUseCaseTest {

	@Mock
	private WeeklyAssignmentRepository assignments;

	private final Instant now = Instant.parse("2026-10-19T10:00:00Z");
	private final WeeklyAssignment existing = new WeeklyAssignment(UUID.randomUUID(), UUID.randomUUID(),
			UUID.randomUUID(), new IsoWeek(2026, 43), new BigDecimal("40.00"),
			new Audit(now, "system", now, "system", 2L));

	private WeeklyAssignment withHoursAndVersion(String hours, long version) {
		return new WeeklyAssignment(existing.id(), existing.storeId(), existing.employeeId(), existing.week(),
				new BigDecimal(hours), new Audit(now, "system", now, "system", version));
	}

	private UpdateAssignmentUseCase update() {
		return new UpdateAssignmentUseCase(assignments, new WeeklyAssignmentMapperImpl());
	}

	private DeleteAssignmentUseCase delete() {
		return new DeleteAssignmentUseCase(assignments, new WeeklyAssignmentMapperImpl());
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

}
