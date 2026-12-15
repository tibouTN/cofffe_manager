package com.coffemanager.auth.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.coffemanager.auth.domain.Role;
import com.coffemanager.auth.domain.UserAccount;
import com.coffemanager.auth.repository.UserAccountRepository;

/**
 * Creates the initial ADMIN account from environment variables on startup if no ADMIN exists yet.
 */
@Component
public class AdminBootstrapRunner implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(AdminBootstrapRunner.class);
	static final int MIN_PASSWORD_LENGTH = 12;

	private final UserAccountRepository userAccountRepository;
	private final PasswordEncoder passwordEncoder;
	private final String adminEmail;
	private final String adminPassword;

	public AdminBootstrapRunner(
			UserAccountRepository userAccountRepository,
			PasswordEncoder passwordEncoder,
			@Value("${app.bootstrap-admin.email:}") String adminEmail,
			@Value("${app.bootstrap-admin.password:}") String adminPassword) {
		this.userAccountRepository = userAccountRepository;
		this.passwordEncoder = passwordEncoder;
		this.adminEmail = adminEmail;
		this.adminPassword = adminPassword;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		boolean hasEmail = adminEmail != null && !adminEmail.isBlank();
		boolean hasPassword = adminPassword != null && !adminPassword.isBlank();

		if (!hasEmail && !hasPassword) {
			return;
		}
		if (hasEmail != hasPassword) {
			throw new IllegalStateException(
					"Both ADMIN_EMAIL and ADMIN_PASSWORD must be set together to bootstrap the initial admin.");
		}
		if (userAccountRepository.existsByRole(Role.ADMIN)) {
			return;
		}
		if (adminPassword.length() < MIN_PASSWORD_LENGTH) {
			throw new IllegalStateException(
					"ADMIN_PASSWORD must be at least " + MIN_PASSWORD_LENGTH + " characters long.");
		}

		String normalizedEmail = UserAccount.normalizeEmail(adminEmail);
		if (userAccountRepository.findByEmailIgnoreCase(normalizedEmail).isPresent()) {
			throw new IllegalStateException(
					"Cannot bootstrap ADMIN: an account with that email already exists.");
		}

		UserAccount admin = new UserAccount(
				normalizedEmail,
				passwordEncoder.encode(adminPassword),
				Role.ADMIN,
				"Admin",
				null,
				true);
		userAccountRepository.save(admin);
		log.info("Bootstrapped initial ADMIN account.");
	}
}
