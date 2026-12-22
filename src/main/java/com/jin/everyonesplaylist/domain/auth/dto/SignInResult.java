package com.jin.everyonesplaylist.domain.auth.dto;

import com.jin.everyonesplaylist.domain.user.dto.response.UserDto;

public record SignInResult(UserDto userDto, String accessToken, String refreshToken) {}
