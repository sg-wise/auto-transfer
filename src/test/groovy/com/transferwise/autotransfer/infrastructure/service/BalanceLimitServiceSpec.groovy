package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.notification.INotificationServiceClient
import com.transferwise.autotransfer.client.profile.ProfileClient
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney
import com.transferwise.autotransfer.model.ExcessMoney
import com.transferwise.autotransfer.model.notification.CreateMessageCommand
import com.transferwise.autotransfer.utils.ExcessMoneyStub
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Address
import com.transferwise.profile.interfaces.BusinessProfile
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.profile.interfaces.ProfileType
import com.wise.balance.interfaces.response.AccountResponse
import com.wise.balance.interfaces.vo.MoneyValue
import spock.lang.Specification
import spock.lang.Unroll

import static com.transferwise.autotransfer.infrastructure.service.ExcessMoneyMockRules.getDefaultTestRuleForJapan
import static com.transferwise.autotransfer.infrastructure.service.ExcessMoneyMockRules.getDefaultTestRuleForSingapore
import static com.transferwise.autotransfer.persistence.model.MCADeactivationLog.activationStatus.ACTIVATE
import static com.transferwise.autotransfer.persistence.model.MCADeactivationLog.activationStatus.DEACTIVATE
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.spy

class BalanceLimitServiceSpec extends Specification {
    private balanceLimitService

    def setup() {
        balanceLimitService = new BalanceLimitService(
            Mock(ProfileClient),
            Mock(BalanceClient),
            Mock(MCADeactivationService),
            Mock(NotificationHandlerService),
            Mock(INotificationServiceClient),
            Mock(MCADeactivationLogService),
            Mock(GetExcessMoney)
        )
    }

    @Unroll
    def "performDeactivationIfEligible deactivates when it's supposed to #profileCountry-#profileType-Balance ACTIVE-Logs ACTIVE/DEACTIVE"() {
        given:
            def profileId = 5
            def address = new Address(1L, "", "", profileCountry.countryISO2code(), "", "", "")
            def profile = profileBuilder.id(profileId).userId(3L).address(address).build()
            def excessMoney = ExcessMoneyStub.build(profile)
            def hasExternalAccount = false

            def command = CreateMessageCommand.builder().id("1231").notificationId("balance-limit-account-restricted").build()
        and:
            AccountResponse accountResponse = AccountResponse.builder().profileId(profileId).active(true).build()
            1 * balanceLimitService.balanceClient.getActiveAccount(profileId) >> Optional.of(accountResponse)
        when:
            balanceLimitService.performDeactivationIfEligible(excessMoney, hasExternalAccount)
        then:
            1 * balanceLimitService.mcaDeactivationService.deactivate(profileId)
            1 * balanceLimitService.mcaDeactivationLogService.log(profileId, DEACTIVATE)
            1 * balanceLimitService.notificationHandlerService.buildNotificationCommandForMcaRestricted(excessMoney, hasExternalAccount) >> command
            1 * balanceLimitService.notificationClient.sendNotification(command)
        where:
            profileCountry | profileBuilder                               | profileType
            Country.SG     | new PersonalProfile.PersonalProfileBuilder() | ProfileType.PERSONAL
            Country.MY     | new PersonalProfile.PersonalProfileBuilder() | ProfileType.PERSONAL
            Country.JP     | new PersonalProfile.PersonalProfileBuilder() | ProfileType.PERSONAL
            Country.JP     | new BusinessProfile.BusinessProfileBuilder() | ProfileType.BUSINESS
    }

