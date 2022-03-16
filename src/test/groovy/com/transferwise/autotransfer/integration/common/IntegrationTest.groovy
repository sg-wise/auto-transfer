package com.transferwise.autotransfer.integration.common


import org.junit.jupiter.api.TestInstance
import org.springframework.boot.test.context.SpringBootContextLoader
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.ContextConfiguration

import java.lang.annotation.*

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Inherited
@ActiveProfiles("integration")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ContextConfiguration(loader = SpringBootContextLoader.class, initializers = [WiremockPortInitializer.class])
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@interface IntegrationTest {
}
