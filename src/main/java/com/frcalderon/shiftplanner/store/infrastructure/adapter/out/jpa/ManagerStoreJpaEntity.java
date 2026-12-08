package com.frcalderon.shiftplanner.store.infrastructure.adapter.out.jpa;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@EntityListeners(AuditingEntityListener.class)
@Table(name = "manager_stores")
@IdClass(ManagerStoreId.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class ManagerStoreJpaEntity {

	@Id
	@Column(name = "manager_id", nullable = false, length = 255)
	private String managerId;

	@Id
	@Column(name = "store_id", nullable = false)
	private UUID storeId;

	@CreatedDate
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@CreatedBy
	@Column(name = "created_by", nullable = false, updatable = false, length = 100)
	private String createdBy;

	ManagerStoreJpaEntity(String managerId, UUID storeId) {
		this.managerId = managerId;
		this.storeId = storeId;
	}

}
