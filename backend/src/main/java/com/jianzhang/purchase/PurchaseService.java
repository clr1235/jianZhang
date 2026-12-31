package com.jianzhang.purchase;

import com.jianzhang.api.PageQuery;
import com.jianzhang.api.PageResult;
import com.jianzhang.purchase.Purchases.Detail;
import com.jianzhang.purchase.Purchases.Filter;
import com.jianzhang.purchase.Purchases.Header;
import com.jianzhang.purchase.Purchases.History;
import com.jianzhang.purchase.Purchases.Input;
import com.jianzhang.purchase.Purchases.Line;
import com.jianzhang.purchase.Purchases.Link;
import com.jianzhang.purchase.Purchases.Scope;
import com.jianzhang.purchase.Purchases.Source;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
class PurchaseService {
  static class Missing extends RuntimeException {}

  static class Conflict extends RuntimeException {
    Conflict(String message) {
      super(message);
    }
  }

  private final PurchaseMapper mapper;
  private final JsonMapper json;

  PurchaseService(PurchaseMapper mapper, JsonMapper json) {
    this.mapper = mapper;
    this.json = json;
  }

  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public PageResult<Header> list(Filter f, PageQuery page) {
    return PageResult.of(
        mapper.list(f.scope(), f, page.size(), page.offset()), mapper.count(f.scope(), f), page);
  }

  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public Detail detail(Scope scope, long id) {
    Header row = mapper.find(scope, id);
    if (row == null) {
      throw new Missing();
    }
    return new Detail(row, mapper.items(id), mapper.history(id));
  }

  private Header lock(Scope scope, long id, Integer version) {
    Header old = mapper.lock(scope, id);
    if (old == null) {
      throw new Missing();
    }
    if (!Objects.equals(old.version(), version)) {
      throw new Conflict("采购单已变化，请重新加载后核对");
    }
    return old;
  }

  private void checkTarget(Scope scope, long store, Long target) {
    if (mapper.store(scope, store) == null
        || (target != null && mapper.target(scope, store, target) == null)) {
      throw new Missing();
    }
  }

  private void reference(Long id, String kind, Long previous) {
    if (id != null && !id.equals(previous) && mapper.reference(id, kind) == null) {
      throw new Conflict("请重新选择已启用的采购平台或中转仓");
    }
  }

  @Transactional
  public Detail save(Scope scope, Long id, Input input) {
    String hash = null;
    if (input.sources() != null && !input.sources().isEmpty()) {
      hash = fingerprint(new SaveRequest(id, input));
      Long saved = mapper.replay(scope.actor(), input.sources().getFirst(), hash);
      if (saved != null) {
        return detail(scope, saved);
      }
    }
    Header old = id == null ? null : lock(scope, id, input.version());
    if (old != null
        && (input.storeId() != old.storeId()
            || !Objects.equals(input.salesOrderId(), old.salesOrderId()))) {
      throw new Conflict("不能通过编辑更换店铺或关联订单");
    }
    checkTarget(scope, input.storeId(), input.salesOrderId());
    reference(input.platformId(), "PLATFORM", old == null ? null : old.platformId());
    reference(input.warehouseId(), "WAREHOUSE", old == null ? null : old.warehouseId());
    if (input.goods() != null || input.freight() != null) {
      if (input.goods() == null
          || input.freight() == null
          || input.goods().add(input.freight()).compareTo(input.total()) != 0) {
        throw new Conflict("商品金额与国内运费之和必须等于含运总成本");
      }
    }
    long key;
    if (id == null) {
      key = mapper.create(input, scope.actor());
    } else {
      key = id;
      mapper.edit(key, input, scope.actor());
    }
    saveItems(key, input, scope.actor(), hash);
    mapper.audit(
        scope.actor(), input.storeId(), key, id == null ? "CREATE" : "UPDATE", auditChanges(input));
    return detail(scope, key);
  }

  // Raw supplier text and correction reasons belong only in the protected purchase history.
  private String auditChanges(Input input) {
    tools.jackson.databind.node.ObjectNode changes = json.valueToTree(input);
    changes.remove("sources");
    for (var item : changes.get("items")) {
      ((tools.jackson.databind.node.ObjectNode) item).remove("reason");
    }
    return json.writeValueAsString(changes);
  }

