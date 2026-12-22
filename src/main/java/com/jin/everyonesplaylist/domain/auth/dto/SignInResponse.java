package com.jin.everyonesplaylist.domain.auth.dto;

import com.jin.everyonesplaylist.domain.user.dto.response.UserDto;

public record SignInResponse(UserDto userDto, String accessToken) {

  public static SignInResponse from(SignInResult result) {
    return new SignInResponse(result.userDto(), result.accessToken());
  }
}
