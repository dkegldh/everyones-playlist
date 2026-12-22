package com.jin.everyonesplaylist.domain.auth.support;

import com.jin.everyonesplaylist.global.security.jwt.JwtProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RefreshTokenCookieFactory {

  private static final String COOKIE_NAME = "REFRESH_TOKEN";
  private static final String COOKIE_PATH = "/api/auth";

  private final JwtProperties jwtProperties;

  public ResponseCookie create(String refreshToken) {
    return ResponseCookie.from(COOKIE_NAME, refreshToken)
        .httpOnly(true)
        .secure(true)
        .sameSite("Lax")
        .path(COOKIE_PATH)
        .maxAge(jwtProperties.refreshTokenExpiration())
        .build();
  }
}
