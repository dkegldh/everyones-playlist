package com.jin.everyonesplaylist.domain.auth.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jin.everyonesplaylist.TestcontainersConfiguration;
import com.jin.everyonesplaylist.domain.auth.service.JwtRegistry;
import com.jin.everyonesplaylist.domain.user.entity.User;
import com.jin.everyonesplaylist.domain.user.repository.UserRepository;
import com.jin.everyonesplaylist.global.security.jwt.JwtProperties;
import com.jin.everyonesplaylist.global.security.jwt.JwtTokenProvider;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.ObjectMapper;

/**
 * 로그인 API를 실제 SecurityConfig, UserDetailsService, PostgreSQL로 검증한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SignInIntegrationTest {

  private static final String CSRF_COOKIE = "XSRF-TOKEN";
  private static final String CSRF_HEADER = "X-XSRF-TOKEN";
  private static final String REFRESH_COOKIE = "REFRESH_TOKEN";
  private static final String EMAIL = "hong@example.com";
  private static final String PASSWORD = "password1!";

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private UserRepository userRepository;

  @Autowired
  private PasswordEncoder passwordEncoder;

  @Autowired
  private JwtTokenProvider jwtTokenProvider;

  @Autowired
  private JwtProperties jwtProperties;

  @Autowired
  private JwtRegistry jwtRegistry;

  @Autowired
  private ObjectMapper objectMapper;

  @AfterEach
  void tearDown() {
    userRepository.deleteAll();
  }

  @Test
  @DisplayName("로그인하면 바디로 UserDto와 Access Token을, HttpOnly 쿠키로 Refresh Token을 응답한다")
  void signIn_success() throws Exception {
    User user = saveUser(false);

    MockHttpServletResponse response = signIn(EMAIL, PASSWORD)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.userDto.id").value(user.getId().toString()))
        .andExpect(jsonPath("$.userDto.email").value(EMAIL))
        .andExpect(jsonPath("$.userDto.password").doesNotExist())
        .andExpect(jsonPath("$.refreshToken").doesNotExist())
        .andExpect(cookie().httpOnly(REFRESH_COOKIE, true))
        .andExpect(cookie().secure(REFRESH_COOKIE, true))
        .andExpect(cookie().path(REFRESH_COOKIE, "/api/auth"))
        .andExpect(cookie().maxAge(REFRESH_COOKIE,
            (int) jwtProperties.refreshTokenExpiration().toSeconds()))
        .andReturn().getResponse();

    String accessToken = accessToken(response);
    String refreshToken = response.getCookie(REFRESH_COOKIE).getValue();

    assertThat(jwtTokenProvider.getUserId(jwtTokenProvider.parseAccessToken(accessToken)))
        .isEqualTo(user.getId());
    assertThat(jwtTokenProvider.getUserId(jwtTokenProvider.parseRefreshToken(refreshToken)))
        .isEqualTo(user.getId());
  }

  @Test
  @DisplayName("다시 로그인하면 기존 세션은 무효화되고 새 세션만 유효하다")
  void signIn_invalidatesPreviousSession() throws Exception {
    saveUser(false);

    UUID firstSessionId = sessionId(signIn(EMAIL, PASSWORD).andReturn().getResponse());
    assertThat(jwtRegistry.isActive(firstSessionId)).isTrue();

    UUID secondSessionId = sessionId(signIn(EMAIL, PASSWORD).andReturn().getResponse());
    assertThat(jwtRegistry.isActive(firstSessionId)).isFalse();
    assertThat(jwtRegistry.isActive(secondSessionId)).isTrue();
  }

  @Test
  @DisplayName("로그인에 실패하면 기존 세션을 유지한다")
  void signIn_failureKeepsSession() throws Exception {
    saveUser(false);
    UUID sessionId = sessionId(signIn(EMAIL, PASSWORD).andReturn().getResponse());

    expectInvalidCredentials(signIn(EMAIL, "wrong-password"));

    assertThat(jwtRegistry.isActive(sessionId)).isTrue();
  }

  @Test
  @DisplayName("비밀번호가 틀리면 401, AUTH-001로 응답한다")
  void signIn_wrongPassword() throws Exception {
    saveUser(false);

    expectInvalidCredentials(signIn(EMAIL, "wrong-password"));
  }

  @Test
  @DisplayName("가입되지 않은 이메일이면 비밀번호 오류와 똑같이 응답한다")
  void signIn_unknownEmail() throws Exception {
    expectInvalidCredentials(signIn("unknown@example.com", PASSWORD));
  }

  @Test
  @DisplayName("잠긴 계정이면 비밀번호가 맞아도 비밀번호 오류와 똑같이 응답한다")
  void signIn_lockedUser() throws Exception {
    saveUser(true);

    expectInvalidCredentials(signIn(EMAIL, PASSWORD));
  }

  @Test
  @DisplayName("form 형식이 아닌 요청은 415로 응답한다")
  void signIn_unsupportedMediaType() throws Exception {
    String token = issueCsrfToken();

    mockMvc.perform(post("/api/auth/sign-in")
            .cookie(new Cookie(CSRF_COOKIE, token))
            .header(CSRF_HEADER, token)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{}"))
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(jsonPath("$.details.code").value("COMMON-007"));
  }

  private void expectInvalidCredentials(ResultActions result) throws Exception {
    result
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.details.code").value("AUTH-001"))
        .andExpect(jsonPath("$.message").value("이메일 또는 비밀번호가 올바르지 않습니다."))
        .andExpect(cookie().doesNotExist(REFRESH_COOKIE));
  }

  private String accessToken(MockHttpServletResponse response) throws Exception {
    return objectMapper.readTree(response.getContentAsString()).get("accessToken").asString();
  }

  private UUID sessionId(MockHttpServletResponse response) throws Exception {
    return jwtTokenProvider.getSessionId(jwtTokenProvider.parseAccessToken(accessToken(response)));
  }

  private User saveUser(boolean locked) {
    User user = User.createUser("홍길동", EMAIL, passwordEncoder.encode(PASSWORD));
    if(locked) {
      user.lock();
    }
    return userRepository.save(user);
  }

  private ResultActions signIn(String email, String password) throws Exception {
    String token = issueCsrfToken();

    return mockMvc.perform(post("/api/auth/sign-in")
        .cookie(new Cookie(CSRF_COOKIE, token))
        .header(CSRF_HEADER, token)
        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
        .param("username", email)
        .param("password", password));
  }

  private String issueCsrfToken() throws Exception {
    return mockMvc.perform(get("/api/auth/csrf-token"))
        .andReturn().getResponse().getCookie(CSRF_COOKIE).getValue();
  }
}
