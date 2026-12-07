package com.frcalderon.shiftplanner.balance.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.frcalderon.shiftplanner.balance.application.usecase.ApplyBalanceMovementUseCase.Result;
import com.frcalderon.shiftplanner.balance.domain.BalanceMovement;
import com.frcalderon.shiftplanner.balance.domain.BalanceMovementType;
import com.frcalderon.shiftplanner.balance.domain.exception.InvalidBalanceMovementException;

@ExtendWith(MockitoExtension.class)
class CreateBalanceAdjustmentUseCaseTest {

	@Mock
	private ApplyBalanceMovementUseCase applyMovement;

	private final UUID employeeId = UUID.randomUUID();

	@Test
	void appliesAManualAdjustmentWithoutWeekNorStore() {
		BalanceMovement expected = new BalanceMovement(null, employeeId, new BigDecimal("-2.50"),
				BalanceMovementType.MANUAL_ADJUSTMENT, "Correction", null, null, null, null, null);
		Result result = new Result(expected, new BigDecimal("1.00"));
		given(applyMovement.apply(expected)).willReturn(result);

		Result created = new CreateBalanceAdjustmentUseCase(applyMovement)
				.create(employeeId, new BigDecimal("-2.5"), "Correction");

		assertThat(created).isSameAs(result);
		verify(applyMovement).apply(expected);
	}

	@Test
	void invalidAdjustmentsAreRejectedBeforeApplying() {
		var useCase = new CreateBalanceAdjustmentUseCase(applyMovement);

		assertThatThrownBy(() -> useCase.create(employeeId, BigDecimal.ZERO, "Correction"))
				.isInstanceOf(InvalidBalanceMovementException.class);
		assertThatThrownBy(() -> useCase.create(employeeId, BigDecimal.ONE, " "))
				.isInstanceOf(InvalidBalanceMovementException.class);

		verifyNoInteractions(applyMovement);
	}

}
