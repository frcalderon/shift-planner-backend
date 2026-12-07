package com.frcalderon.shiftplanner.shared.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.frcalderon.shiftplanner.shared.domain.security.CurrentUser;
import com.frcalderon.shiftplanner.shared.domain.security.CurrentUserProvider;
import com.frcalderon.shiftplanner.shared.domain.security.Role;

class JpaAuditingConfigTest {

	private final JpaAuditingConfig config = new JpaAuditingConfig();

	@Test
	void auditorIsTheCurrentUsername() {
		CurrentUserProvider provider = () -> Optional.of(new CurrentUser("sub-1", "ana", Set.of(Role.ADMIN)));

		assertThat(config.auditorAware(provider).getCurrentAuditor()).contains("ana");
	}

	@Test
	void auditorIsSystemWithoutAnAuthenticatedUser() {
		CurrentUserProvider provider = Optional::empty;

		assertThat(config.auditorAware(provider).getCurrentAuditor()).contains("system");
	}

}
