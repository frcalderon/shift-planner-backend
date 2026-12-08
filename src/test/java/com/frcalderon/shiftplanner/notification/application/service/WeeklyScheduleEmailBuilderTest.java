package com.frcalderon.shiftplanner.notification.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.planning.domain.AssignmentHours;
import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.planning.domain.WeekPlanEntry;
import com.frcalderon.shiftplanner.planning.domain.WeeklyAssignment;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.week.domain.PublishedEmployee;
import com.frcalderon.shiftplanner.week.domain.PublishedShift;

class WeeklyScheduleEmailBuilderTest {

	private final WeeklyScheduleEmailBuilder builder = new WeeklyScheduleEmailBuilder();

	@Test
	void buildsSpanishTextAndHtmlWithShiftsDaysOffAndFigures() {
		var message = builder.build("Centro", new IsoWeek(2026, 49), entry("8.00", shifts()), employee("Ana", "12.50"));

		assertThat(message.to()).isEqualTo("ana@example.com");
		assertThat(message.subject()).isEqualTo("Tu horario de la semana 2026-W49").doesNotContain("Ana");
		assertThat(message.text()).contains("Hola Ana,", "semana 49 de 2026 (30 de noviembre de 2026 al 6 de diciembre de 2026) en Centro",
				"lunes 30 de noviembre de 2026: 09:00–13:00, 17:00–21:00", "martes 1 de diciembre de 2026: 09:00–13:00",
				"miércoles 2 de diciembre de 2026: Libre", "domingo 6 de diciembre de 2026: Libre", "Horas contratadas: 8,00 h",
				"Horas planificadas: 12,00 h", "Diferencia: +4,00 h", "Saldo actual: +12,50 h");
		assertThat(message.html()).contains("Hola Ana,", "<td>lunes 30 de noviembre de 2026</td><td>09:00–13:00, 17:00–21:00</td>",
				"<td>miércoles 2 de diciembre de 2026</td><td>Libre</td>", "Diferencia: +4,00 h", "Saldo actual: <strong>+12,50 h");
	}

	@Test
	void differenceAndBalanceCarryAnExplicitSignAndZeroHasNone() {
		var negative = builder.build("Centro", new IsoWeek(2026, 49), entry("10.00", shifts().subList(0, 1)),
				employee("Bea", "-3.25"));
		assertThat(negative.text()).contains("Diferencia: -6,00 h", "Saldo actual: -3,25 h");

		var zero = builder.build("Centro", new IsoWeek(2026, 49), entry("4.00", shifts().subList(0, 1)),
				employee("Carla", "0.00"));
		assertThat(zero.text()).contains("Diferencia: 0,00 h", "Saldo actual: 0,00 h").doesNotContain("+0,00");
	}

	@Test
	void usesIsoWeekDatesAcrossYearBoundariesAndWeek53() {
		var w53 = builder.build("Centro", new IsoWeek(2026, 53), entry("0.00", List.of()), employee("Ana", "0.00"));
		assertThat(w53.subject()).isEqualTo("Tu horario de la semana 2026-W53");
		assertThat(w53.text()).contains("(28 de diciembre de 2026 al 3 de enero de 2027)");

		var w01 = builder.build("Centro", new IsoWeek(2025, 1), entry("0.00", List.of()), employee("Ana", "0.00"));
		assertThat(w01.text()).contains("(30 de diciembre de 2024 al 5 de enero de 2025)");
	}

	@Test
	void escapesHtmlInNameAndStoreButNotInThePlainText() {
		var message = builder.build("A&B <Tienda>", new IsoWeek(2026, 49), entry("0.00", List.of()),
				employee("<script>\"x\"</script>", "0.00"));

		assertThat(message.html()).doesNotContain("<script>").contains("&lt;script&gt;&quot;x&quot;&lt;/script&gt;",
				"A&amp;B &lt;Tienda&gt;");
		assertThat(message.text()).contains("<script>\"x\"</script>", "A&B <Tienda>");
	}

	@Test
	void publishedScheduleListsShiftsDaysOffAndHoursWithoutBalanceOrDifference() {
		var published = publishedWithSplitShift();

		var message = builder.buildPublished("Centro", new IsoWeek(2026, 49), published,
				new AssignmentHours(new BigDecimal("8.00"), new BigDecimal("12.00")), employee("Ana", "12.50"), true);

		assertThat(message.to()).isEqualTo("ana@example.com");
		assertThat(message.subject()).isEqualTo("Tu horario de la semana 2026-W49").doesNotContain("Ana");
		assertThat(message.text()).contains("Hola Ana,", "Ya está publicado tu horario de la semana 49 de 2026",
				"en Centro", "lunes 30 de noviembre de 2026: 09:00–13:00, 17:00–21:00",
				"martes 1 de diciembre de 2026: 09:00–13:00", "miércoles 2 de diciembre de 2026: Libre",
				"Horas contratadas: 8,00 h", "Horas planificadas: 12,00 h").doesNotContain("Saldo", "Diferencia");
		assertThat(message.html()).contains("<td>lunes 30 de noviembre de 2026</td><td>09:00–13:00, 17:00–21:00</td>",
				"<td>miércoles 2 de diciembre de 2026</td><td>Libre</td>", "Horas planificadas: 12,00 h")
				.doesNotContain("Saldo", "Diferencia");
	}

