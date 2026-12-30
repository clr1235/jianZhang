package com.jianzhang.auth;

import com.jianzhang.auth.IdentityMapper.Profile;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class IdentityService {
  private final IdentityMapper users;
  private final PasswordEncoder encoder;
  private final String setupSecret;
  private final String dummyHash;

  IdentityService(
      IdentityMapper users,
      PasswordEncoder encoder,
      @Value("${JIANZHANG_SETUP_SECRET:}") String setupSecret) {
    this.users = users;
    this.encoder = encoder;
    this.setupSecret = setupSecret;
    dummyHash = encoder.encode("unused timing placeholder");
  }

  boolean needsSetup() {
    return users.empty();
  }

  @Transactional
  public boolean setup(String secret, String login, String password) {
    if (setupSecret.isBlank()
        || setupSecret.length() < 32
        || !MessageDigest.isEqual(
            setupSecret.getBytes(StandardCharsets.UTF_8),
            secret.getBytes(StandardCharsets.UTF_8))) {
      return false;
    }
    // Serialize the empty-table check and insert even across application instances.
    users.lockSetup();
    if (!users.empty()) {
      return false;
    }
    long id = users.createAdmin(normalize(login), encoder.encode(password));
    users.audit(id, "SETUP");
    return true;
  }

  record SessionIdentity(long id, int authVersion) {}

  @Transactional
  public SessionIdentity login(String login, String password) {
    var user = users.find(normalize(login));
    boolean valid =
        encoder.matches(
            password,
            user == null || user.passwordHash() == null ? dummyHash : user.passwordHash());
    if (!valid
        || user == null
        || !"ACTIVE".equals(user.status())
        || users.recordLogin(user.id(), user.authVersion()) != 1) {
      if (user != null) {
        users.auditFailedLogin(user.id());
      }
      return null;
    }
    users.audit(user.id(), "LOGIN");
    return new SessionIdentity(user.id(), user.authVersion());
  }

  @Transactional
  public boolean change(Profile profile, int version, String current, String replacement) {
    var user = users.find(profile.loginName());
    if (user == null
        || user.id() != profile.id()
        || !encoder.matches(current, user.passwordHash())
        || current.equals(replacement)
        || users.changePassword(profile.id(), version, encoder.encode(replacement)) != 1) {
      users.audit(profile.id(), "PASSWORD_REJECTED");
      return false;
    }
    users.audit(profile.id(), "PASSWORD_CHANGED");
    return true;
  }

  private static String normalize(String login) {
    return login.strip().toLowerCase(Locale.ROOT);
  }
}
