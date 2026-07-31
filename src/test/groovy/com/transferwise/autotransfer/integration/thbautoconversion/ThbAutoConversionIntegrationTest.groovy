package com.transferwise.autotransfer.integration.thbautoconversion

import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.integration.TestFixtures
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.integration.common.PersonalProfileTestBuilder
import com.transferwise.autotransfer.model.ThbAutoConversionCommand
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.tasks.config.WkpTwTaskParams
import com.transferwise.transfer.api.RequestStateName
import com.transferwise.transfer.api.entity.TransferAttributeDto
import com.transferwise.transfer.api.entity.enums.TransferAttributeType
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue

import java.time.LocalDateTime

import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn

class ThbAutoConversionIntegrationTest extends BaseIntegrationSpec {

    def cleanup() {
        testTaskHelper.resetTasks()
        wkpTestService.clear()
    }

    def "THB auto-conversion task is queued when Thai profile receives a non-THB deposit with BALANCE_INCOMING_DEPOSIT attribute"() {
        given: "THB auto-conversion feature is enabled"
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.profileId
            doReturn(true).when(features).isEnabledForProfile(eq("TH_MCA_ENABLED"), eq(profileId))

        and: "a deposit event for a Thai personal profile created after MCA registration closure date (2026-01-21)"
            def sourceBalanceId = depositEvent.target.balanceId
            def depositAmount = depositEvent.target.amount.value
            def depositCurrency = depositEvent.target.amount.currency

            def profile = PersonalProfileTestBuilder.aPersonalProfile(profileId)
                .withCountryIso3Code("THA")
                .withCreatedAt(LocalDateTime.of(2026, 2, 1, 10, 0))
                .build()
            def userId = profile.userId

        and: "profile client returns the Thai profile"
            doReturn(profile).when(profileClient).getProfileById(profileId)

        and: "transfer has BALANCE_INCOMING_DEPOSIT attribute"
            def transferAttributes = [
                TransferAttributeDto.builder()
                    .type(TransferAttributeType.INITIATION_FLOW.name())
                    .value(TransferAttributeValue.BALANCE_INCOMING_DEPOSIT.name())
                    .build()
            ]
            doReturn(Optional.of(TestFixtures.aTransferDto(12345L, RequestStateName.TRANSFERRED, transferAttributes))).when(transferClient).findById(any())

        when: "deposit event is sent"
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)

