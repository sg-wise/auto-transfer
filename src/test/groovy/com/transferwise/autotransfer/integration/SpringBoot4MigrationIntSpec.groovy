package com.transferwise.autotransfer.integration

import com.fasterxml.jackson.databind.ObjectMapper
import com.transferwise.autotransfer.integration.common.IntegrationTest
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.converter.HttpMessageConverter
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerAdapter
import spock.lang.Specification

@IntegrationTest
class SpringBoot4MigrationIntSpec extends Specification {

    @Autowired
    private ObjectMapper objectMapper

    @Autowired
    private RequestMappingHandlerAdapter requestMappingHandlerAdapter

    def "primaryObjectMapperIsJackson2WithModules"() {
        expect:
            objectMapper.registeredModuleIds.contains("com.fasterxml.jackson.datatype.jdk8.Jdk8Module") ||
            objectMapper.registeredModuleIds.contains("jackson-datatype-jsr310")
    }

    def "springMvcHttpConverterUsesJackson2"() {
        given:
            List<HttpMessageConverter<?>> converters = requestMappingHandlerAdapter.messageConverters
            boolean hasJackson2Converter = converters.any { converter ->
                converter.class.name.contains("MappingJackson2HttpMessageConverter")
            }
        expect:
            hasJackson2Converter
    }
}
