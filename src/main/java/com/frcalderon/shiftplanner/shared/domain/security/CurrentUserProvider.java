package com.frcalderon.shiftplanner.shared.domain.security;

import java.util.Optional;

public interface CurrentUserProvider {

	Optional<CurrentUser> current();

}
