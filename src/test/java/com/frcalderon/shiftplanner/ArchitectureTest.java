package com.frcalderon.shiftplanner;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.frcalderon.shiftplanner.planning.application.usecase.GetAssignmentUseCase;
import com.frcalderon.shiftplanner.shared.infrastructure.adapter.in.rest.ApiExceptionHandler;
import com.frcalderon.shiftplanner.shared.infrastructure.security.AdminOnly;
import com.frcalderon.shiftplanner.shared.infrastructure.security.AdminOrManager;
import com.frcalderon.shiftplanner.store.application.StoreAccessGuard;
import com.frcalderon.shiftplanner.store.application.usecase.GetStoreUseCase;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

@AnalyzeClasses(packages = "com.frcalderon.shiftplanner", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

	@ArchTest
	static final ArchRule domainDoesNotDependOnOuterLayers = noClasses()
			.that().resideInAPackage("..domain..")
			.should().dependOnClassesThat().resideInAnyPackage("..application..", "..infrastructure..");

	@ArchTest
	static final ArchRule everyRestControllerDeclaresItsRoles = classes()
			.that().areAnnotatedWith(RestController.class).or().areAnnotatedWith(Controller.class)
			.should().beAnnotatedWith(AdminOrManager.class).orShould().beAnnotatedWith(AdminOnly.class)
			.because("a new endpoint must pick @AdminOrManager or @AdminOnly, not permitAll or plain authentication");

	@ArchTest
	static final ArchRule storeScopedUseCasesCheckStoreAccess = classes()
			.that().resideInAnyPackage("com.frcalderon.shiftplanner.schedule.application.usecase",
					"com.frcalderon.shiftplanner.planning.application.usecase",
					"com.frcalderon.shiftplanner.week.application.usecase")
			.and().haveSimpleNameEndingWith("UseCase").and().areNotNestedClasses()
			.should().dependOnClassesThat().haveFullyQualifiedName(StoreAccessGuard.class.getName())
			.orShould().dependOnClassesThat().haveFullyQualifiedName(GetStoreUseCase.class.getName())
			.orShould().dependOnClassesThat().haveFullyQualifiedName(GetAssignmentUseCase.class.getName())
			.because("data of a store must go through StoreAccessGuard (directly or via GetStoreUseCase/GetAssignmentUseCase)"
					+ " so a MANAGER cannot reach stores that are not assigned to them");

	@ArchTest
	static final ArchRule domainIsFrameworkFree = noClasses()
			.that().resideInAPackage("..domain..")
			.should().dependOnClassesThat().resideInAnyPackage(
					"org.springframework..", "jakarta.persistence..", "org.hibernate..");

	@ArchTest
	static final ArchRule applicationDoesNotDependOnInfrastructure = noClasses()
			.that().resideInAPackage("..application..")
			.should().dependOnClassesThat().resideInAPackage("..infrastructure..");

	@ArchTest
	static final ArchRule inboundAdaptersDoNotDependOnOutboundAdapters = noClasses()
			.that().resideInAPackage("..adapter.in..")
			.should().dependOnClassesThat().resideInAPackage("..adapter.out..");

	@ArchTest
	static final ArchRule inboundAdaptersGoThroughUseCases = noClasses()
			.that().resideInAPackage("..adapter.in..")
			.should().dependOnClassesThat().resideInAPackage("..domain.repository..");

	@ArchTest
	static final ArchRule contextsAreFreeOfCycles = slices()
			.matching("com.frcalderon.shiftplanner.(*)..")
			.should().beFreeOfCycles();

	@ArchTest
	static final ArchRule contextAdvicesExtendApiExceptionHandlerWithContextOrder = classes()
			.that().areAnnotatedWith(RestControllerAdvice.class).or().areAnnotatedWith(ControllerAdvice.class)
			.and().resideOutsideOfPackage("..shared..")
			.should().beAssignableTo(ApiExceptionHandler.class)
			.andShould(new ArchCondition<JavaClass>("be annotated with @Order(ApiExceptionHandler.CONTEXT_ORDER)") {
				@Override
				public void check(JavaClass item, ConditionEvents events) {
					boolean ok = item.isAnnotatedWith(Order.class)
							&& item.getAnnotationOfType(Order.class).value() == ApiExceptionHandler.CONTEXT_ORDER;
					events.add(new SimpleConditionEvent(item, ok, item.getName()
							+ (ok ? " has" : " lacks") + " @Order(CONTEXT_ORDER)"));
				}
			});

	@ArchTest
	static final ArchRule exceptionAdvicesDeclareOrder = classes()
			.that().areAnnotatedWith(RestControllerAdvice.class).or().areAnnotatedWith(ControllerAdvice.class)
			.should().beAnnotatedWith(Order.class);

}
