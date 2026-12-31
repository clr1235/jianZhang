package com.jianzhang.members;

import com.jianzhang.members.Members.Activation;
import com.jianzhang.members.Members.Edit;
import com.jianzhang.members.Members.Grant;
import com.jianzhang.members.Members.Invite;
import com.jianzhang.members.Members.Ticket;
import com.jianzhang.members.Members.Update;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@Transactional
class MemberService {
  static class Conflict extends RuntimeException {
    Conflict(String message) {
      super(message);
    }
  }

  private final MemberMapper mapper;
  private final PasswordEncoder passwords;
  private final JsonMapper json;
  private final SecureRandom random = new SecureRandom();

  MemberService(MemberMapper mapper, PasswordEncoder passwords, JsonMapper json) {
    this.mapper = mapper;
    this.passwords = passwords;
    this.json = json;
  }

  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public Members list() {
    return new Members(mapper.accounts(), mapper.assignments());
  }

  public Ticket invite(long actor, Invite input) {
    checkActor(actor);
    String login = input.loginName().strip().toLowerCase(Locale.ROOT);
    if (login.length() > 64) {
      throw new Conflict("登录名过长");
    }
    long id = mapper.create(login, input.details(), actor);
    UUID request = UUID.randomUUID();
    applyGrants(actor, id, input.details(), request);
    return issue(actor, id, "INVITE", request);
  }

  public void edit(long actor, long id, Update input) {
    var target = checkTarget(actor, id, input.version());
    UUID request = UUID.randomUUID();
    Edit edit = input.details();
    applyGrants(actor, id, edit, request);
    mapper.edit(id, edit, actor);
    if ("INVITED".equals(target.status()) && !target.roleCode().equals(edit.roleCode())) {
      mapper.cancel(id, actor);
    }
    mapper.audit(
        actor,
        id,
        null,
        "EDIT_MEMBER",
        json.writeValueAsString(
            java.util.Map.of("previousRole", target.roleCode(), "role", edit.roleCode())),
        request);
  }

  public Ticket reissue(long actor, long id, int version) {
    var target = checkTarget(actor, id, version);
    if (!"INVITED".equals(target.status())) {
      throw new Conflict("仅待激活账号可重新邀请");
    }
    mapper.cancel(id, actor);
    mapper.status(id, "INVITED", actor);
    return issue(actor, id, "REISSUE", UUID.randomUUID());
  }

  public void toggle(long actor, long id, int version) {
    var target = checkTarget(actor, id, version);
    boolean enable = "DISABLED".equals(target.status());
    String status = enable ? (target.activated() ? "ACTIVE" : "INVITED") : "DISABLED";
    mapper.cancel(id, actor);
    mapper.status(id, status, actor);
    mapper.audit(actor, id, null, enable ? "ENABLE" : "DISABLE", null, UUID.randomUUID());
  }

  public void activate(Activation input) {
    String digest = digest(input.token());
    Long id = mapper.lockInvited(digest);
    if (id == null) {
      throw invalidInvite();
    }
    String hash = passwords.encode(input.password());
    if (mapper.consume(id, digest) != 1 || mapper.activate(id, hash) != 1) {
      throw invalidInvite();
    }
    mapper.audit(id, id, null, "ACTIVATE", null, UUID.randomUUID());
  }

  private Conflict invalidInvite() {
    return new Conflict("邀请已失效，请联系管理员重新生成");
  }

  private Ticket issue(long actor, long id, String action, UUID request) {
    byte[] bytes = new byte[32];
    random.nextBytes(bytes);
    String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    var expiry = mapper.issue(id, digest(token), actor);
    mapper.audit(actor, id, null, action, null, request);
    return new Ticket(token, expiry);
  }

  private static String digest(String token) {
    try {
      var sha = java.security.MessageDigest.getInstance("SHA-256");
      return java.util.HexFormat.of().formatHex(sha.digest(token.getBytes(StandardCharsets.UTF_8)));
    } catch (java.security.NoSuchAlgorithmException ex) {
      throw new IllegalStateException(ex);
    }
  }

  private void checkActor(long actor) {
    // Serialize cross-admin changes so two admins cannot simultaneously disable each other.
    mapper.lockAdministration();
    var current = mapper.lock(actor);
    if (current == null
        || !"ACTIVE".equals(current.status())
        || !"ADMIN".equals(current.roleCode())) {
      throw new Conflict("账号权限已变化，请重新登录");
    }
  }

  private MemberMapper.Target checkTarget(long actor, long id, int version) {
    checkActor(actor);
    if (id == actor) {
      throw new Conflict("不能修改自己的管理员权限或状态");
    }
    var target = mapper.lock(id);
    if (target == null || target.version() != version) {
      throw new Conflict("成员资料已变化，请刷新后重试");
    }
    return target;
  }

  private void applyGrants(long actor, long id, Edit edit, UUID request) {
    if ("ADMIN".equals(edit.roleCode()) && !edit.grants().isEmpty()) {
      throw new Conflict("管理员自动拥有全部店铺权限");
    }
    var existing = new HashMap<Long, Grant>();
    for (var row : mapper.assignments()) {
      if (row.userId() == id) {
        existing.put(
            row.storeId(),
            new Grant(row.storeId(), row.canViewProfit(), row.canExport(), row.canVoid()));
      }
    }
    var active = new HashSet<>(mapper.available());
    var seen = new HashSet<Long>();
    for (var grant : edit.grants()) {
      long store = grant.storeId();
      if (!seen.add(store)) {
        throw new Conflict("同一店铺不能重复授权");
      }
      var before = existing.remove(store);
      if (grant.equals(before)) {
        continue;
      }
      if (!active.contains(store)) {
        throw new Conflict("店铺不可用，请刷新后重试");
      }
      mapper.grant(id, grant, actor);
      mapper.audit(
          actor,
          id,
          store,
          before == null ? "GRANT" : "CHANGE_ACCESS",
          json.writeValueAsString(grant),
          request);
    }
    for (long store : existing.keySet()) {
      mapper.revoke(id, store, actor);
      mapper.audit(actor, id, store, "REVOKE", null, request);
    }
  }
}
