package com.frcalderon.shiftplanner.week.infrastructure.adapter.out.jpa;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.UuidGenerator;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Immutable
@EntityListeners(AuditingEntityListener.class)
@Table(name = "week_closures")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class WeekClosureJpaEntity {

	@Id
	@GeneratedValue
	@UuidGenerator(style = UuidGenerator.Style.VERSION_7)
	private UUID id;

	@Column(name = "store_id", nullable = false, updatable = false)
	private UUID storeId;

	@Column(name = "iso_year", nullable = false, updatable = false)
	private int isoYear;

	@Column(name = "week_number", nullable = false, updatable = false)
	private short weekNumber;

	@CreatedDate
	@Column(name = "closed_at", nullable = false, updatable = false)
	private Instant closedAt;

	@CreatedBy
	@Column(name = "closed_by", nullable = false, updatable = false, length = 100)
	private String closedBy;

}