    @Unroll
    def "performDeactivationIfEligible does NOT deactivate when it's not supposed to - no exception thrown"() {
        given:
            def profileId = 5
            def address = new Address(1L, "", "", profileCountry.countryISO2code(), "", "", "")
            def profile = profileBuilder.id(profileId).userId(3L).address(address).build()
            def excessMoney = ExcessMoneyStub.build(profile)
            def hasExternalAccount = false
        and:
            if (!balanceActive) {
                AccountResponse accountResponse = AccountResponse.builder().profileId(profileId).active(balanceActive).build()
                1 * balanceLimitService.balanceClient.getActiveAccount(profileId) >> Optional.of(accountResponse)
            } else {
                0 * balanceLimitService.balanceClient.getActiveAccount(_)
            }
        when:
            balanceLimitService.performDeactivationIfEligible(excessMoney, hasExternalAccount)
        then:
            0 * balanceLimitService.mcaDeactivationService.deactivate(profileId)
            0 * balanceLimitService.mcaDeactivationLogService.log(profileId, DEACTIVATE)
            0 * balanceLimitService.notificationHandlerService.buildNotificationCommandForMcaRestricted(excessMoney, hasExternalAccount)
            0 * balanceLimitService.notificationClient.sendNotification(_)

            noExceptionThrown()
        where:
            profileCountry | profileBuilder                               | balanceActive
            Country.SG     | new PersonalProfile.PersonalProfileBuilder() | false
            Country.SG     | new BusinessProfile.BusinessProfileBuilder() | true
            Country.MY     | new BusinessProfile.BusinessProfileBuilder() | true
    }

    @Unroll
    def "mcaActivate calls correct functions when success/fail"() {
        given:
            def profileId = 5L
            def balanceLimitServiceSpy = spy(balanceLimitService)
        and:
            doReturn(shouldMcaActivate).when(balanceLimitServiceSpy).shouldMcaActivate(profileId)
        when:
            balanceLimitServiceSpy.mcaActivate(profileId)
        then:
            if (shouldMcaActivate) {
                1 * balanceLimitService.mcaDeactivationService.activate(profileId)
                1 * balanceLimitService.mcaDeactivationLogService.log(profileId, ACTIVATE)
            } else {
                0 * balanceLimitService.mcaDeactivationService.activate(profileId)
                0 * balanceLimitService.mcaDeactivationLogService.log(profileId, ACTIVATE)
            }
        where:
            shouldMcaActivate | _
            true              | _
            false             | _
    }

    @Unroll
    def "shouldMcaActivate works correctly"() {
        given:
            def profileId = testProfileId
            def address = new Address(1L, "", "", profileCountry.countryISO2code(), "", "", "")
            def profile = profileExists ? profileBuilder.id(profileId).address(address).build() : null
        and:
            balanceLimitService.mcaDeactivationLogService.latestLogIsDeactivate(profileId) >> logIsDeactivated
        and:
            balanceLimitService.profileClient.getProfileById(profileId) >> profile
        and:
            if (accountResponseExists) {
                AccountResponse accountResponse = AccountResponse.builder().profileId(profileId).active(accountResponseActive).build()
                balanceLimitService.balanceClient.getActiveAccount(profileId) >> Optional.of(accountResponse)
            } else {
                balanceLimitService.balanceClient.getActiveAccount(profileId) >> Optional.empty()
            }
        and:
            balanceLimitService.getExcessMoney.exists(profileId) >> hasExcessMoney
        when:
            def check = balanceLimitService.shouldMcaActivate(profileId)
        then:
            assert check == expectedSuccess
        where:
            profileExists | testProfileId | profileCountry | profileBuilder                               | logIsDeactivated | accountResponseExists | accountResponseActive | hasExcessMoney | expectedSuccess
            true          | 5L            | Country.SG     | new PersonalProfile.PersonalProfileBuilder() | true             | true                  | false                 | false          | true
            true          | 5L            | Country.MY     | new PersonalProfile.PersonalProfileBuilder() | true             | true                  | false                 | false          | true
            true          | 5L            | Country.JP     | new PersonalProfile.PersonalProfileBuilder() | true             | true                  | false                 | false          | true
            true          | 5L            | Country.JP     | new BusinessProfile.BusinessProfileBuilder() | true             | true                  | false                 | false          | true
//			// Below are cases where we should not activate
//			// where there is a variation in at least one criteria from the success cases
            false         | 5L            | Country.SG     | new PersonalProfile.PersonalProfileBuilder() | true             | true                  | false                 | false          | false
            false         | null          | Country.SG     | new PersonalProfile.PersonalProfileBuilder() | true             | true                  | false                 | false          | false
            true          | 5L            | Country.SG     | new PersonalProfile.PersonalProfileBuilder() | false            | true                  | false                 | false          | false
            true          | 5L            | Country.SG     | new PersonalProfile.PersonalProfileBuilder() | true             | false                 | false                 | false          | false
            true          | 5L            | Country.SG     | new PersonalProfile.PersonalProfileBuilder() | true             | true                  | true                  | false          | false
            true          | 5L            | Country.SG     | new PersonalProfile.PersonalProfileBuilder() | true             | true                  | false                 | true           | false
//			// Below are cases where a deactivation occurred but the deactivation is not applicable anymore
            true          | 5L            | Country.SG     | new BusinessProfile.BusinessProfileBuilder() | true             | true                  | false                 | false          | true
            true          | 5L            | Country.MY     | new BusinessProfile.BusinessProfileBuilder() | true             | true                  | false                 | true           | true
            true          | 5L            | Country.GB     | new PersonalProfile.PersonalProfileBuilder() | true             | true                  | false                 | true           | true
            true          | 5L            | Country.GB     | new PersonalProfile.PersonalProfileBuilder() | true             | true                  | false                 | false          | true
    }

