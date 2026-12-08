package com.frcalderon.shiftplanner.notification.application.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;

import com.frcalderon.shiftplanner.employee.application.usecase.ListEmployeesByIdUseCase;
import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.notification.application.service.EmailDelivery;
import com.frcalderon.shiftplanner.notification.application.service.WeeklyScheduleEmailBuilder;
import com.frcalderon.shiftplanner.notification.domain.EmailMessage;
import com.frcalderon.shiftplanner.notification.domain.EmailSender;
import com.frcalderon.shiftplanner.planning.application.usecase.GetWeekPlanUseCase;
import com.frcalderon.shiftplanner.planning.domain.AssignmentHours;
import com.frcalderon.shiftplanner.planning.domain.WeekPlanEntry;
import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;
import com.frcalderon.shiftplanner.store.domain.Store;
import com.frcalderon.shiftplanner.week.domain.event.WeekClosedEvent;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WeekClosedNotificationListenerTest {

	private static final IsoWeek WEEK = new IsoWeek(2026, 43);

	@Mock
	private GetStoreUseCase getStore;
	@Mock
	private GetWeekPlanUseCase getWeekPlan;
	@Mock
	private ListEmployeesByIdUseCase listEmployees;

	private final List<EmailMessage> sent = new ArrayList<>();
	private final List<String> failingRecipients = new ArrayList<>();
	private int attempts;

	private final UUID storeId = UUID.randomUUID();
	private WeekClosedNotificationListener listener;
	private WeekClosedEvent event;

	@BeforeEach
	void setUp() {
		EmailSender sender = message -> {
			attempts++;
			if (failingRecipients.contains(message.to())) {
				throw new IllegalStateException("smtp down for " + message.to());
			}
			sent.add(message);
		};
		var retry = new RetryTemplate(
				RetryPolicy.builder().maxRetries(2).delay(Duration.ofMillis(1)).multiplier(2).build());
		listener = new WeekClosedNotificationListener(getStore, getWeekPlan, listEmployees,
				new WeeklyScheduleEmailBuilder(), new EmailDelivery(sender, retry));

		var ana = employee("Ana");
		var bea = employee("Bea");
		var carla = employee("Carla");
		var anaAssignment = assignment(ana);
		var beaAssignment = assignment(bea);
		var carlaAssignment = assignment(carla);
		var stranger = assignment(employee("Zoe"));
		when(getStore.get(storeId)).thenReturn(new Store(storeId, "Centro", null, null));
		when(getWeekPlan.get(storeId, WEEK)).thenReturn(List.of(entry(anaAssignment, "Ana"),
				entry(beaAssignment, "Bea"), entry(carlaAssignment, "Carla"), entry(stranger, "Zoe")));
		when(listEmployees.list(any())).thenReturn(List.of(ana, bea, carla));
		event = new WeekClosedEvent(UUID.randomUUID(), storeId, WEEK,
				List.of(new WeekClosedEvent.Entry(anaAssignment.id(), ana.id(), UUID.randomUUID()),
						new WeekClosedEvent.Entry(beaAssignment.id(), bea.id(), UUID.randomUUID()),
						new WeekClosedEvent.Entry(carlaAssignment.id(), carla.id(), null)));
	}

	@Test
	void sendsOneEmailPerEventEntryIncludingZeroDifferenceAndIgnoresOthers() {
		listener.on(event);

		assertThat(sent).extracting(EmailMessage::to).containsExactly("ana@example.com", "bea@example.com",
				"carla@example.com");
	}

	@Test
	void retriesThreeTimesThenContinuesWithTheNextEmployeeAndNeverPropagates() {
		failingRecipients.add("ana@example.com");

		listener.on(event);

		assertThat(attempts).isEqualTo(3 + 1 + 1);
		assertThat(sent).extracting(EmailMessage::to).containsExactly("bea@example.com", "carla@example.com");
	}

	@Test
	void recoversWhenALaterAttemptSucceeds() {
		var failures = new int[] { 2 };
		var flaky = new WeekClosedNotificationListener(getStore, getWeekPlan, listEmployees,
				new WeeklyScheduleEmailBuilder(), new EmailDelivery(message -> {
					if (failures[0]-- > 0) {
						throw new IllegalStateException("boom");
					}
					sent.add(message);
				}, new RetryTemplate(RetryPolicy.builder().maxRetries(2).delay(Duration.ofMillis(1)).build())));

		flaky.on(event);

		assertThat(sent).hasSize(3);
	}

	@Test
	void doesNotPropagateWhenReadingTheDataFails() {
		when(getStore.get(storeId)).thenThrow(new IllegalStateException("db down"));

		listener.on(event);

		assertThat(sent).isEmpty();
	}

	private static Employee employee(String name) {
		return new Employee(UUID.randomUUID(), name, name.toLowerCase() + "@example.com", new BigDecimal("10.00"),
				BigDecimal.ZERO.setScale(2), null);
	}

	private WeeklyAssignment assignment(Employee employee) {
		return new WeeklyAssignment(UUID.randomUUID(), storeId, employee.id(), WEEK, new BigDecimal("8.00"), null);
	}

	private static WeekPlanEntry entry(WeeklyAssignment assignment, String name) {
		return new WeekPlanEntry(assignment, name, List.of(),
				new AssignmentHours(assignment.contractedHours(), new BigDecimal("0.00")));
	}

}
