package com.ayuvexa.backend.auth;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

interface UserRepository extends JpaRepository<User, Long> {

	@Query("""
			select u from User u join fetch u.member m
			where u.role = com.ayuvexa.backend.auth.Role.ROLE_USER and (u.username = :code or m.email = :email)""")
	Optional<User> findMemberLogin(String code, String email);

	Optional<User> findByUsernameAndRole(String username, Role role);

	boolean existsByRole(Role role);

	Optional<User> findByMemberId(Long memberId);

	/**
	 * Counts a failed sign-in and locks the account at the limit. A single statement, so simultaneous
	 * guesses are all counted. An expired lock starts a new count.
	 */
	@Transactional
	@Modifying
	@Query(nativeQuery = true, value = """
			UPDATE users SET
			  failed_attempts = CASE WHEN locked_until <= :now THEN 1 ELSE failed_attempts + 1 END,
			  locked_until = CASE
			    WHEN locked_until > :now THEN locked_until
			    WHEN (CASE WHEN locked_until <= :now THEN 1 ELSE failed_attempts + 1 END) >= :limit THEN :lockUntil
			  END
			WHERE id = :id""")
	void recordFailure(long id, Instant now, int limit, Instant lockUntil);

	@Transactional
	@Modifying
	@Query(nativeQuery = true, value = "UPDATE users SET failed_attempts = 0, locked_until = NULL WHERE id = :id")
	void unlock(long id);

	/** Returns 0 if the account was locked while the password was being checked. */
	@Transactional
	@Modifying
	@Query(nativeQuery = true, value = """
			UPDATE users SET failed_attempts = 0, locked_until = NULL
			WHERE id = :id AND (locked_until IS NULL OR locked_until <= :now)""")
	int clearFailures(long id, Instant now);

}
