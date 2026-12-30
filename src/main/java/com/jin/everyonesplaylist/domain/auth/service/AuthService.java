package com.jin.everyonesplaylist.domain.auth.service;

import com.jin.everyonesplaylist.domain.auth.dto.SignInResult;
import com.jin.everyonesplaylist.domain.auth.exception.AuthErrorCode;
import com.jin.everyonesplaylist.domain.auth.exception.AuthException;
import com.jin.everyonesplaylist.domain.user.dto.response.UserDto;
import com.jin.everyonesplaylist.global.security.CustomUserDetails;
import com.jin.everyonesplaylist.global.security.jwt.JwtTokenProvider;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthService {

  private final AuthenticationManager authenticationManager;
  private final JwtTokenProvider jwtTokenProvider;
  private final JwtRegistry jwtRegistry;

  public SignInResult signIn(String email, String password) {
    UserDto user = authenticate(email, password);
    String refreshToken = jwtTokenProvider.createRefreshToken(user.id());
    UUID sessionId = jwtRegistry.register(user.id(), refreshToken);
    String accessToken = jwtTokenProvider.createAccessToken(user.id(), user.role(), sessionId);
    return new SignInResult(user, accessToken, refreshToken);
  }

  private UserDto authenticate(String email, String password) {
    try {
      Authentication authentication = authenticationManager.authenticate(
          UsernamePasswordAuthenticationToken.unauthenticated(email, password));
      return ((CustomUserDetails) authentication.getPrincipal()).userDto();
    } catch (BadCredentialsException | LockedException e) {
      throw new AuthException(AuthErrorCode.INVALID_CREDENTIALS);
    }
  }
}
