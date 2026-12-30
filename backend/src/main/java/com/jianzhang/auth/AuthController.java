package com.jianzhang.auth;

import com.jianzhang.api.ApiError;
import com.jianzhang.auth.IdentityMapper.Profile;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
class AuthController {
  private final IdentityService service;
  private final IdentityMapper users;

  AuthController(IdentityService service, IdentityMapper users) {
    this.service = service;
    this.users = users;
  }

  record State(boolean setupRequired, Profile user, String csrfToken) {}

  record Setup(
      @NotBlank @Size(max = 256) String secret,
      @NotBlank @Size(max = 64) String login,
      @NotBlank @Size(min = 12, max = 128) String password) {}

  record Login(
      @NotBlank @Size(max = 64) String login, @NotBlank @Size(max = 128) String password) {}

  record Change(
      @NotBlank @Size(max = 128) String current,
      @NotBlank @Size(min = 12, max = 128) String replacement) {}

  @GetMapping("/state")
  State state(@AuthenticationPrincipal Profile profile, CsrfToken token) {
    return new State(profile == null && service.needsSetup(), profile, token.getToken());
  }

  @PostMapping("/setup")
  ResponseEntity<?> setup(@Valid @RequestBody Setup input) {
    if (!service.setup(input.secret(), input.login(), input.password())) {
      return ResponseEntity.status(403).body(new ApiError("SETUP_REJECTED", "初始化密钥无效或管理员已创建"));
    }
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/login")
  ResponseEntity<?> login(@Valid @RequestBody Login input, HttpServletRequest request) {
    var user = service.login(input.login(), input.password());
    if (user == null) {
      return ResponseEntity.status(401).body(new ApiError("LOGIN_FAILED", "账号或密码错误，或账号不可用"));
    }
    var previous = request.getSession(false);
    if (previous != null) {
      previous.invalidate();
    }
    var session = request.getSession(true);
    session.setAttribute(SecurityConfig.USER_ID, user.id());
    session.setAttribute(SecurityConfig.VERSION, user.authVersion());
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/password")
  ResponseEntity<?> change(
      @AuthenticationPrincipal Profile profile,
      HttpSession session,
      @Valid @RequestBody Change input) {
    int version = (Integer) session.getAttribute(SecurityConfig.VERSION);
    if (!service.change(profile, version, input.current(), input.replacement())) {
      return ResponseEntity.badRequest().body(new ApiError("CHANGE_REJECTED", "请核对原密码，并使用不同的新密码"));
    }
    session.invalidate();
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/logout")
  void logout(@AuthenticationPrincipal Profile profile, HttpSession session) {
    session.invalidate();
    users.audit(profile.id(), "LOGOUT");
  }
}
