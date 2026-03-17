package com.transferwise.apiauthorization.spring.test.config;

import com.transferwise.apiauthorization.spring.test.authorization.TestAuthorizationService;
import org.springframework.context.annotation.Bean;

/**
 * Import this configuration class to enable some test authorization features.
 */
public class TestApiAuthorizationConfig {

  /**
   * Configures a TestAuthorizationService instance as the primary AuthorizationService bean.
   *
   * @return TestAuthorizationService
   */
  @Bean
  public TestAuthorizationService testAuthorizationService() {
    return new TestAuthorizationService();
  }
}
