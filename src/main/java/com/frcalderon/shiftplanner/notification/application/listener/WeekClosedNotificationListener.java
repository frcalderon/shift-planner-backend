package com.frcalderon.shiftplanner.notification.application.listener;

import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.frcalderon.shiftplanner.employee.application.usecase.ListEmployeesByIdUseCase;
import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.notification.application.service.WeeklyScheduleEmailBuilder;
import com.frcalderon.shiftplanner.notification.domain.EmailSender;
import com.frcalderon.shiftplanner.planning.application.usecase.GetWeekPlanUseCase;
import com.frcalderon.shiftplanner.planning.domain.WeekPlanEntry;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;
import com.frcalderon.shiftplanner.week.domain.event.WeekClosedEvent;

// Best effort by design: a lost email is preferred over a duplicate or over affecting the closure. Logs carry ids only.
@Component
public class WeekClosedNotificationListener {

	private static final Logger log = LoggerFactory.getLogger(WeekClosedNotificationListener.class);

	private final GetStoreUseCase getStore;
	private final GetWeekPlanUseCase getWeekPlan;
	private final ListEmployeesByIdUseCase listEmployees;
	private final WeeklyScheduleEmailBuilder builder;
	private final EmailSender sender;
	private final RetryTemplate retry;

	public WeekClosedNotificationListener(GetStoreUseCase getStore, GetWeekPlanUseCase getWeekPlan,
			ListEmployeesByIdUseCase listEmployees, WeeklyScheduleEmailBuilder builder, EmailSender sender,
			RetryTemplate mailRetryTemplate) {
		this.getStore = getStore;
		this.getWeekPlan = getWeekPlan;
		this.listEmployees = listEmployees;
		this.builder = builder;
		this.sender = sender;
		this.retry = mailRetryTemplate;
	}

	@Async
	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void on(WeekClosedEvent event) {
		try {
			notifyEmployees(event);
		}
		catch (Exception e) {
			log.warn("Could not prepare the emails of closure {}: {}", event.closureId(), e.getClass().getSimpleName());
		}
	}

	private void notifyEmployees(WeekClosedEvent event) {
		var storeName = getStore.get(event.storeId()).name();
		Map<UUID, WeekPlanEntry> plan = getWeekPlan.get(event.storeId(), event.week()).stream()
				.collect(Collectors.toMap(entry -> entry.assignment().id(), Function.identity()));
		Map<UUID, Employee> employees = listEmployees
				.list(event.entries().stream().map(WeekClosedEvent.Entry::employeeId).distinct().toList()).stream()
				.collect(Collectors.toMap(Employee::id, Function.identity()));
		for (var entry : event.entries()) {
			try {
				var planEntry = plan.get(entry.assignmentId());
				var employee = employees.get(entry.employeeId());
				if (planEntry == null || employee == null) {
					log.warn("No data to email employee {} for closure {}", entry.employeeId(), event.closureId());
					continue;
				}
				var message = builder.build(storeName, event.week(), planEntry, employee);
				retry.execute(() -> {
					sender.send(message);
					return null;
				});
			}
			catch (Exception e) {
				log.warn("Could not email employee {} for closure {}: {}", entry.employeeId(), event.closureId(),
						rootCause(e).getClass().getSimpleName());
			}
		}
	}

	private static Throwable rootCause(Throwable e) {
		var cause = e;
		while (cause.getCause() != null && cause.getCause() != cause) {
			cause = cause.getCause();
		}
		return cause;
	}

}
