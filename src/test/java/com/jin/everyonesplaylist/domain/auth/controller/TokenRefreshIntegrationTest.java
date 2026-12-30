package com.jin.everyonesplaylist.domain.auth.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jin.everyonesplaylist.TestcontainersConfiguration;
import com.jin.everyonesplaylist.domain.auth.dto.SignInResult;
import com.jin.everyonesplaylist.domain.auth.service.AuthService;
import com.jin.everyonesplaylist.domain.auth.service.JwtRegistry;
import com.jin.everyonesplaylist.domain.user.entity.Role;
import com.jin.everyonesplaylist.domain.user.entity.User;
import com.jin.everyonesplaylist.domain.user.repository.UserRepository;
import com.jin.everyonesplaylist.global.security.jwt.JwtTokenProvider;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.ObjectMapper;

/**
 * 토큰 재발급 API를 실제 SecurityConfig, JwtRegistry, PostgreSQL로 검증한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class TokenRefreshIntegrationTest {

  private static final String CSRF_COOKIE = "XSRF-TOKEN";
  private static final String CSRF_HEADER = "X-XSRF-TOKEN";
  private static final String REFRESH_COOKIE = "REFRESH_TOKEN";
  private static final String EMAIL = "hong@example.com";
  private static final String PASSWORD = "password1!";

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private AuthService authService;

  @Autowired
  private JwtRegistry jwtRegistry;

  @Autowired
  private JwtTokenProvider jwtTokenProvider;

  @Autowired
  private UserRepository userRepository;

  @Autowired
  private PasswordEncoder passwordEncoder;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @Autowired
  private ObjectMapper objectMapper;

  private User user;

  @BeforeEach
  void setUp() {
    user = userRepository.save(
        User.createUser("홍길동", EMAIL, passwordEncoder.encode(PASSWORD)));
  }

  @AfterEach
  void tearDown() {
    userRepository.deleteAll();
  }

  @Test
  @DisplayName("재발급하면 같은 세션의 새 Access Token과 새 Refresh Token을 응답한다")
  void refresh_success() throws Exception {
    SignInResult signIn = signIn();

    MockHttpServletResponse response = refresh(signIn.refreshToken())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.userDto.email").value(EMAIL))
        .andExpect(cookie().httpOnly(REFRESH_COOKIE, true))
        .andReturn().getResponse();

    Claims before = jwtTokenProvider.parseAccessToken(signIn.accessToken());
    Claims after = parseAccessToken(response);
    assertThat(jwtTokenProvider.getUserId(after)).isEqualTo(user.getId());
    assertThat(jwtTokenProvider.getSessionId(after))
        .isEqualTo(jwtTokenProvider.getSessionId(before));

    String newRefreshToken = response.getCookie(REFRESH_COOKIE).getValue();
    assertThat(newRefreshToken).isNotEqualTo(signIn.refreshToken());
    refresh(newRefreshToken).andExpect(status().isOk());
  }

  @Test
  @DisplayName("바뀐 권한이 새 Access Token에 반영된다")
  void refresh_reflectsChangedRole() throws Exception {
    SignInResult signIn = signIn();
    user.changeRole(Role.ADMIN);
    userRepository.save(user);

    MockHttpServletResponse response = refresh(signIn.refreshToken()).andReturn().getResponse();

    assertThat(jwtTokenProvider.getRole(parseAccessToken(response))).isEqualTo(Role.ADMIN);
  }

  @Test
  @DisplayName("이미 교체된 Refresh Token은 다시 사용할 수 없다")
  void refresh_rotatedToken() throws Exception {
    SignInResult signIn = signIn();
    refresh(signIn.refreshToken()).andExpect(status().isOk());

    expectInvalidRefreshToken(refresh(signIn.refreshToken()));
  }

  @Test
  @DisplayName("Refresh Token 쿠키가 없거나 토큰이 올바르지 않으면 401, AUTH-002로 응답한다")
  void refresh_invalidToken() throws Exception {
    SignInResult signIn = signIn();

    expectInvalidRefreshToken(refresh(null));
    expectInvalidRefreshToken(refresh("not-a-jwt"));
    expectInvalidRefreshToken(refresh(signIn.accessToken()));
    // 서명은 유효하지만 세션으로 등록되지 않은 토큰
    expectInvalidRefreshToken(refresh(jwtTokenProvider.createRefreshToken(user.getId())));
  }

  @Test
  @DisplayName("무효화된 세션의 Refresh Token이면 401, AUTH-002로 응답한다")
  void refresh_invalidatedSession() throws Exception {
    SignInResult signIn = signIn();
    jwtRegistry.invalidateAll(user.getId());

    expectInvalidRefreshToken(refresh(signIn.refreshToken()));
  }

  @Test
  @DisplayName("만료된 세션의 Refresh Token이면 401, AUTH-002로 응답한다")
  void refresh_expiredSession() throws Exception {
    SignInResult signIn = signIn();
    jdbcTemplate.update("UPDATE jwt_sessions SET expires_at = now() - interval '1 minute'");

    expectInvalidRefreshToken(refresh(signIn.refreshToken()));
  }

  private SignInResult signIn() {
    return authService.signIn(EMAIL, PASSWORD);
  }

  private void expectInvalidRefreshToken(ResultActions result) throws Exception {
    result
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.details.code").value("AUTH-002"))
        .andExpect(cookie().doesNotExist(REFRESH_COOKIE));
  }

  private Claims parseAccessToken(MockHttpServletResponse response) throws Exception {
    return jwtTokenProvider.parseAccessToken(
        objectMapper.readTree(response.getContentAsString()).get("accessToken").asString());
  }

  private ResultActions refresh(String refreshToken) throws Exception {
    String csrfToken = mockMvc.perform(get("/api/auth/csrf-token"))
        .andReturn().getResponse().getCookie(CSRF_COOKIE).getValue();

    MockHttpServletRequestBuilder request = post("/api/auth/refresh")
        .cookie(new Cookie(CSRF_COOKIE, csrfToken))
        .header(CSRF_HEADER, csrfToken);
    if(refreshToken != null) {
      request.cookie(new Cookie(REFRESH_COOKIE, refreshToken));
    }
    return mockMvc.perform(request);
  }
}
