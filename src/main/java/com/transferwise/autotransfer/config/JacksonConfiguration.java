package com.transferwise.autotransfer.config;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

@Configuration
public class JacksonConfiguration {

  /**
   * Required during SB4.0 grace period: downstream client libraries register
   * named Jackson 2 ObjectMapper beans. Remove once those libraries no longer
   * expose Jackson 2 beans (SB4.1+).
   */
  @Bean
  @Primary
  public ObjectMapper jackson2ObjectMapper() {
    return new ObjectMapper()
      .findAndRegisterModules()
      .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
      .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
  }

}
