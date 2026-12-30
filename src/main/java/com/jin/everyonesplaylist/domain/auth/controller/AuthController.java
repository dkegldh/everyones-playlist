package com.jin.everyonesplaylist.domain.auth.controller;

import com.jin.everyonesplaylist.domain.auth.dto.SignInResponse;
import com.jin.everyonesplaylist.domain.auth.dto.SignInResult;
import com.jin.everyonesplaylist.domain.auth.service.AuthService;
import com.jin.everyonesplaylist.domain.auth.support.RefreshTokenCookieFactory;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

  private final AuthService authService;
  private final RefreshTokenCookieFactory refreshTokenCookieFactory;

  public AuthController(AuthService authService,
      RefreshTokenCookieFactory refreshTokenCookieFactory) {
    this.authService = authService;
    this.refreshTokenCookieFactory = refreshTokenCookieFactory;
  }

  @Operation(summary = "로그인")
  @SecurityRequirements
  @PostMapping(value = "/sign-in", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
  public ResponseEntity<SignInResponse> signIn(
      @RequestParam String username, @RequestParam String password) {
    return toResponse(authService.signIn(username, password));
  }

  @Operation(summary = "토큰 재발급")
  @SecurityRequirements
  @PostMapping("/refresh")
  public ResponseEntity<SignInResponse> refresh(
      @CookieValue(name = RefreshTokenCookieFactory.COOKIE_NAME, required = false)
      String refreshToken) {
    return toResponse(authService.refresh(refreshToken));
  }

  @Operation(summary = "CSRF 토큰 발급", description = "XSRF-TOKEN 쿠키로 CSRF 토큰을 발급합니다.")
  @SecurityRequirements
  @GetMapping("/csrf-token")
  public ResponseEntity<Void> getCsrfToken(CsrfToken csrfToken) {
    csrfToken.getToken();
    return ResponseEntity.noContent().build();
  }

  @Operation(summary = "로그아웃")
  @SecurityRequirements
  @PostMapping("/sign-out")
  public ResponseEntity<Void> signOut(
      @CookieValue(name = RefreshTokenCookieFactory.COOKIE_NAME, required = false)
      String refreshToken) {
    authService.signOut(refreshToken);
    return ResponseEntity.noContent()
        .header(HttpHeaders.SET_COOKIE, refreshTokenCookieFactory.delete().toString())
        .build();
  }

  private ResponseEntity<SignInResponse> toResponse(SignInResult result) {
    return ResponseEntity.ok()
        .header(HttpHeaders.SET_COOKIE,
            refreshTokenCookieFactory.create(result.refreshToken()).toString())
        .body(SignInResponse.from(result));
  }
}
