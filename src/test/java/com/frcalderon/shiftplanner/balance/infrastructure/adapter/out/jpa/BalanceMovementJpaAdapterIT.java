package com.frcalderon.shiftplanner.balance.infrastructure.adapter.out.jpa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.frcalderon.shiftplanner.IntegrationTest;
import com.frcalderon.shiftplanner.balance.domain.BalanceMovement;
import com.frcalderon.shiftplanner.balance.domain.BalanceMovementType;
import com.frcalderon.shiftplanner.employee.domain.exception.EmployeeNotFoundException;

@IntegrationTest
class BalanceMovementJpaAdapterIT {

	@Autowired
	private BalanceMovementJpaAdapter adapter;

	@Test
	void savingAMovementOfAnEmployeeDeletedMeanwhileIsReportedAsNotFound() {
		UUID gone = UUID.randomUUID();
		BalanceMovement movement = new BalanceMovement(null, gone, BigDecimal.ONE, BalanceMovementType.MANUAL_ADJUSTMENT,
				"Correction", null, null, null, null, null);

		assertThatThrownBy(() -> adapter.save(movement)).isInstanceOfSatisfying(EmployeeNotFoundException.class,
				ex -> assertThat(ex.getMessage()).contains(gone.toString()));
	}

}
