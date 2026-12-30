package com.jin.everyonesplaylist.domain.auth.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jin.everyonesplaylist.TestcontainersConfiguration;
import com.jin.everyonesplaylist.domain.auth.dto.SignInResult;
import com.jin.everyonesplaylist.domain.auth.service.AuthService;
import com.jin.everyonesplaylist.domain.user.entity.User;
import com.jin.everyonesplaylist.domain.user.repository.UserRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 로그아웃 API를 실제 SecurityConfig, JwtRegistry, PostgreSQL로 검증한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, SignOutIntegrationTest.TestController.class})
class SignOutIntegrationTest {

  private static final String CSRF_COOKIE = "XSRF-TOKEN";
  private static final String CSRF_HEADER = "X-XSRF-TOKEN";
  private static final String REFRESH_COOKIE = "REFRESH_TOKEN";
  private static final String PROTECTED_PATH = "/api/test/sign-out";
  private static final String EMAIL = "hong@example.com";
  private static final String PASSWORD = "password1!";

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private AuthService authService;

  @Autowired
  private UserRepository userRepository;

  @Autowired
  private PasswordEncoder passwordEncoder;

  @RestController
  static class TestController {

    @GetMapping(PROTECTED_PATH)
    String get() {
      return "ok";
    }
  }

  @BeforeEach
  void setUp() {
    userRepository.save(User.createUser("홍길동", EMAIL, passwordEncoder.encode(PASSWORD)));
  }

  @AfterEach
  void tearDown() {
    userRepository.deleteAll();
  }

  @Test
  @DisplayName("로그아웃하면 204와 함께 Refresh Token 쿠키를 삭제한다")
  void signOut_deletesCookie() throws Exception {
    SignInResult signIn = authService.signIn(EMAIL, PASSWORD);

    postAuth("/sign-out", signIn.refreshToken())
        .andExpect(status().isNoContent())
        .andExpect(cookie().value(REFRESH_COOKIE, ""))
        .andExpect(cookie().maxAge(REFRESH_COOKIE, 0))
        .andExpect(cookie().path(REFRESH_COOKIE, "/api/auth"));
  }

  @Test
  @DisplayName("로그아웃하면 기존 Access Token과 Refresh Token을 모두 사용할 수 없다")
  void signOut_invalidatesTokens() throws Exception {
    SignInResult signIn = authService.signIn(EMAIL, PASSWORD);
    getProtected(signIn.accessToken()).andExpect(status().isOk());

    postAuth("/sign-out", signIn.refreshToken()).andExpect(status().isNoContent());

    getProtected(signIn.accessToken()).andExpect(status().isUnauthorized());
    postAuth("/refresh", signIn.refreshToken()).andExpect(status().isUnauthorized());
  }

  @Test
  @DisplayName("이미 로그아웃했거나 쿠키가 없거나 토큰이 잘못돼도 204로 응답한다")
  void signOut_isIdempotent() throws Exception {
    SignInResult signIn = authService.signIn(EMAIL, PASSWORD);
    postAuth("/sign-out", signIn.refreshToken()).andExpect(status().isNoContent());

    postAuth("/sign-out", signIn.refreshToken()).andExpect(status().isNoContent());
    postAuth("/sign-out", null).andExpect(status().isNoContent());
    postAuth("/sign-out", "not-a-jwt").andExpect(status().isNoContent());
  }

  private ResultActions getProtected(String accessToken) throws Exception {
    return mockMvc.perform(get(PROTECTED_PATH)
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken));
  }

  private ResultActions postAuth(String path, String refreshToken) throws Exception {
    String csrfToken = mockMvc.perform(get("/api/auth/csrf-token"))
        .andReturn().getResponse().getCookie(CSRF_COOKIE).getValue();

    MockHttpServletRequestBuilder request = post("/api/auth" + path)
        .cookie(new Cookie(CSRF_COOKIE, csrfToken))
        .header(CSRF_HEADER, csrfToken);
    if(refreshToken != null) {
      request.cookie(new Cookie(REFRESH_COOKIE, refreshToken));
    }
    return mockMvc.perform(request);
  }
}
