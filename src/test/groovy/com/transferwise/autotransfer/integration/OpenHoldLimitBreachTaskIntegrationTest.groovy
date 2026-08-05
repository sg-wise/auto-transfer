package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.holdlimitexceeded.OpenHoldLimitBreachTaskCommand
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.vo.MoneyValue
import com.wise.service.task.interfaces.Money
import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.argThat
import static org.mockito.Mockito.doNothing
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.verify

class OpenHoldLimitBreachTaskIntegrationTest extends BaseIntegrationSpec {

    def "Verify full pipeline works for OpenHoldLimitBreachTaskCommand with MY profile"() {
        given:
            def profileId = 11L
            def reservationId = 3L
            def amount = BigDecimal.TEN
            def currency = SiteCurrency.MYR
            def limitAmount = new MoneyValue(BigDecimal.valueOf(5000), currency)
            def excessAmount = new MoneyValue(BigDecimal.valueOf(100), currency)
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.MY])
        and:
            doNothing().when(taskServiceClient).saveTask(any())
            doNothing().when(notificationServiceClient).sendNotification(any())
            doReturn(profile).when(profileClient).getProfileById(profileId)
        when:
            testTaskHelper.submitTask(TaskType.OPEN_LAUNCHPAD_TASK.name(),
                null,
                new OpenHoldLimitBreachTaskCommand(profileId, reservationId, new Money(currency, amount), null, limitAmount, excessAmount, null))
        then:
            testTaskHelper.waitForTaskToFinish(TaskType.OPEN_LAUNCHPAD_TASK.name(), null)
        and:
            verify(taskServiceClient).saveTask(any())
            verify(notificationServiceClient).sendNotification(argThat { it ->
                it.notificationId == "myr-limit-transfer-requires-action"
            })
            def holdLimitBreachTask = holdLimitBreachRepository.findHoldLimitBreachByBalanceReservationId(reservationId).get(0)
            holdLimitBreachTask.getProfileId() == profileId
            holdLimitBreachTask.getCurrency() == currency.name()
            holdLimitBreachTask.getAmount() == amount
    }

    def "Verify full pipeline works for OpenHoldLimitBreachTaskCommand with SG profile"() {
        given:
            def profileId = 12L
            def reservationId = 5L
            def amount = BigDecimal.TEN
            def currency = SiteCurrency.SGD
            def limitAmount = new MoneyValue(BigDecimal.valueOf(5000), currency)
            def excessAmount = new MoneyValue(BigDecimal.valueOf(100), currency)
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.SG])
        and:
            doNothing().when(taskServiceClient).saveTask(any())
            doNothing().when(notificationServiceClient).sendNotification(any())
            doReturn(profile).when(profileClient).getProfileById(profileId)
        when:
            testTaskHelper.submitTask(TaskType.OPEN_LAUNCHPAD_TASK.name(),
                null,
                new OpenHoldLimitBreachTaskCommand(profileId, reservationId, new Money(currency, amount), null, limitAmount, excessAmount, null))
        then:
            testTaskHelper.waitForTaskToFinish(TaskType.OPEN_LAUNCHPAD_TASK.name(), null)
        and:
            verify(taskServiceClient).saveTask(any())
            verify(notificationServiceClient).sendNotification(argThat { it ->
                it.notificationId == "sgd-limit-transfer-requires-action"
            })
            def holdLimitBreachTask = holdLimitBreachRepository.findHoldLimitBreachByBalanceReservationId(reservationId).get(0)
            holdLimitBreachTask.getProfileId() == profileId
            holdLimitBreachTask.getCurrency() == currency.name()
            holdLimitBreachTask.getAmount() == amount
    }

    def "Verify backward compatibility with null limitAmount and excessAmount for MY profile"() {
        given:
            def profileId = 13L
            def reservationId = 4L
            def amount = BigDecimal.TEN
            def currency = SiteCurrency.MYR
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.MY])
        and:
            doNothing().when(taskServiceClient).saveTask(any())
            doNothing().when(notificationServiceClient).sendNotification(any())
            doReturn(profile).when(profileClient).getProfileById(profileId)
        when:
            testTaskHelper.submitTask(TaskType.OPEN_LAUNCHPAD_TASK.name(),
                null,
                new OpenHoldLimitBreachTaskCommand(profileId, reservationId, new Money(currency, amount), null, null, null, null))
        then:
            testTaskHelper.waitForTaskToFinish(TaskType.OPEN_LAUNCHPAD_TASK.name(), null)
        and:
            verify(taskServiceClient).saveTask(any())
            verify(notificationServiceClient).sendNotification(argThat { it ->
                it.notificationId == "myr-limit-transfer-requires-action" &&
                !it.payload.containsKey("limitAmount") &&
                !it.payload.containsKey("excessAmount")
            })
            def holdLimitBreachTask = holdLimitBreachRepository.findHoldLimitBreachByBalanceReservationId(reservationId).get(0)
            holdLimitBreachTask.getProfileId() == profileId
            holdLimitBreachTask.getCurrency() == currency.name()
            holdLimitBreachTask.getAmount() == amount
    }
}
