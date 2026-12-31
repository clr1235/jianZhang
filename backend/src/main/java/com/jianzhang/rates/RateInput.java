package com.jianzhang.rates;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

record RateInput(
    @NotNull @Pattern(regexp = "[A-Z]{3}") String currency,
    @NotNull LocalDate effectiveOn,
    @NotNull @Positive @Digits(integer = 10, fraction = 10) BigDecimal rateToCny,
    @Size(max = 255) String note,
    @Positive Integer version) {}
