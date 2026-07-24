package com.transferwise.autotransfer.utils;

import tools.jackson.databind.json.JsonMapper;

/**
 * Jackson 3 JsonMapper for unit tests.
 *
 * <p>Use this in unit tests that need Jackson 3 (tools.jackson) ObjectMapper,
 * e.g., when creating TaskDataSerializer instances. The tw-tasks library uses
 * Jackson 3 in Spring Boot 4.
 *
 * <p>For integration tests, use @Autowired ObjectMapper which is Jackson 2
 * during the SB4.0 grace period.
 *
 * <p>Note: This does not include SiteCurrencyModule (Jackson 2 only). If you need
 * SiteCurrency serialization in unit tests, use TestObjectMapper (Jackson 2) instead.
 */
public final class TestJsonMapper {

  public static final JsonMapper instance;

  static {
    instance = JsonMapper.builder().build();
  }

  private TestJsonMapper() {
    // Utility class
  }
}
