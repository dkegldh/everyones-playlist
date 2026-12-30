package com.jin.everyonesplaylist.global.security.jwt;

import com.jin.everyonesplaylist.domain.auth.service.JwtRegistry;
import com.jin.everyonesplaylist.domain.user.entity.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

  private static final String TOKEN_PREFIX = "Bearer ";

  private final JwtTokenProvider jwtTokenProvider;
  private final JwtRegistry jwtRegistry;

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
      FilterChain filterChain) throws ServletException, IOException {
    String header = request.getHeader(HttpHeaders.AUTHORIZATION);
    if(header != null && header.startsWith(TOKEN_PREFIX)) {
      authenticate(header.substring(TOKEN_PREFIX.length()));
    }
    filterChain.doFilter(request, response);
  }

  private void authenticate(String token) {
    try {
      Claims claims = jwtTokenProvider.parseAccessToken(token);
      if(!jwtRegistry.isActive(jwtTokenProvider.getSessionId(claims))) {
        return;
      }
      UUID userId = jwtTokenProvider.getUserId(claims);
      Role role = jwtTokenProvider.getRole(claims);

      SecurityContext context = SecurityContextHolder.createEmptyContext();
      context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
          userId, null, List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
      SecurityContextHolder.setContext(context);
    } catch (JwtException | IllegalArgumentException e) {
      SecurityContextHolder.clearContext();
    }
  }
}
