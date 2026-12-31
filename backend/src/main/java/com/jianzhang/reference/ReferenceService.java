package com.jianzhang.reference;

import com.jianzhang.auth.Profile;
import com.jianzhang.reference.ReferenceData.Estimate;
import com.jianzhang.reference.ReferenceData.ItemInput;
import com.jianzhang.reference.ReferenceData.Kind;
import com.jianzhang.reference.ReferenceData.Quote;
import com.jianzhang.reference.ReferenceData.QuoteInput;
import com.jianzhang.reference.ReferenceData.Trial;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
class ReferenceService {
  static final class Conflict extends RuntimeException {
    Conflict(String message) {
      super(message);
    }
  }

  private final ReferenceMapper mapper;
  private final JsonMapper json;

  ReferenceService(ReferenceMapper mapper, JsonMapper json) {
    this.mapper = mapper;
    this.json = json;
  }

  @Transactional
  public long save(Long id, ItemInput input, long actor) {
    if (input.preferred() && !input.enabled()) {
      throw new Conflict("停用资料不能设为默认项");
    }
    if (input.kind() != Kind.WAREHOUSE && input.city() != null && !input.city().isBlank()) {
      throw new Conflict("仅中转仓可以填写城市");
    }
    mapper.lockItems();
    if (input.preferred()) {
      mapper.clearPrevious(input, id, actor);
    }
    long key;
    if (id == null) {
      key = mapper.create(input, actor);
    } else {
      check(mapper.edit(id, input, actor));
      key = id;
    }
    mapper.audit(
        actor, "common_ref", key, id == null ? "CREATE" : "UPDATE", json.writeValueAsString(input));
    return key;
  }

  @Transactional
  public long saveQuote(Long id, QuoteInput input, long actor) {
    if (mapper.activePair(input) == null) {
      throw new Conflict("请选择已启用的物流商和目的站点");
    }
    long key;
    if (id == null) {
      key = mapper.addQuote(input, actor);
    } else {
      check(mapper.editQuote(id, input, actor));
      key = id;
    }
    mapper.audit(
        actor,
        "freight_quote",
        key,
        id == null ? "CREATE" : "UPDATE",
        json.writeValueAsString(input));
    return key;
  }

  private void check(int changed) {
    if (changed != 1) {
      throw new Conflict("资料已变化或标识不匹配，请刷新后重试");
    }
  }

  List<Quote> options(Profile user, long carrier, long site, LocalDate date) {
    return mapper.options(carrier, site, date, user.id(), "ADMIN".equals(user.roleCode()));
  }

  Estimate estimate(Profile user, Trial input) {
    Quote quote =
        options(user, input.carrierId(), input.marketplaceId(), input.date()).stream()
            .filter(row -> row.serviceCode().equalsIgnoreCase(input.serviceCode().strip()))
            .findFirst()
            .orElseThrow(() -> new Conflict("该日期没有可用的线路报价"));
    var amount =
        quote
            .pricePerKg()
            .multiply(input.weightKg())
            .add(quote.fixedFee())
            .setScale(4, RoundingMode.HALF_UP);
    if (amount.precision() > 19) {
      throw new Conflict("试算金额超出支持范围");
    }
    return new Estimate(quote, input.weightKg(), amount);
  }
}
