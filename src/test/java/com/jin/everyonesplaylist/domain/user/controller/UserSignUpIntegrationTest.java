package com.jin.everyonesplaylist.domain.user.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jin.everyonesplaylist.TestcontainersConfiguration;
import com.jin.everyonesplaylist.domain.user.entity.User;
import com.jin.everyonesplaylist.domain.user.repository.UserRepository;
import jakarta.servlet.http.Cookie;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * 회원가입 API를 실제 SecurityConfig, Flyway 마이그레이션, PostgreSQL로 검증한다.
 * <p>
 * 인증 없이 호출 가능한지(permitAll), CSRF를 통과하는지, users.name 컬럼(V2)과
 * email 유니크 제약이 실제 DB에서 동작하는지까지 함께 확인하기 위해 통합 테스트로 작성한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class UserSignUpIntegrationTest {

  private static final String CSRF_COOKIE = "XSRF-TOKEN";
  private static final String CSRF_HEADER = "X-XSRF-TOKEN";

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private UserRepository userRepository;

  @Autowired
  private PasswordEncoder passwordEncoder;

  @AfterEach
  void tearDown() {
    userRepository.deleteAll();
  }

  @Test
  @DisplayName("로그인하지 않은 사용자가 가입하면 201과 UserDto를 응답하고, 비밀번호는 암호화해 저장한다")
  void signUp_success() throws Exception {
    signUp("홍길동", "hong@example.com", "password1!")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").isString())
        .andExpect(jsonPath("$.createdAt").isString())
        .andExpect(jsonPath("$.email").value("hong@example.com"))
        .andExpect(jsonPath("$.name").value("홍길동"))
        .andExpect(jsonPath("$.role").value("USER"))
        .andExpect(jsonPath("$.locked").value(false))
        .andExpect(jsonPath("$.password").doesNotExist());

    User saved = userRepository.findAll().get(0);
    assertThat(saved.getPassword()).isNotEqualTo("password1!");
    assertThat(passwordEncoder.matches("password1!", saved.getPassword())).isTrue();
  }

  @Test
  @DisplayName("이미 가입된 이메일로 가입하면 409, USER-002로 응답하고 사용자를 추가로 저장하지 않는다")
  void signUp_duplicateEmail() throws Exception {
    userRepository.save(User.createUser("기존회원", "hong@example.com", "encoded"));

    signUp("홍길동", "hong@example.com", "password1!")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.details.code").value("USER-002"))
        .andExpect(jsonPath("$.message").value("이미 존재하는 이메일입니다."));

    assertThat(userRepository.count()).isEqualTo(1);
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidRequests")
  @DisplayName("입력값이 유효하지 않으면 400, COMMON-001과 잘못된 필드명으로 응답하고 저장하지 않는다")
  void signUp_invalidInput(String description, String name, String email, String password,
      String invalidField) throws Exception {
    signUp(name, email, password)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details.code").value("COMMON-001"))
        .andExpect(jsonPath("$.message").value(startsWith(invalidField + ":")));

    assertThat(userRepository.count()).isZero();
  }

  static Stream<Arguments> invalidRequests() {
    return Stream.of(
        Arguments.of("이름이 공백", " ", "hong@example.com", "password1!", "name"),
        Arguments.of("이메일 형식이 아님", "홍길동", "not-an-email", "password1!", "email"),
        Arguments.of("비밀번호가 6자 미만", "홍길동", "hong@example.com", "12345", "password"),
        Arguments.of("비밀번호가 20자 초과", "홍길동", "hong@example.com", "a".repeat(21), "password")
    );
  }

  private ResultActions signUp(String name, String email, String password) throws Exception {
    String token = mockMvc.perform(get("/api/auth/csrf-token"))
        .andReturn().getResponse().getCookie(CSRF_COOKIE).getValue();

    String body = """
        {"name": "%s", "email": "%s", "password": "%s"}
        """.formatted(name, email, password);

    return mockMvc.perform(post("/api/users")
        .cookie(new Cookie(CSRF_COOKIE, token))
        .header(CSRF_HEADER, token)
        .contentType(MediaType.APPLICATION_JSON)
        .content(body));
  }
}