	@Test
	void republishedScheduleHasAnUpdatedSubjectAndIntro() {
		var message = builder.buildPublished("Centro", new IsoWeek(2026, 49), publishedWithSplitShift(),
				new AssignmentHours(new BigDecimal("8.00"), new BigDecimal("12.00")), employee("Ana", "0.00"), false);

		assertThat(message.subject()).isEqualTo("Tu horario actualizado de la semana 2026-W49");
		assertThat(message.text()).contains("ha cambiado", "horario actualizado");
	}

	@Test
	void noShiftsEmailIsNeutralForNewRecipientsAndSaysNoLongerOtherwise() {
		var first = builder.buildNoShifts("Centro", new IsoWeek(2026, 49), employee("Ana", "0.00"), true);
		assertThat(first.subject()).isEqualTo("Tu horario de la semana 2026-W49");
		assertThat(first.text()).contains("Hola Ana,", "No tienes turnos asignados esta semana", "semana 49 de 2026", "en Centro")
				.doesNotContain("Saldo");
		assertThat(first.html()).contains("No tienes turnos asignados esta semana", "<strong>Centro</strong>");

		var later = builder.buildNoShifts("Centro", new IsoWeek(2026, 49), employee("Ana", "0.00"), false);
		assertThat(later.subject()).isEqualTo("Tu horario actualizado de la semana 2026-W49");
		assertThat(later.text()).contains("Ya no tienes turnos la semana 49 de 2026");
	}

	@Test
	void publishedEmailsEscapeHtmlInNameAndStore() {
		var schedule = builder.buildPublished("A&B <Tienda>", new IsoWeek(2026, 49), publishedWithSplitShift(),
				new AssignmentHours(new BigDecimal("8.00"), new BigDecimal("12.00")),
				employee("<script>x</script>", "0.00"), true);
		var none = builder.buildNoShifts("A&B <Tienda>", new IsoWeek(2026, 49), employee("<script>x</script>", "0.00"),
				true);

		for (var message : List.of(schedule, none)) {
			assertThat(message.html()).doesNotContain("<script>").contains("&lt;script&gt;x&lt;/script&gt;",
					"A&amp;B &lt;Tienda&gt;");
			assertThat(message.text()).contains("<script>x</script>", "A&B <Tienda>");
		}
	}

	private static PublishedEmployee publishedWithSplitShift() {
		return new PublishedEmployee(UUID.randomUUID(), new BigDecimal("8.00"),
				List.of(new PublishedShift(DayOfWeek.MONDAY, LocalTime.of(17, 0), LocalTime.of(21, 0)),
						new PublishedShift(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(13, 0)),
						new PublishedShift(DayOfWeek.TUESDAY, LocalTime.of(9, 0), LocalTime.of(13, 0))));
	}

	private static List<Shift> shifts() {
		var assignmentId = UUID.randomUUID();
		return List.of(shift(assignmentId, DayOfWeek.MONDAY, "17:00", "21:00"),
				shift(assignmentId, DayOfWeek.MONDAY, "09:00", "13:00"),
				shift(assignmentId, DayOfWeek.TUESDAY, "09:00", "13:00"));
	}

	private static Shift shift(UUID assignmentId, DayOfWeek day, String start, String end) {
		return new Shift(UUID.randomUUID(), assignmentId, day, LocalTime.parse(start), LocalTime.parse(end), null);
	}

	private static WeekPlanEntry entry(String contracted, List<Shift> shifts) {
		var assignment = new WeeklyAssignment(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
				new IsoWeek(2026, 49), new BigDecimal(contracted), null);
		var planned = shifts.stream().mapToLong(Shift::durationMinutes).sum();
		return new WeekPlanEntry(assignment, "n", shifts, new AssignmentHours(new BigDecimal(contracted),
				BigDecimal.valueOf(planned).divide(BigDecimal.valueOf(60), 2, java.math.RoundingMode.UNNECESSARY)));
	}

	private static Employee employee(String name, String balance) {
		return new Employee(UUID.randomUUID(), name, name.toLowerCase() + "@example.com", new BigDecimal("10.00"),
				new BigDecimal(balance), null);
	}

}
