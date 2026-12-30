package com.jin.everyonesplaylist.global.security.jwt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jin.everyonesplaylist.domain.user.entity.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.IncorrectClaimException;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.security.SignatureException;
import io.jsonwebtoken.security.WeakKeyException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class JwtTokenProviderTest {

  private static final String SECRET = encode("test-secret-key-for-jwt-provider-0001");
  private static final String OTHER_SECRET = encode("test-secret-key-for-jwt-provider-0002");

  private final UUID userId = UUID.randomUUID();
  private final UUID sessionId = UUID.randomUUID();
  private final JwtTokenProvider provider =
      createProvider(SECRET, Duration.ofMinutes(30), Duration.ofDays(7));

  @Test
  @DisplayName("Access Token에서 사용자 ID, 권한, 세션 ID를 추출한다")
  void accessToken_containsUserIdAndRoleAndSessionId() {
    Claims claims = provider.parseAccessToken(provider.createAccessToken(userId, Role.ADMIN, sessionId));

    assertThat(provider.getUserId(claims)).isEqualTo(userId);
    assertThat(provider.getRole(claims)).isEqualTo(Role.ADMIN);
    assertThat(provider.getSessionId(claims)).isEqualTo(sessionId);
  }

  @Test
  @DisplayName("세션 ID가 없는 토큰에서 세션 ID를 꺼내면 MalformedJwtException을 던진다")
  void missingSessionId() {
    Claims claims = provider.parseRefreshToken(provider.createRefreshToken(userId));

    assertThatThrownBy(() -> provider.getSessionId(claims))
        .isInstanceOf(MalformedJwtException.class);
  }

  @Test
  @DisplayName("Refresh Token에서 사용자 ID를 추출한다")
  void refreshToken_containsUserId() {
    Claims claims = provider.parseRefreshToken(provider.createRefreshToken(userId));

    assertThat(provider.getUserId(claims)).isEqualTo(userId);
  }

  @Test
  @DisplayName("같은 사용자에게 연속으로 발급해도 Refresh Token은 서로 다르다")
  void refreshToken_isUnique() {
    assertThat(provider.createRefreshToken(userId))
        .isNotEqualTo(provider.createRefreshToken(userId));
  }

  @Test
  @DisplayName("만료된 토큰은 ExpiredJwtException을 던진다")
  void expiredToken() {
    JwtTokenProvider expired =
        createProvider(SECRET, Duration.ofMinutes(-1), Duration.ofMinutes(-1));

    assertThatThrownBy(() -> provider.parseAccessToken(expired.createAccessToken(userId, Role.USER, sessionId)))
        .isInstanceOf(ExpiredJwtException.class);
    assertThatThrownBy(() -> provider.parseRefreshToken(expired.createRefreshToken(userId)))
        .isInstanceOf(ExpiredJwtException.class);
  }

  @Test
  @DisplayName("다른 키로 서명한 토큰은 SignatureException을 던진다")
  void forgedToken() {
    JwtTokenProvider other =
        createProvider(OTHER_SECRET, Duration.ofMinutes(30), Duration.ofDays(7));

    assertThatThrownBy(() -> provider.parseAccessToken(other.createAccessToken(userId, Role.ADMIN, sessionId)))
        .isInstanceOf(SignatureException.class);
  }

  @Test
  @DisplayName("Access Token과 Refresh Token은 서로 바꿔 쓸 수 없다")
  void tokenTypeMismatch() {
    assertThatThrownBy(() -> provider.parseAccessToken(provider.createRefreshToken(userId)))
        .isInstanceOf(IncorrectClaimException.class);
    assertThatThrownBy(() -> provider.parseRefreshToken(provider.createAccessToken(userId, Role.USER, sessionId)))
        .isInstanceOf(IncorrectClaimException.class);
  }

  @Test
  @DisplayName("비밀키가 256비트보다 짧으면 생성 시점에 실패한다")
  void weakSecret() {
    assertThatThrownBy(() -> createProvider(encode("short"), Duration.ofMinutes(30), Duration.ofDays(7)))
        .isInstanceOf(WeakKeyException.class);
  }

  private static JwtTokenProvider createProvider(String secret, Duration access, Duration refresh) {
    return new JwtTokenProvider(new JwtProperties(secret, access, refresh, false));
  }

  private static String encode(String value) {
    return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
  }
}
