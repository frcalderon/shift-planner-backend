package com.frcalderon.shiftplanner.notification.application.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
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
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;

import com.frcalderon.shiftplanner.employee.application.usecase.ListEmployeesByIdUseCase;
import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.notification.application.service.EmailDelivery;
import com.frcalderon.shiftplanner.notification.application.service.WeeklyScheduleEmailBuilder;
import com.frcalderon.shiftplanner.notification.domain.EmailMessage;
import com.frcalderon.shiftplanner.notification.domain.EmailSender;
import com.frcalderon.shiftplanner.planning.domain.AssignmentHours;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;
import com.frcalderon.shiftplanner.store.domain.Store;
import com.frcalderon.shiftplanner.week.domain.PublishedEmployee;
import com.frcalderon.shiftplanner.week.domain.PublishedShift;
import com.frcalderon.shiftplanner.week.domain.event.WeekPublishedEvent;
import com.frcalderon.shiftplanner.week.domain.event.WeekPublishedEvent.Kind;
import com.frcalderon.shiftplanner.week.domain.event.WeekPublishedEvent.Recipient;

@ExtendWith({ MockitoExtension.class, OutputCaptureExtension.class })
@MockitoSettings(strictness = Strictness.LENIENT)
class WeekPublishedNotificationListenerTest {

	private static final IsoWeek WEEK = new IsoWeek(2026, 50);

	@Mock
	private GetStoreUseCase getStore;
	@Mock
	private ListEmployeesByIdUseCase listEmployees;

	private final List<EmailMessage> sent = new ArrayList<>();
	private final List<String> failingRecipients = new ArrayList<>();
	private int attempts;

	private final UUID storeId = UUID.randomUUID();
	private final Employee ana = employee("Ana");
	private final Employee bea = employee("Bea");
	private final Employee carla = employee("Carla");
	private WeekPublishedNotificationListener listener;
	private WeekPublishedEvent event;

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
		listener = new WeekPublishedNotificationListener(getStore, listEmployees, new WeeklyScheduleEmailBuilder(),
				new EmailDelivery(sender, retry));
		when(getStore.get(storeId)).thenReturn(new Store(storeId, "Centro", null, null));
		when(listEmployees.list(any())).thenReturn(List.of(ana, bea, carla));
		event = new WeekPublishedEvent(UUID.randomUUID(), storeId, WEEK,
				List.of(schedule(ana), new Recipient(bea.id(), Kind.NO_SHIFTS, false, null, null),
						new Recipient(carla.id(), Kind.NO_SHIFTS, true, null, null)));
	}

	@Test
	void sendsOneEmailPerRecipientAccordingToItsKind() {
		listener.on(event);

		assertThat(sent).extracting(EmailMessage::to).containsExactly("ana@example.com", "bea@example.com",
				"carla@example.com");
		assertThat(sent.get(0).text()).contains("lunes 7 de diciembre de 2026: 09:00–13:00", "Horas planificadas: 4,00 h");
		assertThat(sent.get(1).text()).contains("Ya no tienes turnos");
		assertThat(sent.get(2).text()).contains("No tienes turnos asignados esta semana");
		assertThat(sent).extracting(EmailMessage::subject).containsExactly("Tu horario actualizado de la semana 2026-W50",
				"Tu horario actualizado de la semana 2026-W50", "Tu horario de la semana 2026-W50");
	}

	@Test
	void usesTheFirstTimeWordingForNewRecipients() {
		var recipient = schedule(ana);
		listener.on(new WeekPublishedEvent(event.publicationId(), storeId, WEEK,
				List.of(new Recipient(recipient.employeeId(), Kind.SCHEDULE, true, recipient.published(),
						recipient.hours()))));

		assertThat(sent.get(0).subject()).isEqualTo("Tu horario de la semana 2026-W50");
		assertThat(sent.get(0).text()).contains("Ya está publicado tu horario");
	}

	@Test
	void retriesThreeTimesThenContinuesWithTheNextEmployeeAndNeverPropagates(CapturedOutput output) {
		failingRecipients.add("ana@example.com");

		listener.on(event);

		assertThat(attempts).isEqualTo(3 + 1 + 1);
		assertThat(sent).extracting(EmailMessage::to).containsExactly("bea@example.com", "carla@example.com");
		assertThat(output.getAll()).contains(ana.id().toString(), event.publicationId().toString())
				.doesNotContain("@example.com").doesNotContain("Ana");
	}

	@Test
	void skipsRecipientsWhoseEmployeeNoLongerExists() {
		when(listEmployees.list(any())).thenReturn(List.of(bea));

		listener.on(event);

		assertThat(sent).extracting(EmailMessage::to).containsExactly("bea@example.com");
	}

	@Test
	void doesNotPropagateWhenReadingTheDataFails() {
		when(getStore.get(storeId)).thenThrow(new IllegalStateException("db down"));

		listener.on(event);

		assertThat(sent).isEmpty();
	}

	@Test
	void sendsNothingWithoutRecipients() {
		listener.on(new WeekPublishedEvent(event.publicationId(), storeId, WEEK, List.of()));

		assertThat(sent).isEmpty();
	}

	private Recipient schedule(Employee employee) {
		var published = new PublishedEmployee(employee.id(), new BigDecimal("8.00"),
				List.of(new PublishedShift(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(13, 0))));
		return new Recipient(employee.id(), Kind.SCHEDULE, false, published,
				new AssignmentHours(new BigDecimal("8.00"), new BigDecimal("4.00")));
	}

	private static Employee employee(String name) {
		return new Employee(UUID.randomUUID(), name, name.toLowerCase() + "@example.com", new BigDecimal("10.00"),
				BigDecimal.ZERO.setScale(2), null);
	}

}
