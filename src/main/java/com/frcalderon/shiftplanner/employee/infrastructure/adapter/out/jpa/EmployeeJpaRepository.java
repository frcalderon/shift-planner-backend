package com.frcalderon.shiftplanner.employee.infrastructure.adapter.out.jpa;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface EmployeeJpaRepository
		extends JpaRepository<EmployeeJpaEntity, UUID>, JpaSpecificationExecutor<EmployeeJpaEntity> {

	@Query("select count(e) > 0 from EmployeeJpaEntity e where lower(e.email) = lower(:email)")
	boolean existsByEmail(@Param("email") String email);

	@Query("select count(e) > 0 from EmployeeJpaEntity e where lower(e.email) = lower(:email) and e.id <> :excludedId")
	boolean existsByEmailExcludingId(@Param("email") String email, @Param("excludedId") UUID excludedId);

	@Modifying(flushAutomatically = true)
	@Query("update EmployeeJpaEntity e set e.currentBalance = e.currentBalance + :delta where e.id = :id")
	int addToBalance(@Param("id") UUID id, @Param("delta") BigDecimal delta);

	@Query("select e.currentBalance from EmployeeJpaEntity e where e.id = :id")
	BigDecimal findCurrentBalanceById(@Param("id") UUID id);

}
