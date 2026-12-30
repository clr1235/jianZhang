package com.jianzhang.api;

import java.math.BigDecimal;
import java.util.regex.Pattern;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.module.SimpleModule;

@Configuration(proxyBeanMethods = false)
class DecimalJson {
  private static final Pattern DECIMAL = Pattern.compile("-?[0-9]+(\\.[0-9]+)?");

  @Bean
  SimpleModule decimalStrings() {
    return new SimpleModule("decimal-strings")
        .addSerializer(BigDecimal.class, new Writer())
        .addDeserializer(BigDecimal.class, new Reader());
  }

  private static final class Writer extends ValueSerializer<BigDecimal> {
    @Override
    public void serialize(BigDecimal value, JsonGenerator generator, SerializationContext context) {
      generator.writeString(value.toPlainString());
    }
  }

  private static final class Reader extends ValueDeserializer<BigDecimal> {
    @Override
    public BigDecimal deserialize(JsonParser parser, DeserializationContext context) {
      if (!parser.hasToken(JsonToken.VALUE_STRING)
          || !DECIMAL.matcher(parser.getString()).matches()) {
        return context.reportInputMismatch(BigDecimal.class, "请输入十进制字符串");
      }
      return new BigDecimal(parser.getString());
    }
  }
}
