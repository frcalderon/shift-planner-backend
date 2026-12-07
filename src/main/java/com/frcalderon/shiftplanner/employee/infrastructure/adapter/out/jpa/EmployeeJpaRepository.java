package com.frcalderon.shiftplanner.employee.infrastructure.adapter.out.jpa;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface EmployeeJpaRepository
		extends JpaRepository<EmployeeJpaEntity, UUID>, JpaSpecificationExecutor<EmployeeJpaEntity> {

	@Query("select count(e) > 0 from EmployeeJpaEntity e where lower(e.email) = lower(:email)")
	boolean existsByEmail(@Param("email") String email);

	@Query("select count(e) > 0 from EmployeeJpaEntity e where lower(e.email) = lower(:email) and e.id <> :excludedId")
	boolean existsByEmailExcludingId(@Param("email") String email, @Param("excludedId") UUID excludedId);

}
