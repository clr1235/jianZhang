package com.jianzhang.rates;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Currency;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RateService {
  public record Snapshot(String currency, LocalDate effectiveOn, BigDecimal rateToCny) {}

  private final RateMapper mapper;

  RateService(RateMapper mapper) {
    this.mapper = mapper;
  }

  /** 业务单据应复制本次取值，历史金额不得在读取时重新折算。 */
  public Optional<Snapshot> resolve(String currency, LocalDate businessDate) {
    if ("CNY".equals(currency)) {
      return Optional.of(new Snapshot("CNY", null, BigDecimal.ONE));
    }
    return Optional.ofNullable(mapper.lookup(currency, businessDate));
  }

  @Transactional
  public boolean save(RateInput input, long actor) {
    Currency.getInstance(input.currency());
    if ("CNY".equals(input.currency())) {
      throw new IllegalArgumentException();
    }
    boolean create = input.version() == null;
    Long id = create ? mapper.add(input, actor) : mapper.correct(input, actor);
    if (id == null) {
      return false;
    }
    mapper.audit(id, create ? "CREATE" : "UPDATE");
    return true;
  }
}
