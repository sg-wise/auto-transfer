package com.transferwise.autotransfer.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.jsontype.BasicPolymorphicTypeValidator;

/**
 * Jackson 3 JsonMapper configuration for WKP Kafka deserialization.
 *
 * <p>WKP SB4 (wise-kafka-processor-starter-sb4) uses Jackson 3 (tools.jackson).
 * Jackson 3 restricts polymorphic type deserialization by default for security.
 * This BeanPostProcessor adds polymorphic type validation to the Spring Boot
 * auto-configured JsonMapper, preserving all spring.jackson.* properties.
 */
@Slf4j
@Configuration
@ConditionalOnClass(JsonMapper.class)
public class JsonMapperConfiguration {

  @Bean
  public BeanPostProcessor jsonMapperPolymorphicTypeValidatorPostProcessor() {
    return new BeanPostProcessor() {
      @Override
      public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
        if (bean instanceof JsonMapper jsonMapper) {
          log.info("JsonMapper BeanPostProcessor invoked for bean: {} (class: {}). Rebuilding with polymorphic type validator. This should only happen ONCE per bean during startup.",
              beanName, bean.getClass().getName());

          // Allow polymorphic types for WKP message deserialization.
          // Safe for internal Kafka topics.
          BasicPolymorphicTypeValidator validator = BasicPolymorphicTypeValidator.builder()
              .allowIfBaseType(Object.class)
              .build();

          return jsonMapper.rebuild()
              .polymorphicTypeValidator(validator)
              .build();
        }
        return bean;
      }
    };
  }
}
