package com.transferwise.autotransfer.tasks.processor

import com.fasterxml.jackson.databind.ObjectMapper
import com.transferwise.autotransfer.client.feature.Features
import com.transferwise.autotransfer.client.notification.INotificationServiceClient
import com.transferwise.autotransfer.client.profile.ProfileClient
import com.transferwise.autotransfer.client.profile.ProfileClientException
import com.transferwise.autotransfer.config.ExcessMoneyRefundRule
import com.transferwise.autotransfer.config.GetMoneyHeld
import com.transferwise.autotransfer.config.NearHoldLimit
import com.transferwise.autotransfer.config.notification.restricted.SetExternalAccountOrUseAssetsToRestoreMca
import com.transferwise.autotransfer.config.notification.warning.SetExternalAccountOrUseAssetsNearLimitSgpTemplate
import com.transferwise.autotransfer.infrastructure.service.NotificationLogService
import com.transferwise.autotransfer.infrastructure.service.limits.LimitProvider
import com.transferwise.autotransfer.integration.common.PersonalProfileTestBuilder
import com.transferwise.autotransfer.model.MoneyHeldLimit
import com.transferwise.autotransfer.model.NearHoldLimitCommand
import com.transferwise.autotransfer.persistence.model.NotificationLog
import com.transferwise.autotransfer.utils.TestObjectMapper
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile
import com.transferwise.profile.interfaces.ProfileType
import com.transferwise.tasks.domain.Task
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor
import com.wise.balance.interfaces.vo.MoneyValue
import spock.lang.Specification

import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId

class NearHoldLimitTaskProcessorTest extends Specification {

    private static final BigDecimal LIMIT_AMOUNT = BigDecimal.valueOf(20000L)
    private static final BigDecimal NEAR_LIMIT_AMOUNT = BigDecimal.valueOf(19000L)
    private static final SiteCurrency LIMIT_CURRENCY = SiteCurrency.SGD

    private ObjectMapper mapper = TestObjectMapper.instance
    private NearHoldLimitTaskProcessor processor
    private NearHoldLimit nearHoldLimit = Mock(NearHoldLimit)
    private GetMoneyHeld getMoneyHeld = Mock(GetMoneyHeld)
    private INotificationServiceClient notificationClient = Mock(INotificationServiceClient)
    private ProfileClient profileClient = Mock(ProfileClient)
    private NotificationLogService notificationLogService = Mock(NotificationLogService)
    private Features features = Mock(Features)

    def setup() {
        processor = new NearHoldLimitTaskProcessor(nearHoldLimit, getMoneyHeld, notificationClient, profileClient, notificationLogService, features)
    }

    def "NearHoldLimitTask sends notification when no log is found"() {
        given:
            def profileId = 1L
            def userId = 1L
            def command = new NearHoldLimitCommand(profileId)
            byte[] commandBytes = mapper.writeValueAsBytes(command)
            def task = new Task(type: "NEAR_HOLD_LIMIT", data: commandBytes)
            def maybeMoneyHeldLimit = mockMoneyHeldLimit()
            def maybeNearLimitRefundRule = mockExcessMoneyRefundRule()
            Profile profile = mockSgpProfile(profileId, userId)
        when:
            processor.process(task)
        then:
            1 * profileClient.getProfileById(profileId) >> profile
            1 * nearHoldLimit.getApplicableNearLimitRefundRule(profile) >> maybeNearLimitRefundRule
            1 * getMoneyHeld.getMoneyHeld(profile, true) >> maybeMoneyHeldLimit
            1 * nearHoldLimit.isProfileNearHoldLimit(maybeMoneyHeldLimit, maybeNearLimitRefundRule) >> true
            1 * notificationLogService.getLatestLog(profileId, _ as String) >> Optional.empty()
            1 * features.assignForProfile("NEAR_HOLD_LIMIT_NOTIFICATION_ENABLED", profileId) >> true
            1 * notificationClient.sendNotification(_)
            1 * notificationLogService.log(profile, _ as String) >> Mock(NotificationLog)
    }