  private String fingerprint(SaveRequest request) {
    try {
      var digest = java.security.MessageDigest.getInstance("SHA-256");
      return java.util.HexFormat.of().formatHex(digest.digest(json.writeValueAsBytes(request)));
    } catch (java.security.NoSuchAlgorithmException ex) {
      throw new IllegalStateException(ex);
    }
  }

  private record SaveRequest(Long id, Input input) {}

  private void saveItems(long key, Input input, long actor, String hash) {
    var remaining = new HashMap<Long, Line>();
    mapper.items(key).forEach(line -> remaining.put(line.id(), line));
    var originals = new HashMap<Long, History>();
    mapper.history(key).stream()
        .filter(h -> h.raw() != null)
        .forEach(h -> originals.put(h.itemId(), h));
    var sources = new HashMap<Integer, Source>();
    if (input.sources() != null) {
      for (Source source : input.sources()) {
        if (source.index() >= input.items().size()
            || input.items().get(source.index()).id() != null
            || sources.put(source.index(), source) != null) {
          throw new Conflict("粘贴片段必须对应唯一的新实购行");
        }
      }
    }
    List<Long> allowed =
        input.salesOrderId() == null ? List.of() : mapper.salesItems(input.salesOrderId());
    for (int index = 0; index < input.items().size(); index++) {
      Line line = input.items().get(index);
      if (line.salesItemId() != null && !allowed.contains(line.salesItemId())) {
        throw new Conflict("请选择当前销售订单的商品行");
      }
      if (line.id() == null) {
        long itemId = mapper.add(key, line);
        Source source = sources.get(index);
        if (source != null) {
          recordPaste(actor, hash, line, itemId, source);
        }
      } else {
        Line previous = remaining.remove(line.id());
        if (previous == null) {
          throw new Conflict("采购行重复或不属于当前采购单");
        }
        History initial = originals.get(line.id());
        if (initial != null
            && changed(line, previous.name(), previous.actualSpec(), previous.quantity())) {
          requireReason(line);
          PasteParser.validateSpec(line.actualSpec(), PasteParser.hasSize(initial.raw()));
          mapper.record(line.id(), actor, "CORRECT", null, null, null, line);
        }
        mapper.update(key, line);
      }
    }
    if (sources.values().stream().anyMatch(source -> source.action().equals("REPLACE"))
        && remaining.isEmpty()) {
      throw new Conflict("替换时须指定被移除的旧行");
    }
    for (Line old : remaining.values()) {
      mapper.remove(key, old.id());
      if (originals.containsKey(old.id())) {
        mapper.record(old.id(), actor, "REMOVE", null, null, null, old);
      }
    }
  }

  private static boolean changed(Line line, String name, String spec, Integer count) {
    return !line.name().equals(name)
        || !Objects.equals(line.actualSpec(), spec)
        || !Objects.equals(line.quantity(), count);
  }

  private static void requireReason(Line line) {
    if (line.reason() == null || line.reason().isBlank()) {
      throw new Conflict("请注明实购信息修正原因");
    }
  }

  private void recordPaste(long actor, String hash, Line line, long itemId, Source source) {
    var candidate = PasteParser.parse(source.raw());
    PasteParser.validateSpec(line.actualSpec(), !candidate.sizes().isEmpty());
    if (changed(line, candidate.name(), candidate.actualSpec(), candidate.quantity())) {
      requireReason(line);
    }
    mapper.record(
        itemId, actor, source.action(), source, hash, json.writeValueAsString(candidate), line);
  }

  @Transactional
  public void link(Scope scope, long id, Link link) {
    Header old = lock(scope, id, link.version());
    // Changing orders requires an explicit unlink. Never copy costs or recreate purchase lines.
    if (link.salesOrderId() == null) {
      if (old.salesOrderId() == null || !old.canUnlink()) {
        throw new Missing();
      }
      checkTarget(scope, old.storeId(), old.salesOrderId());
      mapper.clearMatches(id);
    } else {
      if (old.salesOrderId() != null) {
        throw new Conflict("采购单已关联，请先解除原关联");
      }
      checkTarget(scope, old.storeId(), link.salesOrderId());
    }
    mapper.link(id, link.salesOrderId(), scope.actor());
    mapper.audit(
        scope.actor(),
        old.storeId(),
        id,
        link.salesOrderId() == null ? "UNLINK" : "LINK",
        json.writeValueAsString(new Association(old.salesOrderId(), link.salesOrderId())));
  }

  private record Association(Long previous, Long current) {}
}