    def "performDeactivation deactivates profile"() {
        given:
            def profileId = 5L
            def excessMoney = new ExcessMoney(getDefaultTestRuleForSingapore(), new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR), new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD), ProfileFactory.aProfileWithProperties([id: profileId]))
            def command = CreateMessageCommand.builder().id("1231").notificationId("balance-limit-account-restricted").build()
            def hasExternalAccount = true
        when:
            balanceLimitService.performDeactivation(excessMoney, hasExternalAccount)
        then:
            1 * balanceLimitService.mcaDeactivationLogService.log(profileId, DEACTIVATE)
            1 * balanceLimitService.mcaDeactivationService.deactivate(profileId)
            1 * balanceLimitService.notificationHandlerService.buildNotificationCommandForMcaRestricted(excessMoney, hasExternalAccount) >> command
            1 * balanceLimitService.notificationClient.sendNotification(command)
    }

    @Unroll
    def "profileEligibleForshouldDeactivateImmediately identifies profiles correctly for #description"() {
        given:
            def profileId = 5L
            def triggeredRule = isBufferDeactivationConfig ? getDefaultTestRuleForJapan() : getDefaultTestRuleForSingapore()
            def excessMoney = hasExcessMoney ? Optional.of(new ExcessMoney(triggeredRule, new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR), new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD), ProfileFactory.aProfileWithProperties([id: profileId]))) : Optional.empty()
            def accountResponse = isBalancePresent ? Optional.of(AccountResponse.builder().profileId(profileId).active(isBalanceActive).build()) : Optional.empty()
        when:
            def actualResult = balanceLimitService.profileEligibleForshouldDeactivateImmediately(profileId)
        then:
            balanceLimitService.balanceClient.getActiveAccount(profileId) >> accountResponse
            balanceLimitService.mcaDeactivationLogService.latestLogIsDeactivate(profileId) >> isLatestLogDeactive
            balanceLimitService.getExcessMoney.execute(profileId) >> excessMoney
            actualResult == expectedResult
        where:
            isBalancePresent | isBalanceActive | isLatestLogDeactive | hasExcessMoney | isBufferDeactivationConfig || expectedResult || description
            true             | false           | true                | true           | false                      || true           || "happy case for immediate deactivation"
            true             | false           | true                | true           | true                       || false          || "is config that requires buffer before deactivation"
            true             | false           | true                | false          | false                      || false          || "profile is not in breach currently"
            true             | false           | false               | true           | false                      || false          || "profile not deactivated by auto-transfer for breach of limit"
            true             | true            | true                | true           | false                      || false          || "profile not deactivated"
            false            | true            | true                | true           | false                      || false          || "no balance presnet"
    }
}
