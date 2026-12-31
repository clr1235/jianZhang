package com.jianzhang.auth;

import com.jianzhang.api.ApiError;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
class SecurityConfig {
  static final String USER_ID = "userId";
  static final String VERSION = "authVersion";

  @Bean
  PasswordEncoder passwords() {
    return Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8();
  }

  @Bean
  @ConditionalOnWebApplication
  SecurityFilterChain security(HttpSecurity http, IdentityMapper users, JsonMapper json)
      throws Exception {
    return http.logout(config -> config.disable())
        .requestCache(config -> config.disable())
        .authorizeHttpRequests(
            rules ->
                rules
                    .requestMatchers("/", "/index.html", "/assets/**")
                    .permitAll()
                    .requestMatchers(
                        "/api/auth/state",
                        "/api/auth/setup",
                        "/api/auth/login",
                        "/api/auth/activate")
                    .permitAll()
                    .requestMatchers("/api/settings/**")
                    .hasRole("ADMIN")
                    .anyRequest()
                    .authenticated())
        .exceptionHandling(
            errors ->
                errors
                    .authenticationEntryPoint(
                        (req, res, ex) -> error(json, res, 401, "UNAUTHENTICATED", "请重新登录"))
                    .accessDeniedHandler(
                        (req, res, ex) -> error(json, res, 403, "FORBIDDEN", "请求已失效，请刷新重试")))
        .addFilterBefore(new SessionCheck(users), AnonymousAuthenticationFilter.class)
        .build();
  }

  private static void error(
      JsonMapper json, HttpServletResponse response, int status, String code, String message)
      throws IOException {
    response.setStatus(status);
    response.setContentType("application/json;charset=UTF-8");
    response.getWriter().write(json.writeValueAsString(new ApiError(code, message)));
  }

  // Re-read status and version on every request so other devices lose access immediately.
  private static final class SessionCheck extends OncePerRequestFilter {
    private final IdentityMapper users;

    SessionCheck(IdentityMapper users) {
      this.users = users;
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
      var session = request.getSession(false);
      if (session != null
          && session.getAttribute(USER_ID) instanceof Long id
          && session.getAttribute(VERSION) instanceof Integer version) {
        var profile = users.active(id, version);
        if (profile == null) {
          session.invalidate();
        } else {
          var role = new SimpleGrantedAuthority("ROLE_" + profile.roleCode());
          SecurityContextHolder.getContext()
              .setAuthentication(
                  UsernamePasswordAuthenticationToken.authenticated(profile, null, List.of(role)));
        }
      }
      chain.doFilter(request, response);
    }
  }
}
