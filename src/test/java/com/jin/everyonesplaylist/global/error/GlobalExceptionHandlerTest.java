package com.jin.everyonesplaylist.global.error;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

class GlobalExceptionHandlerTest {

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.standaloneSetup(new TestController())
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();
  }

  @Test
  @DisplayName("존재하지 않는 경로는 404, COMMON-004로 응답한다")
  void notFound() throws Exception {
    mockMvc.perform(get("/not-exists"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.exceptionName").isString())
        .andExpect(jsonPath("$.message").value("요청한 리소스를 찾을 수 없습니다."))
        .andExpect(jsonPath("$.details.code").value("COMMON-004"));
  }

  @Test
  @DisplayName("지원하지 않는 HTTP 메서드는 405, COMMON-006과 Allow 헤더로 응답한다")
  void methodNotAllowed() throws Exception {
    mockMvc.perform(get("/test/body"))
        .andExpect(status().isMethodNotAllowed())
        .andExpect(header().string("Allow", "POST"))
        .andExpect(jsonPath("$.details.code").value("COMMON-006"));
  }

  @Test
  @DisplayName("지원하지 않는 Content-Type은 415, COMMON-007로 응답한다")
  void unsupportedMediaType() throws Exception {
    mockMvc.perform(post("/test/body").contentType(MediaType.TEXT_PLAIN).content("hello"))
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(jsonPath("$.details.code").value("COMMON-007"));
  }

  @Test
  @DisplayName("JSON 형식이 잘못된 요청 본문은 400, COMMON-001로 응답한다")
  void malformedJson() throws Exception {
    mockMvc.perform(post("/test/body").contentType(MediaType.APPLICATION_JSON).content("{invalid"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details.code").value("COMMON-001"));
  }

  @Test
  @DisplayName("필수 쿼리 파라미터가 없으면 400, COMMON-001로 응답한다")
  void missingParameter() throws Exception {
    mockMvc.perform(get("/test/param"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details.code").value("COMMON-001"));
  }

  @Test
  @DisplayName("파라미터 타입이 맞지 않으면 400, COMMON-001과 파라미터 이름으로 응답한다")
  void typeMismatch() throws Exception {
    mockMvc.perform(get("/test/users/not-a-uuid"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.details.code").value("COMMON-001"))
        .andExpect(jsonPath("$.message").value("userId: 올바른 형식이 아닙니다."));
  }

  @Test
  @DisplayName("CustomException은 에러 코드의 상태로 응답하고, details에 code와 추가 정보를 함께 담는다")
  void customException() throws Exception {
    mockMvc.perform(get("/test/custom"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.exceptionName").value("CustomException"))
        .andExpect(jsonPath("$.message").value("요청한 리소스를 찾을 수 없습니다."))
        .andExpect(jsonPath("$.details.code").value("COMMON-004"))
        .andExpect(jsonPath("$.details.userId").value("abc"));
  }

  @Test
  @DisplayName("예상하지 못한 예외는 500, COMMON-005로 응답한다")
  void unexpectedException() throws Exception {
    mockMvc.perform(get("/test/error"))
        .andExpect(status().isInternalServerError())
        .andExpect(jsonPath("$.details.code").value("COMMON-005"));
  }

  @RestController
  static class TestController {

    @PostMapping("/test/body")
    String body(@RequestBody Request request) {
      return "ok";
    }

    @GetMapping("/test/custom")
    String custom() {
      throw new CustomException(CommonErrorCode.NOT_FOUND, Map.of("userId", "abc", "code", "덮어쓰기 시도"));
    }

    @GetMapping("/test/param")
    String param(@RequestParam int page) {
      return "ok";
    }

    @GetMapping("/test/users/{userId}")
    String user(@PathVariable UUID userId) {
      return "ok";
    }

    @GetMapping("/test/error")
    String error() {
      throw new IllegalStateException("unexpected");
    }

    record Request(String name) {
    }
  }
}
