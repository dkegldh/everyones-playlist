package com.jin.everyonesplaylist.global.error;

import java.util.Arrays;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

@Getter
@RequiredArgsConstructor
public enum CommonErrorCode implements ErrorCode {

  INVALID_INPUT(HttpStatus.BAD_REQUEST, "COMMON-001", "입력값이 유효하지 않습니다."),
  UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "COMMON-002", "인증이 필요합니다."),
  FORBIDDEN(HttpStatus.FORBIDDEN, "COMMON-003", "접근 권한이 없습니다."),
  NOT_FOUND(HttpStatus.NOT_FOUND, "COMMON-004", "요청한 리소스를 찾을 수 없습니다."),
  INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "COMMON-005", "서버 내부 오류가 발생했습니다."),
  METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "COMMON-006", "지원하지 않는 HTTP 메서드입니다."),
  UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "COMMON-007", "지원하지 않는 Content-Type입니다.");

  private final HttpStatus status;
  private final String code;
  private final String message;

  // HTTP 상태 코드에 해당하는 공통 에러 코드 (없으면 4xx는 INVALID_INPUT, 그 외에는 INTERNAL_SERVER_ERROR)
  public static CommonErrorCode from(HttpStatusCode status) {
    return Arrays.stream(values())
        .filter(errorCode -> errorCode.status.value() == status.value())
        .findFirst()
        .orElse(status.is4xxClientError() ?  INVALID_INPUT : INTERNAL_SERVER_ERROR);
  }
}
