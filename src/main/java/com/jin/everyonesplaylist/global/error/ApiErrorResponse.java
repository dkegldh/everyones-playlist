package com.jin.everyonesplaylist.global.error;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record ApiErrorResponse(
    String exceptionName,
    String message,
    Map<String, Object> details
) {

  private static final String CODE_KEY = "code";

  public static ApiErrorResponse of(Exception e, ErrorCode errorCode) {
    return of(e, errorCode, errorCode.getMessage(), Collections.emptyMap());
  }

  public static ApiErrorResponse of(Exception e, ErrorCode errorCode, String message) {
    return of(e, errorCode, message, Collections.emptyMap());
  }

  public static ApiErrorResponse of(Exception e, ErrorCode errorCode, String message,
      Map<String, Object> extraDetails) {
    Map<String, Object> details = new LinkedHashMap<>();
    details.put(CODE_KEY, errorCode.getCode());
    if(extraDetails != null) {
      extraDetails.forEach(details::putIfAbsent); // code는 덮어쓰지 않음
    }
    return new ApiErrorResponse(e.getClass().getSimpleName(), message, details);
  }
}
