package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.holdlimitexceeded.OpenLaunchpadTaskCommand
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.fx.payment.SiteCurrency
import com.wise.service.task.interfaces.Money
import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.argThat
import static org.mockito.Mockito.doNothing
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.verify

class OpenLaunchpadTaskIntegrationTest extends BaseIntegrationSpec {

    def "Verify full pipeline works for OpenLaunchpadTaskCommand"() {
        given:
            def profileId = 11L
            def reservationId = 3L
            def amount = BigDecimal.TEN
            def currency = SiteCurrency.MYR
            def profile = ProfileFactory.aProfileWithProperties([id: profileId])
        and:
            doNothing().when(taskServiceClient).saveTask(any())
            doNothing().when(notificationServiceClient).sendNotification(any())
            doReturn(profile).when(profileClient).getProfileById(profileId)
        when:
            testTaskHelper.submitTask(TaskType.OPEN_LAUNCHPAD_TASK.name(),
                null,
                new OpenLaunchpadTaskCommand(profileId, reservationId, new Money(currency, amount), null))
        then:
            testTaskHelper.waitForTaskToFinish(TaskType.OPEN_LAUNCHPAD_TASK.name(), null)
        and:
            verify(taskServiceClient).saveTask(any())
            verify(notificationServiceClient).sendNotification(argThat { it ->
                it.notificationId == "myr-limit-transfer-requires-action"
            })
            def launchpadTask = launchpadTaskRepository.findLaunchpadTaskByBalanceReservationId(reservationId).get(0)
            launchpadTask.getProfileId() == profileId
            launchpadTask.getCurrency() == currency.name()
            launchpadTask.getAmount() == amount
    }
}
