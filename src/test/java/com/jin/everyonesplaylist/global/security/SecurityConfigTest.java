package com.jin.everyonesplaylist.global.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jin.everyonesplaylist.domain.auth.controller.AuthController;
import com.jin.everyonesplaylist.domain.auth.service.AuthService;
import com.jin.everyonesplaylist.domain.auth.service.JwtRegistry;
import com.jin.everyonesplaylist.domain.auth.support.RefreshTokenCookieFactory;
import com.jin.everyonesplaylist.global.config.SecurityConfig;
import com.jin.everyonesplaylist.global.security.jwt.JwtProperties;
import com.jin.everyonesplaylist.global.security.jwt.JwtTokenProvider;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 실제 SecurityConfig로 CSRF, 401/403 응답, 세션 정책을 검증한다.
 * <p>
 * CSRF 토큰은 SecurityMockMvcRequestPostProcessors.csrf() 대신 실제 쿠키와 헤더로 보낸다.
 * csrf()는 필터의 토큰 저장소를 테스트용으로 교체하고, 그 영향이 같은 컨텍스트의 다른 테스트까지 남는다.
 */
@WebMvcTest(controllers = AuthController.class)
@EnableConfigurationProperties(JwtProperties.class)
@Import({SecurityConfig.class, JwtTokenProvider.class, CustomAuthenticationEntryPoint.class,
    CustomAccessDeniedHandler.class, SecurityConfigTest.TestController.class})
class SecurityConfigTest {

  private static final String CSRF_COOKIE = "XSRF-TOKEN";
  private static final String CSRF_HEADER = "X-XSRF-TOKEN";

  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private AuthService authService;

  @MockitoBean
  private JwtRegistry jwtRegistry;

  @MockitoBean
  private RefreshTokenCookieFactory refreshTokenCookieFactory;

  @RestController
  static class TestController {

    @GetMapping("/api/test")
    String get() {
      return "ok";
    }

    @PostMapping("/api/test")
    String post() {
      return "ok";
    }
  }

  @Test
  @DisplayName("CSRF 토큰 발급 API는 프론트가 읽을 수 있는 XSRF-TOKEN 쿠키를 내려준다")
  void csrfToken_issuesCookieReadableByJs() throws Exception {
    mockMvc.perform(get("/api/auth/csrf-token"))
        .andExpect(status().isNoContent())
        .andExpect(cookie().exists(CSRF_COOKIE))
        .andExpect(cookie().httpOnly(CSRF_COOKIE, false));
  }

  @Test
  @DisplayName("쿠키 값을 그대로 헤더에 담아 보내면 CSRF 검증을 통과한다")
  void post_withRawCookieValueInHeader_passes() throws Exception {
    MvcResult result = mockMvc.perform(get("/api/auth/csrf-token")).andReturn();
    String token = result.getResponse().getCookie(CSRF_COOKIE).getValue();

    mockMvc.perform(post("/api/test").with(user("tester"))
            .cookie(new Cookie(CSRF_COOKIE, token))
            .header(CSRF_HEADER, token))
        .andExpect(status().isOk());
  }

  @Test
  @DisplayName("CSRF 토큰 없이 POST 하면 403과 ApiErrorResponse를 응답한다")
  void post_withoutCsrfToken_returns403() throws Exception {
    mockMvc.perform(post("/api/test").with(user("tester")))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.exceptionName").isString())
        .andExpect(jsonPath("$.details.code").value("COMMON-003"));
  }

  @Test
  @DisplayName("인증 없이 보호된 API에 접근하면 401과 ApiErrorResponse를 응답한다")
  void unauthenticated_returns401() throws Exception {
    mockMvc.perform(get("/api/test"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.exceptionName").isString())
        .andExpect(jsonPath("$.details.code").value("COMMON-002"));
  }

  @Test
  @DisplayName("인증 실패 시에도 세션을 만들지 않는다")
  void unauthenticated_doesNotCreateSession() throws Exception {
    MvcResult result = mockMvc.perform(get("/api/test"))
        .andExpect(status().isUnauthorized())
        .andReturn();

    assertThat(result.getRequest().getSession(false)).isNull();
  }
}
