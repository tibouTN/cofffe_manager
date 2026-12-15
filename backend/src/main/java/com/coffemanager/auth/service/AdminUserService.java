package com.coffemanager.auth.service;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.coffemanager.auth.domain.Role;
import com.coffemanager.auth.domain.UserAccount;
import com.coffemanager.auth.dto.AdminUserResponse;
import com.coffemanager.auth.dto.CreateStaffUserRequest;
import com.coffemanager.auth.dto.UpdateUserStatusRequest;
import com.coffemanager.auth.exception.AdminUserActionException;
import com.coffemanager.auth.repository.UserAccountRepository;
import com.coffemanager.common.PagedResponse;
import com.coffemanager.common.TextNormalizer;

@Service
@PreAuthorize("hasRole('ADMIN')")
public class AdminUserService {

	private final UserAccountRepository userAccountRepository;
	private final PasswordEncoder passwordEncoder;

	public AdminUserService(
			UserAccountRepository userAccountRepository,
			PasswordEncoder passwordEncoder) {
		this.userAccountRepository = userAccountRepository;
		this.passwordEncoder = passwordEncoder;
	}

	@Transactional(readOnly = true)
	public PagedResponse<AdminUserResponse> listUsers(int page, int size) {
		if (page < 0 || size < 1 || size > PagedResponse.MAX_PAGE_SIZE) {
			throw new AdminUserActionException(HttpStatus.BAD_REQUEST, "invalid_pagination");
		}
		Page<AdminUserResponse> result = userAccountRepository
				.findAll(PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "id")))
				.map(AdminUserResponse::from);
		return PagedResponse.from(result);
	}

	@Transactional
	public AdminUserResponse createStaffUser(CreateStaffUserRequest request) {
		if (request.role() != Role.STAFF && request.role() != Role.ADMIN) {
			throw new AdminUserActionException(HttpStatus.BAD_REQUEST, "invalid_staff_role");
		}
		String normalizedEmail = UserAccount.normalizeEmail(request.email());
		if (userAccountRepository.findByEmailIgnoreCase(normalizedEmail).isPresent()) {
			throw new AdminUserActionException(HttpStatus.CONFLICT, "email_already_exists");
		}

		UserAccount account = new UserAccount(
				normalizedEmail,
				passwordEncoder.encode(request.password()),
				request.role(),
				TextNormalizer.trimToNull(request.fullName()),
				TextNormalizer.trimToNull(request.phone()),
				true);
		try {
			return AdminUserResponse.from(userAccountRepository.saveAndFlush(account));
		} catch (DataIntegrityViolationException ex) {
			throw new AdminUserActionException(HttpStatus.CONFLICT, "email_already_exists");
		}
	}

	@Transactional
	public AdminUserResponse updateUserStatus(Long targetUserId, Long actorUserId, UpdateUserStatusRequest request) {
		if (targetUserId.equals(actorUserId) && Boolean.FALSE.equals(request.enabled())) {
			throw new AdminUserActionException(HttpStatus.BAD_REQUEST, "cannot_disable_self");
		}
		UserAccount account = userAccountRepository.findById(targetUserId)
				.orElseThrow(() -> new AdminUserActionException(HttpStatus.NOT_FOUND, "user_not_found"));
		boolean enabled = request.enabled();
		account.setEnabled(enabled);
		if (!enabled) {
			// Immediately invalidate any active session on the user's next request.
			account.incrementSessionVersion();
		}
		return AdminUserResponse.from(account);
	}
}
