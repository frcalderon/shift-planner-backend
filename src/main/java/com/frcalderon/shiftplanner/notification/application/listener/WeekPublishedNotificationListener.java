package com.frcalderon.shiftplanner.notification.application.listener;

import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.frcalderon.shiftplanner.employee.application.usecase.ListEmployeesByIdUseCase;
import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.notification.application.service.EmailDelivery;
import com.frcalderon.shiftplanner.notification.application.service.WeeklyScheduleEmailBuilder;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;
import com.frcalderon.shiftplanner.week.domain.event.WeekPublishedEvent;

// Sends what was published (carried by the event), not the current plan, which may already have been edited again.
// Best effort by design, logs carry ids only.
@Component
public class WeekPublishedNotificationListener {

	private static final Logger log = LoggerFactory.getLogger(WeekPublishedNotificationListener.class);

	private final GetStoreUseCase getStore;
	private final ListEmployeesByIdUseCase listEmployees;
	private final WeeklyScheduleEmailBuilder builder;
	private final EmailDelivery delivery;

	public WeekPublishedNotificationListener(GetStoreUseCase getStore, ListEmployeesByIdUseCase listEmployees,
			WeeklyScheduleEmailBuilder builder, EmailDelivery delivery) {
		this.getStore = getStore;
		this.listEmployees = listEmployees;
		this.builder = builder;
		this.delivery = delivery;
	}

	@Async
	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void on(WeekPublishedEvent event) {
		try {
			notifyEmployees(event);
		}
		catch (Exception e) {
			log.warn("Could not prepare the emails of publication {}: {}", event.publicationId(),
					e.getClass().getSimpleName());
		}
	}

	private void notifyEmployees(WeekPublishedEvent event) {
		var storeName = getStore.get(event.storeId()).name();
		Map<UUID, Employee> employees = listEmployees
				.list(event.recipients().stream().map(WeekPublishedEvent.Recipient::employeeId).distinct().toList())
				.stream().collect(Collectors.toMap(Employee::id, Function.identity()));
		for (var recipient : event.recipients()) {
			var employee = employees.get(recipient.employeeId());
			if (employee == null) {
				log.warn("No data to email employee {} for publication {}", recipient.employeeId(),
						event.publicationId());
				continue;
			}
			delivery.deliver(recipient.employeeId(), "publication", event.publicationId(),
					() -> switch (recipient.kind()) {
						case SCHEDULE -> builder.buildPublished(storeName, event.week(), recipient.published(),
								recipient.hours(), employee, recipient.firstTime());
						case NO_SHIFTS -> builder.buildNoShifts(storeName, event.week(), employee,
								recipient.firstTime());
					});
		}
	}

}