    def "NearHoldLimitTask sends no notification when feature is turned off"() {
        given:
            def profileId = 1L
            def userId = 1L
            def command = new NearHoldLimitCommand(profileId)
            byte[] commandBytes = mapper.writeValueAsBytes(command)
            def task = new Task(type: "NEAR_HOLD_LIMIT", data: commandBytes)
            def maybeMoneyHeldLimit = mockMoneyHeldLimit()
            def maybeNearLimitRefundRule = mockExcessMoneyRefundRule()
            Profile profile = mockSgpProfile(profileId, userId)
        when:
            processor.process(task)
        then:
            1 * profileClient.getProfileById(profileId) >> profile
            1 * nearHoldLimit.getApplicableNearLimitRefundRule(profile) >> maybeNearLimitRefundRule
            1 * getMoneyHeld.getMoneyHeld(profile, true) >> maybeMoneyHeldLimit
            1 * nearHoldLimit.isProfileNearHoldLimit(maybeMoneyHeldLimit, maybeNearLimitRefundRule) >> true
            1 * notificationLogService.getLatestLog(profileId, _ as String) >> Optional.empty()
            1 * features.assignForProfile("NEAR_HOLD_LIMIT_NOTIFICATION_ENABLED", profileId) >> false
            0 * notificationClient.sendNotification(_)
            0 * notificationLogService.log(profile, _ as String)
    }

    def "NearHoldLimitTask sends notification when log is more than 1 month old"() {
        given:
            def profileId = 1L
            def userId = 1L
            def command = new NearHoldLimitCommand(profileId)
            byte[] commandBytes = mapper.writeValueAsBytes(command)
            def task = new Task(type: "NEAR_HOLD_LIMIT", data: commandBytes)
            def maybeMoneyHeldLimit = mockMoneyHeldLimit()
            def maybeNearLimitRefundRule = mockExcessMoneyRefundRule()
            Profile profile = mockSgpProfile(profileId, userId)

            def notificationLog = NotificationLog.builder()
                .userId(userId)
                .notificationId("notification-id")
                .notifiedAt(LocalDateTime.now().minusDays(lastNotifiedDaysAgo))
                .build()

        when:
            processor.process(task)
        then:
            1 * profileClient.getProfileById(profileId) >> profile
            1 * nearHoldLimit.getApplicableNearLimitRefundRule(profile) >> maybeNearLimitRefundRule
            1 * getMoneyHeld.getMoneyHeld(profile, true) >> maybeMoneyHeldLimit
            1 * nearHoldLimit.isProfileNearHoldLimit(maybeMoneyHeldLimit, maybeNearLimitRefundRule) >> true
            1 * notificationLogService.getLatestLog(profileId, _ as String) >> Optional.of(notificationLog)
            1 * features.assignForProfile("NEAR_HOLD_LIMIT_NOTIFICATION_ENABLED", profileId) >> true
            numberOfNotifications * notificationClient.sendNotification(_)
            numberOfNotifications * notificationLogService.log(profile, _ as String) >> Mock(NotificationLog)
        where:
            lastNotifiedDaysAgo | numberOfNotifications
            32                  | 1
            20                  | 0
    }

    def "NearHoldLimitTask does not send notification when profile is not near hold limit"() {
        given:
            def profileId = 1L
            def userId = 1L
            def command = new NearHoldLimitCommand(profileId)
            byte[] commandBytes = mapper.writeValueAsBytes(command)
            def task = new Task(type: "NEAR_HOLD_LIMIT", data: commandBytes)
            def maybeMoneyHeldLimit = mockMoneyHeldLimit()
            def maybeNearLimitRefundRule = mockExcessMoneyRefundRule()
            Profile profile = mockSgpProfile(profileId, userId)
        when:
            processor.process(task)
        then:
            1 * profileClient.getProfileById(profileId) >> profile
            1 * nearHoldLimit.getApplicableNearLimitRefundRule(profile) >> maybeNearLimitRefundRule
            1 * getMoneyHeld.getMoneyHeld(profile, true) >> maybeMoneyHeldLimit
            1 * nearHoldLimit.isProfileNearHoldLimit(maybeMoneyHeldLimit, maybeNearLimitRefundRule) >> false
            0 * features.assignForProfile(*_)
            0 * notificationClient.sendNotification(_)
            0 * notificationLogService.log(*_)
    }

