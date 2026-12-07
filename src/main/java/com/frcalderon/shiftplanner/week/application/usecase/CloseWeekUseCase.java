package com.frcalderon.shiftplanner.week.application.usecase;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.balance.application.usecase.ApplyBalanceMovementUseCase;
import com.frcalderon.shiftplanner.balance.domain.BalanceMovement;
import com.frcalderon.shiftplanner.balance.domain.BalanceMovementType;
import com.frcalderon.shiftplanner.balance.domain.exception.WeekClosureMovementAlreadyExistsException;
import com.frcalderon.shiftplanner.planning.application.usecase.GetWeekPlanUseCase;
import com.frcalderon.shiftplanner.planning.domain.WeekPlanEntry;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;
import com.frcalderon.shiftplanner.week.domain.WeekClosure;
import com.frcalderon.shiftplanner.week.domain.WeekClosureResult;
import com.frcalderon.shiftplanner.week.domain.event.WeekClosedEvent;
import com.frcalderon.shiftplanner.week.domain.exception.WeekAlreadyClosedException;
import com.frcalderon.shiftplanner.week.domain.exception.WeekNotEndedException;
import com.frcalderon.shiftplanner.week.domain.repository.WeekClosureRepository;

@Service
@Transactional
public class CloseWeekUseCase {

	private final GetStoreUseCase getStore;
	private final GetWeekPlanUseCase getWeekPlan;
	private final ApplyBalanceMovementUseCase applyMovement;
	private final WeekClosureRepository closures;
	private final ApplicationEventPublisher events;
	private final Clock clock;

	public CloseWeekUseCase(GetStoreUseCase getStore, GetWeekPlanUseCase getWeekPlan,
			ApplyBalanceMovementUseCase applyMovement, WeekClosureRepository closures, ApplicationEventPublisher events,
			Clock clock) {
		this.getStore = getStore;
		this.getWeekPlan = getWeekPlan;
		this.applyMovement = applyMovement;
		this.closures = closures;
		this.events = events;
		this.clock = clock;
	}

	// TODO(#28): ADMIN only
	public WeekClosureResult close(UUID storeId, IsoWeek week) {
		getStore.get(storeId);
		if (!LocalDate.now(clock).isAfter(week.monday().plusDays(6))) {
			throw new WeekNotEndedException(storeId, week);
		}
		// the plan is read after the lock, so what is consolidated is the last committed state of the week
		closures.lockExclusive(storeId, week);
		if (closures.find(storeId, week).isPresent()) {
			throw new WeekAlreadyClosedException(storeId, week);
		}
		var plan = getWeekPlan.get(storeId, week);
		// fixed order (employee, assignment) so two closes of different stores never lock employee rows in opposite order
		var applyOrder = plan.stream().sorted(Comparator.comparing((WeekPlanEntry e) -> e.assignment().employeeId())
				.thenComparing(e -> e.assignment().id())).toList();
		Map<UUID, BalanceMovement> movementByAssignment = new HashMap<>();
		for (var entry : applyOrder) {
			var difference = entry.hours().difference();
			if (difference.signum() != 0) {
				movementByAssignment.put(entry.assignment().id(), apply(storeId, week, entry, difference));
			}
		}
		var movements = new ArrayList<BalanceMovement>();
		var entries = new ArrayList<WeekClosedEvent.Entry>();
		for (var entry : plan) {
			var assignment = entry.assignment();
			var movement = movementByAssignment.get(assignment.id());
			if (movement != null) {
				movements.add(movement);
			}
			entries.add(new WeekClosedEvent.Entry(assignment.id(), assignment.employeeId(),
					movement == null ? null : movement.id()));
		}
		var closure = closures.save(new WeekClosure(null, storeId, week, null, null));
		events.publishEvent(new WeekClosedEvent(closure.id(), storeId, week, entries));
		return new WeekClosureResult(closure, movements);
	}

	private BalanceMovement apply(UUID storeId, IsoWeek week, WeekPlanEntry entry, BigDecimal difference) {
		try {
			return applyMovement.apply(new BalanceMovement(null, entry.assignment().employeeId(), difference,
					BalanceMovementType.WEEK_CLOSURE, "Week closure %d-W%02d".formatted(week.year(), week.week()),
					week.year(), week.week(), storeId, null, null)).movement();
		}
		catch (WeekClosureMovementAlreadyExistsException ex) {
			throw new WeekAlreadyClosedException(storeId, week);
		}
	}

}
