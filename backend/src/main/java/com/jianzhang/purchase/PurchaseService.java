package com.jianzhang.purchase;

import com.jianzhang.api.PageQuery;
import com.jianzhang.api.PageResult;
import com.jianzhang.purchase.Purchases.Detail;
import com.jianzhang.purchase.Purchases.Filter;
import com.jianzhang.purchase.Purchases.Header;
import com.jianzhang.purchase.Purchases.Input;
import com.jianzhang.purchase.Purchases.Line;
import com.jianzhang.purchase.Purchases.Link;
import com.jianzhang.purchase.Purchases.Scope;
import java.util.HashSet;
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
    return new Detail(row, mapper.items(id));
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
    saveItems(key, input);
    mapper.audit(
        scope.actor(),
        input.storeId(),
        key,
        id == null ? "CREATE" : "UPDATE",
        json.writeValueAsString(input));
    return detail(scope, key);
  }

  private void saveItems(long key, Input input) {
    var remaining = new HashSet<Long>();
    mapper.items(key).forEach(line -> remaining.add(line.id()));
    List<Long> allowed =
        input.salesOrderId() == null ? List.of() : mapper.salesItems(input.salesOrderId());
    for (Line line : input.items()) {
      if (line.salesItemId() != null && !allowed.contains(line.salesItemId())) {
        throw new Conflict("请选择当前销售订单的商品行");
      }
      if (line.id() == null) {
        mapper.add(key, line);
      } else if (remaining.remove(line.id())) {
        mapper.update(key, line);
      } else {
        throw new Conflict("采购行重复或不属于当前采购单");
      }
    }
    remaining.forEach(lineId -> mapper.remove(key, lineId));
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