    def "NearHoldLimitTask does not send notification when there is no money hold limit"() {
        given:
            def profileId = 1L
            def userId = 1L
            def command = new NearHoldLimitCommand(profileId)
            byte[] commandBytes = mapper.writeValueAsBytes(command)
            def task = new Task(type: "NEAR_HOLD_LIMIT", data: commandBytes)
            Profile profile = mockSgpProfile(profileId, userId)
            def maybeNearLimitRefundRule = mockExcessMoneyRefundRule()
        when:
            processor.process(task)
        then:
            1 * profileClient.getProfileById(profileId) >> profile
            1 * nearHoldLimit.getApplicableNearLimitRefundRule(profile) >> maybeNearLimitRefundRule
            1 * getMoneyHeld.getMoneyHeld(profile, true) >> Optional.empty()
            0 * nearHoldLimit.isProfileNearHoldLimit(*_)
            0 * features.assignForProfile(*_)
            0 * notificationClient.sendNotification(_)
            0 * notificationLogService.log(*_)
    }

    def "NearHoldLimitTask does not send notification when there is no refund rule with near limit config"() {
        given:
            def profileId = 1L
            def userId = 1L
            def command = new NearHoldLimitCommand(profileId)
            byte[] commandBytes = mapper.writeValueAsBytes(command)
            def task = new Task(type: "NEAR_HOLD_LIMIT", data: commandBytes)
            Profile profile = mockSgpProfile(profileId, userId)
        when:
            processor.process(task)
        then:
            1 * profileClient.getProfileById(profileId) >> profile
            1 * nearHoldLimit.getApplicableNearLimitRefundRule(profile) >> Optional.empty()
            0 * getMoneyHeld.getMoneyHeld(profile, true)
            0 * nearHoldLimit.isProfileNearHoldLimit(*_)
            0 * features.assignForProfile(*_)
            0 * notificationClient.sendNotification(_)
            0 * notificationLogService.log(*_)
    }

    def "NearHoldLimitTask handles ProfileClientException when getting profile by id"() {
        given:
            def profileId = 1L
            def command = new NearHoldLimitCommand(profileId)
            byte[] commandBytes = mapper.writeValueAsBytes(command)
            def maybeMoneyHeldLimit = mockMoneyHeldLimit()
            def task = new Task(type: "NEAR_HOLD_LIMIT", data: commandBytes)
        when:
            def result = processor.process(task)
        then:
            1 * profileClient.getProfileById(profileId) >> { throw new ProfileClientException(new Exception()) }
            0 * nearHoldLimit.getApplicableNearLimitRefundRule(_)
            0 * getMoneyHeld.getMoneyHeld(*_)
            0 * nearHoldLimit.isProfileNearHoldLimit(maybeMoneyHeldLimit)
            0 * notificationClient.sendNotification(_)
            0 * features.assignForProfile(*_)
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.COMMIT_AND_RETRY
    }

    def mockExcessMoneyRefundRule() {
        Optional.of(ExcessMoneyRefundRule.builder()
            .profileCountry(Country.SG)
            .profileTypes(Set.of(ProfileType.PERSONAL))
            .refundTime(ExcessMoneyRefundRule.RefundTime.refundAtEodAtTimezone(ZoneId.of("Asia/Singapore")))
            .limitProvider(mockLimitProvider())
            .mcaRestrictedNotificationTemplate(new SetExternalAccountOrUseAssetsToRestoreMca())
            .nearHoldLimitNotificationConfig(mockNearHoldLimitNotificationConfig())
            .build())
    }

    def mockNearHoldLimitNotificationConfig() {
        new ExcessMoneyRefundRule.NearHoldLimitNotificationConfig(
            new SetExternalAccountOrUseAssetsNearLimitSgpTemplate(),
            Duration.ofDays(30),
            BigDecimal.valueOf(0.9d)
        )
    }

    def mockLimitProvider () {
        new LimitProvider() {
            @Override
            SiteCurrency getLimitCurrency() {
                return LIMIT_CURRENCY
            }

            @Override
            BigDecimal getLimitAmount(Profile profile) {
                return LIMIT_AMOUNT
            }

            @Override
            BigDecimal getTargetBalanceAmountAfterExcessRefund(Profile profile) {
                return null
            }
        }
    }

    def mockSgpProfile(Long profileId, Long userId) {
        PersonalProfileTestBuilder
            .aPersonalProfile(profileId)
            .withUserId(userId)
            .withCountryIso2Code("SG")
            .withCountryIso3Code("SGP")
            .build()
    }

    def mockMoneyHeldLimit() {
        Optional.of(new MoneyHeldLimit(
            Optional.of(new MoneyValue(NEAR_LIMIT_AMOUNT, LIMIT_CURRENCY)),
            new MoneyValue(LIMIT_AMOUNT, LIMIT_CURRENCY)
        ))
    }
}
