package edu.cit.balacy.MaraMate.controller;

import edu.cit.balacy.MaraMate.model.Role;
import org.springframework.security.oauth2.jwt.Jwt;

/** Reads the signed-in user's id and role from the verified token. */
final class Principals {

	private Principals() {
	}

	static Long id(Jwt jwt) {
		return Long.valueOf(jwt.getSubject());
	}

	static Role role(Jwt jwt) {
		return Role.valueOf(jwt.getClaimAsString("role"));
	}
}
