package com.frcalderon.shiftplanner.schedule.infrastructure.adapter.out.jpa;

import java.time.LocalTime;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "store_default_hours")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class StoreDefaultHoursJpaEntity {

	@EmbeddedId
	private StoreDefaultHoursId id;

	@Column(nullable = false)
	private boolean closed;

	@Column(name = "opens_at")
	private LocalTime opensAt;

	@Column(name = "closes_at")
	private LocalTime closesAt;

}
