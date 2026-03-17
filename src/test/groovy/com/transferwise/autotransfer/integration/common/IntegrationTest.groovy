package com.transferwise.autotransfer.integration.common

import com.wise.common.security.testutils.BackofficeAuthMocking
import com.wise.common.security.testutils.PublicApiAuthMocking
import com.wise.common.security.testutils.SpiffeAuthMocking
import org.junit.jupiter.api.TestInstance
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability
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
@ContextConfiguration(loader = SpringBootContextLoader.class,
    classes = [
        SpiffeAuthMocking.UseMockingConfig.class,
        BackofficeAuthMocking.UseMockingConfig.class,
        PublicApiAuthMocking.UseMockingConfig.class
    ],
    initializers = WiremockPortInitializer.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@AutoConfigureObservability
@interface IntegrationTest {
}
