package com.coffemanager.auth.repository;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.coffemanager.auth.domain.AuthToken;
import com.coffemanager.auth.domain.AuthTokenType;

public interface AuthTokenRepository extends JpaRepository<AuthToken, Long> {

	Optional<AuthToken> findByTokenHashAndTokenType(String tokenHash, AuthTokenType tokenType);

	@Modifying
	@Query("""
			UPDATE AuthToken t
			   SET t.usedAt = :now
			 WHERE t.user.id = :userId
			   AND t.tokenType = :tokenType
			   AND t.usedAt IS NULL
			""")
	void invalidateUnusedTokens(
			@Param("userId") Long userId,
			@Param("tokenType") AuthTokenType tokenType,
			@Param("now") Instant now);
}
