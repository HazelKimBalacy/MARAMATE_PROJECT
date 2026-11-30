package edu.cit.balacy.MaraMate.service;

import edu.cit.balacy.MaraMate.model.AccountStatus;
import edu.cit.balacy.MaraMate.model.Role;
import edu.cit.balacy.MaraMate.model.User;
import edu.cit.balacy.MaraMate.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Creates the first administrator when BOOTSTRAP_ADMIN_EMAIL and BOOTSTRAP_ADMIN_PASSWORD are set and no such account
 * exists. There is no built-in default password: without these variables no admin is created.
 */
@Component
public class AdminBootstrap implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

	private final UserRepository users;
	private final PasswordEncoder encoder;
	private final String email;
	private final String password;
	private final String name;
	private final String mobile;

	public AdminBootstrap(UserRepository users, PasswordEncoder encoder,
						  @Value("${maramate.bootstrap-admin.email:}") String email,
						  @Value("${maramate.bootstrap-admin.password:}") String password,
						  @Value("${maramate.bootstrap-admin.name:MaraMate Administrator}") String name,
						  @Value("${maramate.bootstrap-admin.mobile:09000000000}") String mobile) {
		this.users = users;
		this.encoder = encoder;
		this.email = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
		this.password = password == null ? "" : password;
		this.name = name;
		this.mobile = mobile;
	}

	@Override
	public void run(ApplicationArguments args) {
		if (email.isEmpty() || password.isEmpty()) {
			return;
		}
		if (password.length() < 8) {
			log.warn("BOOTSTRAP_ADMIN_PASSWORD must be at least 8 characters. No administrator was created.");
			return;
		}
		if (users.existsByEmail(email)) {
			return;
		}
		User admin = new User();
		admin.setFullName(name);
		admin.setEmail(email);
		admin.setMobileNumber(mobile);
		admin.setPasswordHash(encoder.encode(password));
		admin.setRole(Role.ADMIN);
		admin.setStatus(AccountStatus.ACTIVE);
		users.save(admin);
		log.info("Created the administrator account {}.", email);
	}
}
