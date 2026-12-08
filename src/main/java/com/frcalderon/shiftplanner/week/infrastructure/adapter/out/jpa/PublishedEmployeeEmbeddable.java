package com.frcalderon.shiftplanner.week.infrastructure.adapter.out.jpa;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Embeddable
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class PublishedEmployeeEmbeddable {

	@Column(name = "employee_id", nullable = false)
	private UUID employeeId;

	@Column(name = "contracted_hours", nullable = false)
	private BigDecimal contractedHours;

	@Column(name = "shifts", nullable = false)
	private String shifts;

}
