package com.frcalderon.shiftplanner.notification.application.service;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.frcalderon.shiftplanner.employee.domain.Employee;
import com.frcalderon.shiftplanner.notification.domain.EmailMessage;
import com.frcalderon.shiftplanner.planning.domain.AssignmentHours;
import com.frcalderon.shiftplanner.planning.domain.Shift;
import com.frcalderon.shiftplanner.planning.domain.WeekPlanEntry;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.week.domain.PublishedEmployee;
import com.frcalderon.shiftplanner.week.domain.PublishedShift;

// All user-facing text lives here (Spanish) so it can be translated later
@Component
public class WeeklyScheduleEmailBuilder {

	private static final Locale LOCALE = Locale.of("es", "ES");
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", LOCALE);
	private static final DateTimeFormatter DAY_DATE = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy",
			LOCALE);
	private static final String DAY_OFF = "Libre";

	public EmailMessage build(String storeName, IsoWeek week, WeekPlanEntry entry, Employee employee) {
		var period = "%d-W%02d".formatted(week.year(), week.week());
		var from = week.monday();
		var dates = DATE.format(from) + " al " + DATE.format(from.plusDays(6));
		var hours = entry.hours();
		var contracted = hours(hours.contractedHours());
		var planned = hours(hours.plannedHours());
		var difference = signed(hours.difference());
		var balance = signed(employee.currentBalance());

		var text = new StringBuilder();
		text.append("Hola ").append(employee.name()).append(",\n\n");
		text.append("Se ha cerrado la semana ").append(week.week()).append(" de ").append(week.year()).append(" (")
				.append(dates).append(") en ").append(storeName).append(". Este es tu horario final:\n\n");
		for (DayOfWeek day : DayOfWeek.values()) {
			text.append(DAY_DATE.format(from.plusDays(day.ordinal()))).append(": ")
					.append(shiftsOf(entry.shifts(), day)).append('\n');
		}
		text.append("\nHoras contratadas: ").append(contracted).append(" h\n");
		text.append("Horas planificadas: ").append(planned).append(" h\n");
		text.append("Diferencia: ").append(difference).append(" h\n");
		text.append("Saldo actual: ").append(balance).append(" h\n\n");
		text.append("Una diferencia positiva significa horas a tu favor.\n");

		var html = new StringBuilder();
		html.append("<html><body>");
		html.append("<p>Hola ").append(escape(employee.name())).append(",</p>");
		html.append("<p>Se ha cerrado la semana ").append(week.week()).append(" de ").append(week.year())
				.append(" (").append(dates).append(") en <strong>").append(escape(storeName))
				.append("</strong>. Este es tu horario final:</p>");
		html.append("<table border=\"1\" cellpadding=\"6\" cellspacing=\"0\">");
		for (DayOfWeek day : DayOfWeek.values()) {
			html.append("<tr><td>").append(DAY_DATE.format(from.plusDays(day.ordinal())))
					.append("</td><td>").append(shiftsOf(entry.shifts(), day)).append("</td></tr>");
		}
		html.append("</table>");
		html.append("<ul>");
		html.append("<li>Horas contratadas: ").append(contracted).append(" h</li>");
		html.append("<li>Horas planificadas: ").append(planned).append(" h</li>");
		html.append("<li>Diferencia: ").append(difference).append(" h</li>");
		html.append("<li>Saldo actual: <strong>").append(balance).append(" h</strong></li>");
		html.append("</ul>");
		html.append("<p>Una diferencia positiva significa horas a tu favor.</p>");
		html.append("</body></html>");

		return new EmailMessage(employee.email(), "Tu horario de la semana " + period, text.toString(),
				html.toString());
	}

	public EmailMessage buildPublished(String storeName, IsoWeek week, PublishedEmployee published,
			AssignmentHours hours, Employee employee, boolean republication) {
		var from = week.monday();
		var dates = dates(week);
		var contracted = hours(hours.contractedHours());
		var planned = hours(hours.plannedHours());
		var intro = republication
				? "Tu horario de la semana %d de %d (%s) en %s ha cambiado. Este es tu horario actualizado:"
				: "Ya está publicado tu horario de la semana %d de %d (%s) en %s:";

		var text = new StringBuilder();
		text.append("Hola ").append(employee.name()).append(",\n\n");
		text.append(intro.formatted(week.week(), week.year(), dates, storeName)).append("\n\n");
		for (DayOfWeek day : DayOfWeek.values()) {
			text.append(DAY_DATE.format(from.plusDays(day.ordinal()))).append(": ")
					.append(publishedShiftsOf(published.shifts(), day)).append('\n');
		}
		text.append("\nHoras contratadas: ").append(contracted).append(" h\n");
		text.append("Horas planificadas: ").append(planned).append(" h\n");

		var html = new StringBuilder();
		html.append("<html><body>");
		html.append("<p>Hola ").append(escape(employee.name())).append(",</p>");
		html.append("<p>").append(intro.formatted(week.week(), week.year(), dates, "<strong>" + escape(storeName) + "</strong>"))
				.append("</p>");
		html.append("<table border=\"1\" cellpadding=\"6\" cellspacing=\"0\">");
		for (DayOfWeek day : DayOfWeek.values()) {
			html.append("<tr><td>").append(DAY_DATE.format(from.plusDays(day.ordinal()))).append("</td><td>")
					.append(publishedShiftsOf(published.shifts(), day)).append("</td></tr>");
		}
		html.append("</table>");
		html.append("<ul>");
		html.append("<li>Horas contratadas: ").append(contracted).append(" h</li>");
		html.append("<li>Horas planificadas: ").append(planned).append(" h</li>");
		html.append("</ul>");
		html.append("</body></html>");

		return new EmailMessage(employee.email(), publishedSubject(week, republication), text.toString(),
				html.toString());
	}

	public EmailMessage buildNoShifts(String storeName, IsoWeek week, Employee employee, boolean republication) {
		var dates = dates(week);
		var sentence = republication
				? "Ya no tienes turnos la semana %d de %d (%s) en %s."
				: "No tienes turnos esta semana: la semana %d de %d (%s) en %s.";

		var text = "Hola " + employee.name() + ",\n\n"
				+ sentence.formatted(week.week(), week.year(), dates, storeName) + "\n";
		var html = "<html><body><p>Hola " + escape(employee.name()) + ",</p><p>"
				+ sentence.formatted(week.week(), week.year(), dates, "<strong>" + escape(storeName) + "</strong>")
				+ "</p></body></html>";

		return new EmailMessage(employee.email(), publishedSubject(week, republication), text, html);
	}

	private static String publishedSubject(IsoWeek week, boolean republication) {
		return (republication ? "Tu horario actualizado de la semana " : "Tu horario de la semana ") + period(week);
	}

	private static String period(IsoWeek week) {
		return "%d-W%02d".formatted(week.year(), week.week());
	}

	private static String dates(IsoWeek week) {
		var from = week.monday();
		return DATE.format(from) + " al " + DATE.format(from.plusDays(6));
	}

	private static String publishedShiftsOf(List<PublishedShift> shifts, DayOfWeek day) {
		var forDay = shifts.stream().filter(shift -> shift.day() == day).sorted(PublishedShift.ORDER)
				.map(shift -> time(shift.start()) + "–" + time(shift.end())).collect(Collectors.joining(", "));
		return forDay.isEmpty() ? DAY_OFF : forDay;
	}

	private static String shiftsOf(List<Shift> shifts, DayOfWeek day) {
		var forDay = shifts.stream().filter(shift -> shift.day() == day)
				.sorted(Comparator.comparing(Shift::startTime)).map(WeeklyScheduleEmailBuilder::range)
				.collect(Collectors.joining(", "));
		return forDay.isEmpty() ? DAY_OFF : forDay;
	}

	private static String range(Shift shift) {
		return time(shift.startTime()) + "–" + time(shift.endTime());
	}

	private static String time(LocalTime time) {
		return TIME.format(time);
	}

	private static String hours(BigDecimal value) {
		return String.format(LOCALE, "%.2f", value);
	}

	private static String signed(BigDecimal value) {
		return value.signum() == 0 ? hours(value) : String.format(LOCALE, "%+.2f", value);
	}

	private static String escape(String value) {
		var escaped = new StringBuilder(value.length());
		for (char c : value.toCharArray()) {
			switch (c) {
				case '&' -> escaped.append("&amp;");
				case '<' -> escaped.append("&lt;");
				case '>' -> escaped.append("&gt;");
				case '"' -> escaped.append("&quot;");
				case '\'' -> escaped.append("&#39;");
				default -> escaped.append(c);
			}
		}
		return escaped.toString();
	}

}
