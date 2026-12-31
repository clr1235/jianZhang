package com.jianzhang.members;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

record Members(List<Account> accounts, List<Assignment> assignments) {
  record Account(
      long id,
      String loginName,
      String displayName,
      String roleCode,
      String status,
      int version,
      Instant lastLoginAt,
      Instant expiresAt) {}

  record Assignment(
      long userId, long storeId, boolean canViewProfit, boolean canExport, boolean canVoid) {}

  record Grant(@Positive long storeId, Boolean canViewProfit, Boolean canExport, Boolean canVoid) {
    Grant {
      canViewProfit = Boolean.TRUE.equals(canViewProfit);
      canExport = Boolean.TRUE.equals(canExport);
      canVoid = Boolean.TRUE.equals(canVoid);
    }
  }

  record Edit(
      @NotBlank @Size(max = 64) String displayName,
      @NotNull @Pattern(regexp = "ADMIN|OPERATOR") String roleCode,
      @NotNull List<@NotNull @Valid Grant> grants) {}

  record Invite(@NotBlank @Size(max = 64) String loginName, @Valid @NotNull Edit details) {}

  record Revision(@Positive int version) {}

  record Update(@Positive int version, @Valid @NotNull Edit details) {}

  record Activation(
      @NotBlank @Size(max = 128) String token,
      @NotBlank @Size(min = 12, max = 128) String password) {}

  record Ticket(String token, Instant expiresAt) {}

  record Event(
      Instant occurredAt,
      String actor,
      String member,
      String action,
      String storeName,
      String changes) {}
}
