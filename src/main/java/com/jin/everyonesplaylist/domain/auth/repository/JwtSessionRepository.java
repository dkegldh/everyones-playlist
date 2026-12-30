package com.jin.everyonesplaylist.domain.auth.repository;

import com.jin.everyonesplaylist.domain.auth.entity.JwtSession;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JwtSessionRepository extends JpaRepository<JwtSession, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<JwtSession> findByRefreshTokenHash(String refreshTokenHash);

  @Modifying
  @Query("delete from JwtSession s where s.user.id = :userId")
  void deleteAllByUserId(@Param("userId") UUID userId);

  boolean existsByIdAndExpiresAtAfter(UUID id, Instant now);

  @Modifying
  @Query("delete from JwtSession s where s.refreshTokenHash = :hash")
  void deleteByRefreshTokenHash(@Param("hash") String hash);
}
