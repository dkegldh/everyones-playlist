package com.jin.everyonesplaylist.global.security.jwt;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jin.everyonesplaylist.domain.auth.service.JwtRegistry;
import com.jin.everyonesplaylist.domain.user.entity.Role;
import com.jin.everyonesplaylist.global.config.SecurityConfig;
import com.jin.everyonesplaylist.global.security.CustomAccessDeniedHandler;
import com.jin.everyonesplaylist.global.security.CustomAuthenticationEntryPoint;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 실제 SecurityConfig에 등록된 JwtAuthenticationFilter를 실제 토큰으로 검증한다.
 */
@WebMvcTest(controllers = JwtAuthenticationFilterTest.TestController.class)
@EnableConfigurationProperties(JwtProperties.class)
@Import({SecurityConfig.class, JwtTokenProvider.class, CustomAuthenticationEntryPoint.class,
    CustomAccessDeniedHandler.class, JwtAuthenticationFilterTest.TestController.class})
class JwtAuthenticationFilterTest {

  private static final String PROTECTED_PATH = "/api/test/me";
  private static final String PUBLIC_PATH = "/api/auth/csrf-token"; // SecurityConfig의 permitAll 경로

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private JwtTokenProvider jwtTokenProvider;

  @Autowired
  private JwtProperties jwtProperties;

  @MockitoBean
  private JwtRegistry jwtRegistry;

  private final UUID userId = UUID.randomUUID();
  private final UUID sessionId = UUID.randomUUID();

  @RestController
  static class TestController {

    record Me(UUID userId, String authority) {}

    @GetMapping(PROTECTED_PATH)
    Me me(@AuthenticationPrincipal UUID userId, Authentication authentication) {
      return new Me(userId, authentication.getAuthorities().iterator().next().getAuthority());
    }

    @GetMapping(PUBLIC_PATH)
    String open() {
      return "ok";
    }
  }

  @BeforeEach
  void setUp() {
    // Mock 기본값은 false라서, 만료·위조 토큰 테스트가 세션 때문에 통과하지 않도록 활성 상태로 둔다
    given(jwtRegistry.isActive(any())).willReturn(true);
  }

  @Test
  @DisplayName("무효화된 세션의 토큰이면 401과 ApiErrorResponse를 응답한다")
  void inactiveSession() throws Exception {
    given(jwtRegistry.isActive(sessionId)).willReturn(false);

    expectUnauthorized("Bearer " + jwtTokenProvider.createAccessToken(userId, Role.USER, sessionId));
  }

  @Test
  @DisplayName("유효한 Access Token이면 사용자 ID와 권한으로 인증된다")
  void validToken() throws Exception {
    request(PROTECTED_PATH, "Bearer " + jwtTokenProvider.createAccessToken(userId, Role.ADMIN, sessionId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.userId").value(userId.toString()))
        .andExpect(jsonPath("$.authority").value("ROLE_ADMIN"));
  }

  @Test
  @DisplayName("만료된 토큰이면 401과 ApiErrorResponse를 응답한다")
  void expiredToken() throws Exception {
    expectUnauthorized("Bearer " + expiredToken(jwtProperties.secret()));
  }

  @Test
  @DisplayName("다른 키로 서명한 토큰이면 401과 ApiErrorResponse를 응답한다")
  void forgedToken() throws Exception {
    String otherSecret = Base64.getEncoder().encodeToString(
        "another-secret-key-for-forged-token-01".getBytes(StandardCharsets.UTF_8));

    expectUnauthorized("Bearer " + createToken(otherSecret, Duration.ofMinutes(30)));
  }

  @Test
  @DisplayName("Refresh Token으로는 API에 접근할 수 없다")
  void refreshToken() throws Exception {
    expectUnauthorized("Bearer " + jwtTokenProvider.createRefreshToken(userId));
  }

  @ParameterizedTest
  @ValueSource(strings = {"Bearer ", "Bearer not-a-jwt", "Basic dXNlcjpwYXNz"})
  @DisplayName("Authorization 헤더 형식이 잘못되면 401을 응답한다")
  void malformedHeader(String header) throws Exception {
    expectUnauthorized(header);
  }

  @Test
  @DisplayName("만료된 토큰을 보내도 공개 API는 호출할 수 있다")
  void expiredToken_onPublicApi() throws Exception {
    request(PUBLIC_PATH, "Bearer " + expiredToken(jwtProperties.secret()))
        .andExpect(status().isOk());
  }

  private void expectUnauthorized(String header) throws Exception {
    request(PROTECTED_PATH, header)
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.details.code").value("COMMON-002"));
  }

  private ResultActions request(String path, String header) throws Exception {
    return mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, header));
  }

  private String expiredToken(String secret) {
    return createToken(secret, Duration.ofMinutes(-1));
  }

  private String createToken(String secret, Duration expiration) {
    return new JwtTokenProvider(new JwtProperties(secret, expiration, Duration.ofDays(7), false))
        .createAccessToken(userId, Role.USER, sessionId);
  }
}
