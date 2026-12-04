package com.transferwise.autotransfer.service.messaging.notification

import com.transferwise.common.context.TwContext
import com.transferwise.common.context.TimeoutCustomizer
import com.transferwise.common.context.UnitOfWorkManager
import com.transferwise.common.baseutils.meters.cache.MeterCache
import com.transferwise.common.servicecomms.ServiceCallManager
import com.transferwise.common.servicecomms.webclient.DefaultHttpClientBuilderFactory
import com.transferwise.common.servicecomms.webclient.DefaultWebClientBuilderFactory
import com.transferwise.common.servicecomms.webclient.WebClientDefaults
import com.transferwise.common.servicecomms.webclient.WebClientProperties
import io.micrometer.core.instrument.simple.SimpleMeterRegistry
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import spock.lang.Specification
import tools.jackson.databind.json.JsonMapper

import java.time.Duration
import java.util.concurrent.TimeUnit

class SlackNotificationServiceSpec extends Specification {

    MockWebServer server = new MockWebServer()
    ServiceCallManager manager = Mock()
    ServiceCallManager.Builder builder = Mock()
    SlackProperties properties = new SlackProperties(enabled: true, userName: "auto-transfer", channel: "test")
    SlackNotificationService service

    def setup() {
        server.start()
        manager.createServiceCall() >> builder
        builder.endpointName(_) >> builder
        builder.timeout(_ as Duration) >> builder
        builder.asIdempotent(_) >> builder
        builder.toContext() >> TwContext.current()
        properties.url = server.url("/webhook").toString()
        TimeoutCustomizer timeoutCustomizer = Stub() {
            customize(_ as String, _ as Duration) >> { String source, Duration timeout -> timeout }
            customize(_ as String, _ as Long, _ as TimeUnit) >> { String source, long timeout, TimeUnit unit -> timeout }
        }
        def defaults = new WebClientDefaults()
            .setMeterCache(new MeterCache(new SimpleMeterRegistry()))
            .setUnitOfWorkManager(Stub(UnitOfWorkManager))
            .setServiceCallManager(manager)
            .setTimeoutCustomizer(timeoutCustomizer)
            .setWebClientProperties(new WebClientProperties())
        def webClient = new SlackNotificationConfiguration().slackNotificationWebClient(
            new DefaultHttpClientBuilderFactory(timeoutCustomizer), new DefaultWebClientBuilderFactory(defaults), properties
        )
        service = new SlackNotificationService(webClient, manager, properties)
    }

    def cleanup() {
        server.shutdown()
    }

    def "sends the notification as a JSON POST"() {
        given:
        server.enqueue(new MockResponse().setBody("ok"))

        when:
        service.notify("hello")

        then:
        def request = server.takeRequest(1, TimeUnit.SECONDS)
        request.method == "POST"
        request.path == "/webhook"
        request.getHeader("Content-Type") == "application/json"
        new JsonMapper().readValue(request.body.readUtf8(), Map) == [username: "auto-transfer", channel: "test", text: "hello"]
    }

    def "disabled notifications do not make HTTP requests"() {
        given:
        properties.enabled = false

        when:
        service.notify("hello")

        then:
        server.requestCount == 0
    }

    def "Slack HTTP failures remain best effort"() {
        given:
        server.enqueue(new MockResponse().setResponseCode(500))

        when:
        service.notify("hello")

        then:
        noExceptionThrown()
        server.requestCount == 1
    }
}
