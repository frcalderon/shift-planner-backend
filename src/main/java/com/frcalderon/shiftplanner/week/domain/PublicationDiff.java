package com.frcalderon.shiftplanner.week.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.frcalderon.shiftplanner.planning.domain.WeekPlanEntry;

public record PublicationDiff(List<Change> changes) {

	public enum Status {
		NEW, UPDATED, UNCHANGED, REMOVED
	}

	// entry and current are null when the employee was removed from the week
	public record Change(UUID employeeId, Status status, WeekPlanEntry entry, PublishedEmployee current) {
	}

	public PublicationDiff {
		changes = List.copyOf(changes);
	}

	public static PublicationDiff of(Optional<WeekPublication> previous, List<WeekPlanEntry> plan) {
		Map<UUID, PublishedEmployee> published = previous.map(p -> p.employees().stream()
				.collect(Collectors.toMap(PublishedEmployee::employeeId, Function.identity()))).orElse(Map.of());
		var changes = new ArrayList<Change>();
		for (var entry : plan) {
			var current = PublishedEmployee.from(entry);
			var before = published.get(current.employeeId());
			var status = before == null ? Status.NEW
					: before.sameContentAs(current) ? Status.UNCHANGED : Status.UPDATED;
			changes.add(new Change(current.employeeId(), status, entry, current));
		}
		var inPlan = plan.stream().map(entry -> entry.assignment().employeeId()).collect(Collectors.toSet());
		published.keySet().stream().filter(id -> !inPlan.contains(id))
				.sorted(Comparator.comparing(UUID::toString))
				.forEach(id -> changes.add(new Change(id, Status.REMOVED, null, null)));
		return new PublicationDiff(changes);
	}

	public List<Change> notified() {
		return changes.stream().filter(change -> change.status() != Status.UNCHANGED).toList();
	}

	public List<PublishedEmployee> snapshot() {
		return changes.stream().map(Change::current).filter(current -> current != null).toList();
	}

}
