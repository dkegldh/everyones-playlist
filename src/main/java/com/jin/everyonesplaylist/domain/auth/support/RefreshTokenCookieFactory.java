package com.jin.everyonesplaylist.domain.auth.support;

import com.jin.everyonesplaylist.global.security.jwt.JwtProperties;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RefreshTokenCookieFactory {

  public static final String COOKIE_NAME = "REFRESH_TOKEN";
  private static final String COOKIE_PATH = "/api/auth";

  private final JwtProperties jwtProperties;

  public ResponseCookie create(String refreshToken) {
    return build(refreshToken, jwtProperties.refreshTokenExpiration());
  }

  public ResponseCookie delete() {
    return build("", Duration.ZERO);
  }

  private ResponseCookie build(String value, Duration maxAge) {
    return ResponseCookie.from(COOKIE_NAME, value)
        .httpOnly(true)
        .secure(true)
        .sameSite("Lax")
        .path(COOKIE_PATH)
        .maxAge(maxAge)
        .build();
  }
}
