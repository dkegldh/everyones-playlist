package com.jin.everyonesplaylist.domain.user.controller;

import com.jin.everyonesplaylist.domain.user.dto.request.UserCreateRequest;
import com.jin.everyonesplaylist.domain.user.dto.response.UserDto;
import com.jin.everyonesplaylist.domain.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/users")
public class UserController {

  private final UserService userService;

  @Operation(summary = "회원가입")
  @SecurityRequirements
  @PostMapping
  public ResponseEntity<UserDto> createUser(@Valid @RequestBody UserCreateRequest request) {
    UserDto userDto = userService.signUp(request);
    return ResponseEntity.status(HttpStatus.CREATED).body(userDto);
  }
}
