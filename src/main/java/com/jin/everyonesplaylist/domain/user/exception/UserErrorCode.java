package com.jin.everyonesplaylist.domain.user.exception;

import com.jin.everyonesplaylist.global.error.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum UserErrorCode implements ErrorCode {

  USER_NOT_FOUND(HttpStatus.NOT_FOUND, "USER-001", "사용자를 찾을 수 없습니다."),
  EMAIL_ALREADY_EXISTS(HttpStatus.CONFLICT, "USER-002", "이미 존재하는 이메일입니다.");

  private final HttpStatus status;
  private final String code;
  private final String message;
}
