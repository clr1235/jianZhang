package com.jianzhang.members;

import com.jianzhang.api.ApiError;
import com.jianzhang.api.PageQuery;
import com.jianzhang.api.PageResult;
import com.jianzhang.auth.Profile;
import com.jianzhang.members.Members.Activation;
import com.jianzhang.members.Members.Event;
import com.jianzhang.members.Members.Invite;
import com.jianzhang.members.Members.Revision;
import com.jianzhang.members.Members.Ticket;
import com.jianzhang.members.Members.Update;
import jakarta.validation.Valid;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class MemberController {
  private static final String BASE = "/api/settings/members";
  private final MemberService service;
  private final MemberMapper mapper;

  MemberController(MemberService service, MemberMapper mapper) {
    this.service = service;
    this.mapper = mapper;
  }

  @GetMapping(BASE)
  Members users() {
    return service.list();
  }

  @GetMapping(BASE + "/history")
  PageResult<Event> history(@Valid @ModelAttribute PageQuery query) {
    return PageResult.of(
        mapper.history(query.size(), query.offset()), mapper.countHistory(), query);
  }

  @PostMapping(BASE)
  Ticket invite(@AuthenticationPrincipal Profile actor, @Valid @RequestBody Invite input) {
    return service.invite(actor.id(), input);
  }

  @PostMapping(BASE + "/{id}")
  void update(
      @AuthenticationPrincipal Profile actor,
      @PathVariable long id,
      @Valid @RequestBody Update input) {
    service.edit(actor.id(), id, input);
  }

  @PostMapping(BASE + "/{id}/toggle")
  void toggle(
      @AuthenticationPrincipal Profile actor,
      @PathVariable long id,
      @Valid @RequestBody Revision input) {
    service.toggle(actor.id(), id, input.version());
  }

  @PostMapping(BASE + "/{id}/reissue")
  Ticket reissue(
      @AuthenticationPrincipal Profile actor,
      @PathVariable long id,
      @Valid @RequestBody Revision input) {
    return service.reissue(actor.id(), id, input.version());
  }

  @PostMapping("/api/auth/activate")
  void activate(@Valid @RequestBody Activation input) {
    service.activate(input);
  }

  @ExceptionHandler(MemberService.Conflict.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ApiError conflict(MemberService.Conflict ex) {
    return new ApiError("MEMBER_CONFLICT", ex.getMessage());
  }

  @ExceptionHandler(DuplicateKeyException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  ApiError duplicate() {
    return new ApiError("LOGIN_TAKEN", "登录名已存在，请更换");
  }
}
