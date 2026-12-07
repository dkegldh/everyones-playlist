package com.jin.everyonesplaylist.global.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

  private static final String[] STATIC_RESOURCES = {
      "/", "/index.html", "/favicon.svg", "/assets/**"
  };

  private static final String[] SWAGGER = {
      "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**"
  };

  @Bean
  public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
    http
        .authorizeHttpRequests(auth -> auth
            .requestMatchers(STATIC_RESOURCES).permitAll()
            .requestMatchers(SWAGGER).permitAll()
            .requestMatchers("/error").permitAll()
            .anyRequest().authenticated()
        );
    return http.build();
  }
}
