package edu.cit.balacy.MaraMate.security;

import edu.cit.balacy.MaraMate.model.AccountStatus;
import edu.cit.balacy.MaraMate.repository.UserRepository;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.stereotype.Component;

/**
 * Turns a verified token into an authentication, and refuses it when the account has since been suspended or rejected.
 * Without this, a suspended user would keep working until their 8-hour token ran out (FR-068).
 */
@Component
public class ActiveUserJwtConverter implements Converter<Jwt, AbstractAuthenticationToken> {

	private final UserRepository users;
	private final JwtAuthenticationConverter delegate;

	public ActiveUserJwtConverter(UserRepository users) {
		this.users = users;
		JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
		authorities.setAuthoritiesClaimName("role");
		authorities.setAuthorityPrefix("ROLE_");
		this.delegate = new JwtAuthenticationConverter();
		this.delegate.setJwtGrantedAuthoritiesConverter(authorities);
	}

	@Override
	public AbstractAuthenticationToken convert(Jwt jwt) {
		Long id;
		try {
			id = Long.valueOf(jwt.getSubject());
		} catch (NumberFormatException e) {
			throw new BadCredentialsException("Invalid token subject.");
		}
		boolean active = users.findById(id).map(u -> u.getStatus() == AccountStatus.ACTIVE).orElse(false);
		if (!active) {
			throw new BadCredentialsException("This account is no longer active.");
		}
		return delegate.convert(jwt);
	}
}
