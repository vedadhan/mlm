package com.ayuvexa.backend.auth;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

interface AuthSessionRepository extends JpaRepository<AuthSession, UUID> {

	@Query("""
			select s from AuthSession s join fetch s.user u left join fetch u.member
			where s.id = :id and s.revokedAt is null and s.expiresAt > :now""")
	Optional<AuthSession> findLive(UUID id, Instant now);

	@Transactional
	@Modifying
	@Query("update AuthSession s set s.revokedAt = :now where s.id = :id and s.revokedAt is null")
	void revoke(UUID id, Instant now);

	@Transactional
	@Modifying
	@Query("update AuthSession s set s.revokedAt = :now where s.user.id = :userId and s.id <> :keep and s.revokedAt is null")
	void revokeOthers(long userId, UUID keep, Instant now);

	@Transactional
	@Modifying
	@Query("""
			update AuthSession s set s.revokedAt = :now
			where s.revokedAt is null and s.user.id in (select u.id from User u where u.member.id = :memberId)""")
	void revokeAllOfMember(long memberId, Instant now);

	@Transactional
	@Modifying
	@Query("delete from AuthSession s where s.user.id = :userId and s.expiresAt <= :now")
	void deleteExpired(long userId, Instant now);

}
