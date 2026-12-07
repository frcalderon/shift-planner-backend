package com.frcalderon.shiftplanner.balance.infrastructure.adapter.out.jpa;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.UuidGenerator;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import com.frcalderon.shiftplanner.balance.domain.BalanceMovementType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Immutable
@EntityListeners(AuditingEntityListener.class)
@Table(name = "balance_movements")
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class BalanceMovementJpaEntity {

	@Id
	@GeneratedValue
	@UuidGenerator(style = UuidGenerator.Style.VERSION_7)
	private UUID id;

	@Column(name = "employee_id", nullable = false, updatable = false)
	private UUID employeeId;

	@Column(name = "hours_amount", nullable = false, updatable = false, precision = 7, scale = 2)
	private BigDecimal hoursAmount;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false, length = 30)
	private BalanceMovementType type;

	@Column(nullable = false, updatable = false, length = 500)
	private String reason;

	@Column(updatable = false)
	private Integer year;

	@Column(name = "week_number", updatable = false)
	private Integer weekNumber;

	@Column(name = "store_id", updatable = false)
	private UUID storeId;

	@CreatedDate
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@CreatedBy
	@Column(name = "created_by", nullable = false, updatable = false, length = 100)
	private String createdBy;

}
