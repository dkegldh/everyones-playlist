package com.jin.everyonesplaylist.global.security.jwt;

import com.jin.everyonesplaylist.domain.user.entity.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Component;

@Component
public class JwtTokenProvider {

  private static final String CLAIM_TYPE = "type";
  private static final String CLAIM_ROLE = "role";
  private static final String CLAIM_SESSION_ID = "sid";
  private static final String TYPE_ACCESS = "access";
  private static final String TYPE_REFRESH = "refresh";

  private final SecretKey key;
  private final Duration accessTokenExpiration;
  private final Duration refreshTokenExpiration;

  public JwtTokenProvider(JwtProperties properties) {
    this.key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(properties.secret()));
    this.accessTokenExpiration = properties.accessTokenExpiration();
    this.refreshTokenExpiration = properties.refreshTokenExpiration();
  }

  public String createAccessToken(UUID userId, Role role, UUID sessionId) {
    Instant now = Instant.now();
    return Jwts.builder()
        .subject(userId.toString())
        .claim(CLAIM_TYPE, TYPE_ACCESS)
        .claim(CLAIM_ROLE, role.name())
        .claim(CLAIM_SESSION_ID, sessionId.toString())
        .issuedAt(Date.from(now))
        .expiration(Date.from(now.plus(accessTokenExpiration)))
        .signWith(key)
        .compact();
  }

  public String createRefreshToken(UUID userId) {
    Instant now = Instant.now();
    return Jwts.builder()
        .id(UUID.randomUUID().toString())
        .subject(userId.toString())
        .claim(CLAIM_TYPE, TYPE_REFRESH)
        .issuedAt(Date.from(now))
        .expiration(Date.from(now.plus(refreshTokenExpiration)))
        .signWith(key)
        .compact();
  }

  public Claims parseAccessToken(String token) {
    return parse(token, TYPE_ACCESS);
  }

  public Claims parseRefreshToken(String token) {
    return parse(token, TYPE_REFRESH);
  }

  public UUID getUserId(Claims claims) {
    return UUID.fromString(claims.getSubject());
  }

  public Role getRole(Claims claims) {
    return Role.valueOf(claims.get(CLAIM_ROLE, String.class));
  }

  public UUID getSessionId(Claims claims) {
    String sessionId = claims.get(CLAIM_SESSION_ID, String.class);
    if(sessionId == null) {
      throw new MalformedJwtException("세션 ID가 없는 토큰입니다.");
    }
    return UUID.fromString(sessionId);
  }

  private Claims parse(String token, String type) {
    return Jwts.parser()
        .verifyWith(key)
        .require(CLAIM_TYPE, type)
        .build()
        .parseSignedClaims(token)
        .getPayload();
  }
}
