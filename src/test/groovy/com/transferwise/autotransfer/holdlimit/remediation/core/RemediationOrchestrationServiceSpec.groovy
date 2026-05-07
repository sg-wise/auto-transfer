package com.transferwise.autotransfer.holdlimit.remediation.core

import com.transferwise.autotransfer.holdlimit.remediation.action.RemediationAction
import com.transferwise.autotransfer.holdlimit.remediation.action.RemediationActionHandler
import com.transferwise.autotransfer.holdlimit.remediation.action.RemediationActionHandlerRegistry
import com.transferwise.autotransfer.persistence.model.BreachRemediation
import com.transferwise.autotransfer.persistence.model.HoldLimitBreach
import com.transferwise.autotransfer.persistence.model.RemediationStatus
import com.transferwise.autotransfer.persistence.repository.BreachRemediationRepository
import com.transferwise.common.baseutils.clock.ClockHolder
import com.transferwise.common.domain.Country
import spock.lang.Specification

import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class RemediationOrchestrationServiceSpec extends Specification {

    CountryRemediationHandlerRegistry countryHandlerRegistry = Mock()
    RemediationActionHandlerRegistry actionHandlerRegistry = Mock()
    BreachRemediationRepository breachRemediationRepository = Mock()
    RemediationContext context = Mock()
    Clock fixedClock = Clock.fixed(Instant.parse("2026-05-06T10:00:00Z"), ZoneOffset.UTC)

    RemediationOrchestrationService service

    def setup() {
        ClockHolder.setClock(fixedClock)
        service = new RemediationOrchestrationService(
            countryHandlerRegistry,
            actionHandlerRegistry,
            breachRemediationRepository,
            context
        )
    }

    def cleanup() {
        ClockHolder.setClock(Clock.systemUTC())
    }

    def "should initialize remediation and delegate to action handler"() {
        given:
        def breach = HoldLimitBreach.builder()
            .id(123L)
            .profileId(456L)
            .country(Country.HK)
            .build()

        def countryHandler = Mock(CountryRemediationHandler)
        def actionHandler = Mock(RemediationActionHandler)
        def taskId = UUID.randomUUID()
        def action = RemediationAction.LaunchpadTaskAction.builder()
            .launchpadTaskId(taskId)
            .availableTaskOptions([HoldLimitBreachTaskType.EXTERNAL_BANK_ACCOUNT])
            .build()

        def initialRemediation = BreachRemediation.builder()
            .id(1L)
            .holdLimitBreachId(123L)
            .status(RemediationStatus.STARTED)
            .build()

        def executedRemediation = initialRemediation.toBuilder()
            .status(RemediationStatus.TASK_CREATED)
            .launchpadTaskId(taskId)
            .availableTaskOptions("EXTERNAL_BANK_ACCOUNT")
            .build()

        when:
        def result = service.handleRemediation(breach)

        then:
        1 * countryHandlerRegistry.getHandler(Country.HK) >> countryHandler
        1 * breachRemediationRepository.findByHoldLimitBreachId(123L) >> Optional.empty()
        1 * breachRemediationRepository.save({ BreachRemediation it ->
            it.holdLimitBreachId == 123L &&
            it.status == RemediationStatus.STARTED
        }) >> initialRemediation

        1 * countryHandler.getRemediationAction(breach, initialRemediation, context) >> action
        1 * actionHandlerRegistry.getHandler(action) >> actionHandler
        1 * actionHandler.execute(breach, initialRemediation, action) >> executedRemediation
        1 * breachRemediationRepository.save(executedRemediation) >> executedRemediation

        result.status == RemediationStatus.TASK_CREATED
        result.launchpadTaskId == taskId
    }

    def "should delegate NOTIFY action to NotifyActionHandler"() {
        given:
        def breach = HoldLimitBreach.builder()
            .id(123L)
            .profileId(456L)
            .country(Country.HK)
            .build()

        def countryHandler = Mock(CountryRemediationHandler)
        def actionHandler = Mock(RemediationActionHandler)
        def action = RemediationAction.NotifyAction.builder()
            .notification(RemediationAction.NotificationDetails.builder()
                .notificationId("hk_reminder")
                .payload([daysLeft: 5])
                .build())
            .build()

        def initialRemediation = BreachRemediation.builder()
            .id(1L)
            .holdLimitBreachId(123L)
            .status(RemediationStatus.STARTED)
            .build()

        def executedRemediation = initialRemediation.toBuilder()
            .status(RemediationStatus.REMINDED)
            .notificationId("hk_reminder")
            .lastNotifiedAt(Instant.now(fixedClock))
            .build()

        when:
        def result = service.handleRemediation(breach)

        then:
        1 * countryHandlerRegistry.getHandler(Country.HK) >> countryHandler
        1 * breachRemediationRepository.findByHoldLimitBreachId(123L) >> Optional.empty()
        1 * breachRemediationRepository.save(_) >> initialRemediation
        1 * countryHandler.getRemediationAction(_, _, _) >> action
        1 * actionHandlerRegistry.getHandler(action) >> actionHandler
        1 * actionHandler.execute(breach, initialRemediation, action) >> executedRemediation
        1 * breachRemediationRepository.save(executedRemediation) >> executedRemediation

        result.status == RemediationStatus.REMINDED
    }
}
