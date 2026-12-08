package com.frcalderon.shiftplanner.week.application.usecase;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.frcalderon.shiftplanner.planning.application.usecase.GetWeekPlanUseCase;
import com.frcalderon.shiftplanner.shared.domain.IsoWeek;
import com.frcalderon.shiftplanner.shared.domain.exception.WeekClosedException;
import com.frcalderon.shiftplanner.shared.domain.security.CurrentUser;
import com.frcalderon.shiftplanner.shared.domain.security.CurrentUserProvider;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;
import com.frcalderon.shiftplanner.week.domain.PublicationDiff;
import com.frcalderon.shiftplanner.week.domain.WeekPublication;
import com.frcalderon.shiftplanner.week.domain.WeekPublicationResult;
import com.frcalderon.shiftplanner.week.domain.event.WeekPublishedEvent;
import com.frcalderon.shiftplanner.week.domain.exception.WeekAlreadyEndedException;
import com.frcalderon.shiftplanner.week.domain.exception.WeekWithoutAssignmentsException;
import com.frcalderon.shiftplanner.week.domain.repository.WeekClosureRepository;
import com.frcalderon.shiftplanner.week.domain.repository.WeekPublicationRepository;

@Service
@Transactional
public class PublishWeekUseCase {

	private static final String SYSTEM_USER = "system";

	private final GetStoreUseCase getStore;
	private final GetWeekPlanUseCase getWeekPlan;
	private final WeekClosureRepository closures;
	private final WeekPublicationRepository publications;
	private final CurrentUserProvider currentUser;
	private final ApplicationEventPublisher events;
	private final Clock clock;

	public PublishWeekUseCase(GetStoreUseCase getStore, GetWeekPlanUseCase getWeekPlan, WeekClosureRepository closures,
			WeekPublicationRepository publications, CurrentUserProvider currentUser, ApplicationEventPublisher events,
			Clock clock) {
		this.getStore = getStore;
		this.getWeekPlan = getWeekPlan;
		this.closures = closures;
		this.publications = publications;
		this.currentUser = currentUser;
		this.events = events;
		this.clock = clock;
	}

	public WeekPublicationResult publish(UUID storeId, IsoWeek week) {
		getStore.get(storeId);
		// the plan is read after the exclusive lock, so the snapshot is the last committed state of the week
		closures.lockExclusive(storeId, week);
		if (closures.find(storeId, week).isPresent()) {
			throw new WeekClosedException(storeId, week);
		}
		var now = clock.instant();
		if (week.hasEndedBy(LocalDate.now(clock))) {
			throw new WeekAlreadyEndedException(storeId, week);
		}
		var previous = publications.find(storeId, week);
		var plan = getWeekPlan.get(storeId, week);
		if (plan.isEmpty() && previous.isEmpty()) {
			throw new WeekWithoutAssignmentsException(storeId, week);
		}
		var diff = PublicationDiff.of(previous, plan);
		var publishedBy = currentUser.current().map(CurrentUser::username).orElse(SYSTEM_USER);
		var saved = publications.save(new WeekPublication(previous.map(WeekPublication::id).orElse(null), storeId, week,
				now, publishedBy, diff.snapshot()));
		var notified = diff.notified();
		if (!notified.isEmpty()) {
			events.publishEvent(new WeekPublishedEvent(saved.id(), storeId, week,
					notified.stream().map(PublishWeekUseCase::toRecipient).toList()));
		}
		return new WeekPublicationResult(saved, notified.stream().map(PublicationDiff.Change::employeeId).toList());
	}

	private static WeekPublishedEvent.Recipient toRecipient(PublicationDiff.Change change) {
		var firstTime = change.status() == PublicationDiff.Status.NEW;
		if (change.current() == null || change.current().shifts().isEmpty()) {
			return new WeekPublishedEvent.Recipient(change.employeeId(), WeekPublishedEvent.Kind.NO_SHIFTS, firstTime,
					change.current(), change.entry() == null ? null : change.entry().hours());
		}
		return new WeekPublishedEvent.Recipient(change.employeeId(), WeekPublishedEvent.Kind.SCHEDULE, firstTime,
				change.current(), change.entry().hours());
	}

}
