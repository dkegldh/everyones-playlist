package com.jin.everyonesplaylist.domain.auth.service;

import com.jin.everyonesplaylist.domain.auth.entity.JwtSession;
import com.jin.everyonesplaylist.domain.auth.repository.JwtSessionRepository;
import com.jin.everyonesplaylist.domain.user.repository.UserRepository;
import com.jin.everyonesplaylist.global.security.jwt.JwtProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class JwtRegistry {

  private final JwtSessionRepository jwtSessionRepository;
  private final UserRepository userRepository;
  private final JwtProperties jwtProperties;

  // 로그인: 기존 세션을 무효화하고 새 세션을 등록한 뒤 세션 ID를 반환
  public UUID register(UUID userId, String refreshToken) {
    if(!jwtProperties.allowConcurrentLogin()) {
      jwtSessionRepository.deleteAllByUserId(userId);
    }
    JwtSession session = JwtSession.create(
        userRepository.getReferenceById(userId), hash(refreshToken), newExpiresAt());
    return jwtSessionRepository.save(session).getId();
  }

  // 인증 필터: 세션이 살아 있는지 확인
  @Transactional(readOnly = true)
  public boolean isActive(UUID sessionId) {
    return jwtSessionRepository.existsByIdAndExpiresAtAfter(sessionId, Instant.now());
  }

  // 재발급: 기존 Refresh Token을 새 토큰으로 교체
  public Optional<JwtSession> rotate(String oldRefreshToken, String newRefreshToken) {
    Optional<JwtSession> session = jwtSessionRepository
        .findByRefreshTokenHash(hash(oldRefreshToken))
        .filter(found -> !found.isExpired(Instant.now()));
    session.ifPresent(found -> found.rotate(hash(newRefreshToken), newExpiresAt()));
    return session;
  }

  // 로그아웃
  public void invalidate(String refreshToken) {
    jwtSessionRepository.deleteByRefreshTokenHash(hash(refreshToken));
  }

  // 권한 변경∙계정 잠금
  public void invalidateAll(UUID userId) {
    jwtSessionRepository.deleteAllByUserId(userId);
  }

  private Instant newExpiresAt() {
    return Instant.now().plus(jwtProperties.refreshTokenExpiration());
  }

  private String hash(String token) {
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256")
          .digest(token.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256을 사용할 수 없습니다.", e);
    }
  }
}