        then: "THB_AUTO_CONVERSION task is enqueued directly from the deposit event"
            def tasks = testTaskHelper.waitForTaskToBeEnqueued(TaskType.THB_AUTO_CONVERSION.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)
            tasks
            def command = jsonConverter.toObject(tasks[0].getData(), ThbAutoConversionCommand.class)
            command.profileId() == profileId
            command.userId() == userId
            command.sourceBalanceId() == sourceBalanceId
            command.amount() == depositAmount
            command.currency() == depositCurrency
    }

    def "THB auto-conversion task is queued when Thai profile receives a Wise-to-Wise transfer (EXTERNAL_API from different profile)"() {
        given: "THB auto-conversion feature is enabled"
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.profileId
            doReturn(true).when(features).isEnabledForProfile(eq("TH_MCA_ENABLED"), eq(profileId))

        and: "a deposit event for a Thai personal profile created after MCA registration closure date (2026-01-21)"
            def sourceBalanceId = depositEvent.target.balanceId
            def depositAmount = depositEvent.target.amount.value
            def depositCurrency = depositEvent.target.amount.currency

            def profile = PersonalProfileTestBuilder.aPersonalProfile(profileId)
                .withCountryIso3Code("THA")
                .withCreatedAt(LocalDateTime.of(2026, 2, 1, 10, 0))
                .build()
            def userId = profile.userId

        and: "profile client returns the Thai profile"
            doReturn(profile).when(profileClient).getProfileById(profileId)

        and: "transfer has EXTERNAL_API attribute and is from a different profile (Wise-to-Wise)"
            def senderProfileId = profileId + 1000
            def transferAttributes = [
                TransferAttributeDto.builder()
                    .type(TransferAttributeType.INITIATION_FLOW.name())
                    .value(TransferAttributeValue.EXTERNAL_API.name())
                    .build()
            ]
            doReturn(Optional.of(TestFixtures.aTransferDto(12345L, RequestStateName.TRANSFERRED, transferAttributes, senderProfileId))).when(transferClient).findById(any())

        when: "deposit event is sent"
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)

        then: "THB_AUTO_CONVERSION task is enqueued"
            def tasks = testTaskHelper.waitForTaskToBeEnqueued(TaskType.THB_AUTO_CONVERSION.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)
            tasks
            def command = jsonConverter.toObject(tasks[0].getData(), ThbAutoConversionCommand.class)
            command.profileId() == profileId
            command.userId() == userId
            command.sourceBalanceId() == sourceBalanceId
            command.amount() == depositAmount
            command.currency() == depositCurrency
    }

    def "THB auto-conversion task is queued when Thai profile receives a deposit with WISE_ACCOUNT_CHECKOUT attribute (bill split)"() {
        given: "THB auto-conversion feature is enabled"
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.profileId
            doReturn(true).when(features).isEnabledForProfile(eq("TH_MCA_ENABLED"), eq(profileId))

        and: "a deposit event for a Thai personal profile created after MCA registration closure date (2026-01-21)"
            def sourceBalanceId = depositEvent.target.balanceId
            def depositAmount = depositEvent.target.amount.value
            def depositCurrency = depositEvent.target.amount.currency

            def profile = PersonalProfileTestBuilder.aPersonalProfile(profileId)
                .withCountryIso3Code("THA")
                .withCreatedAt(LocalDateTime.of(2026, 2, 1, 10, 0))
                .build()
            def userId = profile.userId

        and: "profile client returns the Thai profile"
            doReturn(profile).when(profileClient).getProfileById(profileId)

        and: "transfer has WISE_ACCOUNT_CHECKOUT attribute (bill split)"
            def transferAttributes = [
                TransferAttributeDto.builder()
                    .type(TransferAttributeType.INITIATION_FLOW.name())
                    .value(TransferAttributeValue.WISE_ACCOUNT_CHECKOUT.name())
                    .build()
            ]
            doReturn(Optional.of(TestFixtures.aTransferDto(12345L, RequestStateName.TRANSFERRED, transferAttributes))).when(transferClient).findById(any())

        when: "deposit event is sent"
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)

        then: "THB_AUTO_CONVERSION task is enqueued"
            def tasks = testTaskHelper.waitForTaskToBeEnqueued(TaskType.THB_AUTO_CONVERSION.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)
            tasks
            def command = jsonConverter.toObject(tasks[0].getData(), ThbAutoConversionCommand.class)
            command.profileId() == profileId
            command.userId() == userId
            command.sourceBalanceId() == sourceBalanceId
            command.amount() == depositAmount
            command.currency() == depositCurrency
    }

    def "THB auto-conversion task is NOT queued when transfer is a self top-up (EXTERNAL_API from same profile)"() {
        given: "THB auto-conversion feature is enabled"
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.profileId
            doReturn(true).when(features).isEnabledForProfile(eq("TH_MCA_ENABLED"), eq(profileId))

        and: "a deposit event for a Thai personal profile created after MCA registration closure date (2026-01-21)"
            def profile = PersonalProfileTestBuilder.aPersonalProfile(profileId)
                .withCountryIso3Code("THA")
                .withCreatedAt(LocalDateTime.of(2026, 2, 1, 10, 0))
                .build()

        and: "profile client returns the Thai profile"
            doReturn(profile).when(profileClient).getProfileById(profileId)

        and: "transfer has EXTERNAL_API attribute and is from the same profile (self top-up)"
            def transferAttributes = [
                TransferAttributeDto.builder()
                    .type(TransferAttributeType.INITIATION_FLOW.name())
                    .value(TransferAttributeValue.EXTERNAL_API.name())
                    .build()
            ]
            doReturn(Optional.of(TestFixtures.aTransferDto(12345L, RequestStateName.TRANSFERRED, transferAttributes, profileId))).when(transferClient).findById(any())

        when: "deposit event is sent"
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)
            Thread.sleep(1000)

        then: "THB_AUTO_CONVERSION task is NOT enqueued"
            def tasks = testTaskHelper.getTasks(TaskType.THB_AUTO_CONVERSION.name(), WkpTwTaskParams.WKP_SUB_TYPE)
            tasks.isEmpty()
    }

    def "THB auto-conversion task is NOT queued when transfer cannot be found"() {
        given: "THB auto-conversion feature is enabled"
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.profileId
            doReturn(true).when(features).isEnabledForProfile(eq("TH_MCA_ENABLED"), eq(profileId))

        and: "a deposit event for a Thai personal profile created after MCA registration closure date (2026-01-21)"
            def profile = PersonalProfileTestBuilder.aPersonalProfile(profileId)
                .withCountryIso3Code("THA")
                .withCreatedAt(LocalDateTime.of(2026, 2, 1, 10, 0))
                .build()

        and: "profile client returns the Thai profile"
            doReturn(profile).when(profileClient).getProfileById(profileId)

        and: "transfer cannot be found"
            doReturn(Optional.empty()).when(transferClient).findById(any())

        when: "deposit event is sent"
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)
            Thread.sleep(1000)

        then: "THB_AUTO_CONVERSION task is NOT enqueued"
            def tasks = testTaskHelper.getTasks(TaskType.THB_AUTO_CONVERSION.name(), WkpTwTaskParams.WKP_SUB_TYPE)
            tasks.isEmpty()
    }

    def "THB auto-conversion task is NOT queued when feature flag is disabled"() {
        given: "THB auto-conversion feature is disabled"
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.profileId
            doReturn(false).when(features).isEnabledForProfile(eq("TH_MCA_ENABLED"), eq(profileId))

        and: "a deposit event for a Thai personal profile"

            def profile = PersonalProfileTestBuilder.aPersonalProfile(profileId)
                .withCountryIso3Code("THA")
                .withCreatedAt(LocalDateTime.of(2024, 6, 15, 10, 0))
                .build()

        and: "profile client returns the Thai profile"
            doReturn(profile).when(profileClient).getProfileById(profileId)

        when: "deposit event is sent"
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)
            Thread.sleep(1000)

        then: "THB_AUTO_CONVERSION task is NOT enqueued"
            def tasks = testTaskHelper.getTasks(TaskType.THB_AUTO_CONVERSION.name(), WkpTwTaskParams.WKP_SUB_TYPE)
            tasks.isEmpty()
    }

    def "THB auto-conversion task is NOT queued when profile was created before MCA registration closure date"() {
        given: "THB auto-conversion feature is enabled"
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.profileId
            doReturn(true).when(features).isEnabledForProfile(eq("TH_MCA_ENABLED"), eq(profileId))

        and: "a deposit event for a Thai personal profile created BEFORE MCA registration closure date (2026-01-21)"

            def profile = PersonalProfileTestBuilder.aPersonalProfile(profileId)
                .withCountryIso3Code("THA")
                .withCreatedAt(LocalDateTime.of(2026, 1, 20, 10, 0))
                .build()

        and: "profile client returns the Thai profile"
            doReturn(profile).when(profileClient).getProfileById(profileId)

        when: "deposit event is sent"
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)
            Thread.sleep(1000)

        then: "THB_AUTO_CONVERSION task is NOT enqueued"
            def tasks = testTaskHelper.getTasks(TaskType.THB_AUTO_CONVERSION.name(), WkpTwTaskParams.WKP_SUB_TYPE)
            tasks.isEmpty()
    }
}
