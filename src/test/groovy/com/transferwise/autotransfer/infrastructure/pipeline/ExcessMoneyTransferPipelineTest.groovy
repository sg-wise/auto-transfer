package com.transferwise.autotransfer.infrastructure.pipeline

import com.transferwise.account.interfaces.v2.Account
import com.transferwise.autotransfer.model.Transfer
import com.transferwise.autotransfer.client.accountdetails.RestAccountDetailsClient
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.payin.RestPayinServiceClient
import com.transferwise.autotransfer.client.payin.SessionBalanceFundingToggle
import com.transferwise.autotransfer.client.profile.ProfileClient
import com.transferwise.autotransfer.client.quote.QuoteClient
import com.transferwise.autotransfer.client.transfer.RestPublicPublicTransferClient
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.infrastructure.service.excessmoney.ExcessMoneyTransferService
import com.transferwise.autotransfer.model.ExcessMoney
import com.transferwise.autotransfer.model.ExcessMoneyTransfer
import com.transferwise.autotransfer.service.messaging.notification.NotificationService
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.util.SystemOptions
import com.transferwise.common.systemoption.domain.ISystemOptionService
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.autotransfer.utils.SimpleRateImpl
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.AssociatedUser
import com.transferwise.profile.interfaces.BusinessProfile
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.profile.interfaces.Profile
import com.transferwise.publictransfer.api.TransferAttribute
import com.transferwise.tasks.TaskDataSerializer
import com.transferwise.tasks.TasksService
import com.transferwise.transfer.api.entity.enums.TransferAttributeType
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue
import com.wise.balance.interfaces.vo.MoneyValue
import ee.tw.rate.core.SimpleRateClient
import java.math.MathContext
import java.time.LocalDateTime
import spock.lang.Specification
import spock.lang.Unroll
import static com.transferwise.autotransfer.factory.QuoteResponseFactory.aQuoteResponse
import static com.transferwise.autotransfer.infrastructure.service.ExcessMoneyMockRules.getDefaultTestRuleForSingapore
import static com.transferwise.autotransfer.infrastructure.service.ExcessMoneyMockRules.getDefaultTestRuleForMalaysia

class ExcessMoneyTransferPipelineTest extends Specification {

    private static final String NOT_BYPASS_CLIENT_ID = "abc"
    private static final String BYPASS_CLIENT_ID = "tigerbrokers-cards"

    ExcessMoneyTransferPipeline excessMoneyTransferPipeline

    def setup() {
        excessMoneyTransferPipeline = new ExcessMoneyTransferPipeline()
        excessMoneyTransferPipeline.excessMoneyTransferService = Mock(ExcessMoneyTransferService)
        excessMoneyTransferPipeline.notificationService = Mock(NotificationService)
        excessMoneyTransferPipeline.accountDetailsClient = Mock(RestAccountDetailsClient)
        excessMoneyTransferPipeline.balanceClient = Mock(BalanceClient)
        excessMoneyTransferPipeline.rateClient = Mock(SimpleRateClient)
        excessMoneyTransferPipeline.quoteClient = Mock(QuoteClient)
        excessMoneyTransferPipeline.profileClient = Mock(ProfileClient)
        excessMoneyTransferPipeline.publicTransferClient = Mock(RestPublicPublicTransferClient)
        excessMoneyTransferPipeline.payinServiceClient = Mock(RestPayinServiceClient)
        excessMoneyTransferPipeline.sessionBalanceFundingToggle = Mock(SessionBalanceFundingToggle)
        excessMoneyTransferPipeline.tasksService = Mock(TasksService)
        excessMoneyTransferPipeline.taskDataSerializer = Mock(TaskDataSerializer)
        excessMoneyTransferPipeline.systemOptionService = Mock(ISystemOptionService)
        excessMoneyTransferPipeline.systemOptionService.getBooleanValue(SystemOptions.ENABLE_SG_HOLD_LIMIT_REMEDIATION, true) >> true
    }

    def "does not transfer Singapore excess money when the option is disabled"() {
        given:
            def profileId = 20L
            def excessMoney = new ExcessMoney(getDefaultTestRuleForSingapore(),
                new MoneyValue(100G, SiteCurrency.SGD), new MoneyValue(100G, SiteCurrency.SGD),
                ProfileFactory.aProfileWithProperties(id: profileId))
            def transfer = new ExcessMoneyTransfer(excessMoney, null, 10L)

        when:
            excessMoneyTransferPipeline.process(profileId, profileId, SiteCurrency.SGD, UUID.randomUUID(), 1L)

        then:
            1 * excessMoneyTransferPipeline.excessMoneyTransferService.getExcessMoneyTransfer(profileId, SiteCurrency.SGD) >> Optional.of(transfer)
            1 * excessMoneyTransferPipeline.systemOptionService.getBooleanValue(SystemOptions.ENABLE_SG_HOLD_LIMIT_REMEDIATION, true) >> false
            0 * excessMoneyTransferPipeline.accountDetailsClient._
            0 * excessMoneyTransferPipeline.tasksService._
    }

    def "the Singapore option does not stop Malaysian excess-money processing"() {
        given:
            def profileId = 20L
            def excessMoney = new ExcessMoney(getDefaultTestRuleForMalaysia(),
                new MoneyValue(100G, SiteCurrency.MYR), new MoneyValue(100G, SiteCurrency.MYR),
                ProfileFactory.aProfileWithProperties(id: profileId))
            def transfer = new ExcessMoneyTransfer(excessMoney, null, null)

        when:
            excessMoneyTransferPipeline.process(profileId, profileId, SiteCurrency.MYR, UUID.randomUUID(), 1L)

        then:
            1 * excessMoneyTransferPipeline.excessMoneyTransferService.getExcessMoneyTransfer(profileId, SiteCurrency.MYR) >> Optional.of(transfer)
            0 * excessMoneyTransferPipeline.systemOptionService._
            1 * excessMoneyTransferPipeline.notificationService.notify(_ as String)
    }

    def "excess money transfer pipeline skips profiles without excess money"() {
        given:
            def profileId = 10L
            def excessMoneyProfileId = 20L
            def depositCurrency = SiteCurrency.SGD
            def processingTriesCount = 1L
        when:
            excessMoneyTransferPipeline.process(profileId, excessMoneyProfileId, depositCurrency, UUID.randomUUID(), processingTriesCount)
        then:
            1 * excessMoneyTransferPipeline.excessMoneyTransferService.getExcessMoneyTransfer(profileId, depositCurrency) >> Optional.empty()
            0 * excessMoneyTransferPipeline.accountDetailsClient.getAccount(_)
            0 * excessMoneyTransferPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.EXCESS_MONEY_TRANSFER_CHECK.name()) })
            0 * excessMoneyTransferPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.EXCESS_MONEY_TRANSFER_FAILED.name()) })
    }

    def "excess money transfer pipeline creates the transfer when needed with session funding #sessionFunding"() {
        given:
            def profileId = 10L
            def excessMoneyProfileId = 20L
            def depositCurrency = SiteCurrency.USD
            def processingTriesCount = 1L
            def sessionId = UUID.randomUUID().toString()
            UUID uniqueTransferId = UUID.randomUUID()
            Profile profile = new PersonalProfile(
                id: excessMoneyProfileId,
                userId: 2L
            )
            QuoteClient.QuoteResponse quote = aQuoteResponse(
                "quote-1",
                excessMoneyProfileId,
                new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR),
                new MoneyValue(BigDecimal.valueOf(11), SiteCurrency.USD),
                BigDecimal.ONE
            )
            Long recipientId = 10L
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                userProfileId: excessMoneyProfileId,
                recipientId: recipientId)
            ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
                new ExcessMoney(getDefaultTestRuleForSingapore(), new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR), new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD), ProfileFactory.aProfileWithProperties([id: excessMoneyProfileId])),
                excessMoneyAccountModel,
                recipientId)

            def balanceValues = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(4000), SiteCurrency.EUR, true, true),
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(3000), SiteCurrency.USD, true, true)]
        when:
            excessMoneyTransferPipeline.process(profileId, excessMoneyProfileId, depositCurrency, uniqueTransferId, processingTriesCount)
        then:
            1 * excessMoneyTransferPipeline.excessMoneyTransferService.getExcessMoneyTransfer(profileId, depositCurrency) >> Optional.of(excessMoneyTransfer)
            1 * excessMoneyTransferPipeline.accountDetailsClient.getAccount(recipientId) >> new Account(
                id: 1L,
                creatorId: 2L,
                country: "US",
                currency: SiteCurrency.USD
            )
            1 * excessMoneyTransferPipeline.profileClient.getProfileById(excessMoneyProfileId) >> profile
            1 * excessMoneyTransferPipeline.quoteClient.newQuote(
                SiteCurrency.EUR,
                SiteCurrency.USD,
                BigDecimal.TEN,
                profile,
                QuoteClient.ConfigurationOverrides.withOverrides()
            ) >> quote
            1 * excessMoneyTransferPipeline.balanceClient.getProfileBalances(*_) >> balanceValues
            1 * excessMoneyTransferPipeline.publicTransferClient.createTransfer(*_) >> { arguments ->
                assert arguments[0] == quote
                assert arguments[1] == recipientId
                assert arguments[2] == profile.getUserId()
                List<TransferAttribute> attributes = arguments[5]
                assert attributes.size() == 2
                assert attributes.stream().anyMatch({ it -> it.type == TransferAttributeType.INITIATION_FLOW.name() && it.value == TransferAttributeValue.EXCESS_BALANCE_REFUND.name() })
                assert attributes.stream().anyMatch({ it -> it.type == TransferAttributeType.USER_CANCELLATION.name() && it.value == TransferAttributeValue.FORBIDDEN.name() })
                assert arguments[6] == uniqueTransferId
                Transfer.builder().id(100L).payinSessionId(sessionId).build()
            }
            1 * excessMoneyTransferPipeline.sessionBalanceFundingToggle.isEnabled(excessMoneyProfileId) >> sessionFunding
            (sessionFunding ? 0 : 1) * excessMoneyTransferPipeline.payinServiceClient.makePayment({
                it.transferId == 100L && it.profileId == excessMoneyProfileId && it.payinSessionId == sessionId
            })
            (sessionFunding ? 1 : 0) * excessMoneyTransferPipeline.payinServiceClient.processBalancePayin({
                it.transferId == 100L && it.profileId == excessMoneyProfileId && it.payinSessionId == sessionId
            })
            1 * excessMoneyTransferPipeline.notificationService.notify(_)
            1 * excessMoneyTransferPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.EXCESS_MONEY_TRANSFER_CHECK.name()) })
            0 * excessMoneyTransferPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.EXCESS_MONEY_TRANSFER_FAILED.name()) })

        where:
            sessionFunding << [false, true]
    }

    @Unroll
    def "excess money transfer pipeline schedules EXCESS_MONEY_TRANSFER_CHECK / EXCESS_MONEY_TRANSFER_FAILED tasks correctly"() {
        given:
            def profileId = 10L
            def excessMoneyProfileId = 20L
            def depositCurrency = SiteCurrency.USD
            UUID uniqueTransferId = UUID.randomUUID()
            Long recipientId = 10L
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                userProfileId: excessMoneyProfileId,
                recipientId: recipientId)
            ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
                new ExcessMoney(getDefaultTestRuleForSingapore(), new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR), new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD), ProfileFactory.aProfileWithProperties([id: excessMoneyProfileId])),
                excessMoneyAccountModel,
                recipientId)
        when:
            excessMoneyTransferPipeline.process(profileId, excessMoneyProfileId, depositCurrency, uniqueTransferId, processingTriesCount)
        then:
            1 * excessMoneyTransferPipeline.excessMoneyTransferService.getExcessMoneyTransfer(profileId, depositCurrency) >> Optional.of(excessMoneyTransfer)
            1 * excessMoneyTransferPipeline.accountDetailsClient.getAccount(recipientId) >> { throw new RuntimeException() }
            thrown RuntimeException
            transferCheckTaskTriggered * excessMoneyTransferPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.EXCESS_MONEY_TRANSFER_CHECK.name()) })
            transferFailedTaskTriggered * excessMoneyTransferPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.EXCESS_MONEY_TRANSFER_FAILED.name()) })
        where:
            processingTriesCount || transferCheckTaskTriggered | transferFailedTaskTriggered
            1L                   || 0                          | 0
            2L                   || 0                          | 1
    }

    def "excess money is transferred using partner client id hardcoded currency"() {
        given:
            def profileId = 10L
            def excessMoneyProfileId = 20L
            def depositCurrency = SiteCurrency.USD
            def processingTriesCount = 1L
            String creatorClientId = "tigerbrokers-cards"
            UUID uniqueTransferId = UUID.randomUUID()
            Profile profile = new PersonalProfile(
                id: excessMoneyProfileId,
                creatorClientId: creatorClientId,
                userId: 2L
            )
            Long recipientId = 10L
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                userProfileId: excessMoneyProfileId,
                recipientId: recipientId)
            ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
                new ExcessMoney(getDefaultTestRuleForSingapore(), new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.EUR), new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD), ProfileFactory.aProfileWithProperties([id: excessMoneyProfileId, creatorClientId: creatorClientId])),
                excessMoneyAccountModel,
                recipientId)
            QuoteClient.QuoteResponse sgdQuote = aQuoteResponse(
                "quote-1",
                excessMoneyProfileId,
                new MoneyValue(BigDecimal.valueOf(1000).divide(0.7, MathContext.DECIMAL32), SiteCurrency.EUR),
                new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.SGD),
                BigDecimal.TEN
            )
            QuoteClient.QuoteResponse usdQuote = aQuoteResponse(
                "quote-1",
                excessMoneyProfileId,
                new MoneyValue(BigDecimal.valueOf(1000).divide(0.7, MathContext.DECIMAL32), SiteCurrency.EUR),
                new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.USD),
                BigDecimal.TEN
            )

            def balanceValues = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(5), SiteCurrency.EUR, true, true),
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(5000), SiteCurrency.USD, true, true),
            ]

        when:
            excessMoneyTransferPipeline.process(profileId, excessMoneyProfileId, depositCurrency, uniqueTransferId, processingTriesCount)
        then:
            1 * excessMoneyTransferPipeline.excessMoneyTransferService.getExcessMoneyTransfer(profileId, depositCurrency) >> Optional.of(excessMoneyTransfer)
            1 * excessMoneyTransferPipeline.accountDetailsClient.getAccount(recipientId) >> new Account(
                id: 1L,
                creatorId: 2L,
                currency: SiteCurrency.USD,
            )
            1 * excessMoneyTransferPipeline.profileClient.getProfileById(excessMoneyProfileId) >> profile
            1 * excessMoneyTransferPipeline.quoteClient.newQuote(*_) >> {
                args ->
                    assert args[0].equals(SiteCurrency.EUR)
                    assert args[1].equals(SiteCurrency.SGD)
                    assert excessMoneyTransfer.excessMoney.excessAmount.getValue().compareTo(args[2]) == 0
                    return sgdQuote
            }
            1 * excessMoneyTransferPipeline.rateClient.getRate(SiteCurrency.EUR, SiteCurrency.EUR) >> new SimpleRateImpl(1.0)
            1 * excessMoneyTransferPipeline.rateClient.getRate(SiteCurrency.USD, SiteCurrency.EUR) >> new SimpleRateImpl(1.0)
            1 * excessMoneyTransferPipeline.quoteClient.newQuote(*_) >> {
                args ->
                    assert args[0].equals(SiteCurrency.USD)
                    assert args[1].equals(SiteCurrency.SGD)
                    assert excessMoneyTransfer.excessMoney.excessAmount.getValue().compareTo(args[2]) == 0
                    return usdQuote
            }
            1 * excessMoneyTransferPipeline.balanceClient.getProfileBalances(*_) >> balanceValues
            1 * excessMoneyTransferPipeline.publicTransferClient.createTransfer(*_) >> { arguments ->
                assert arguments[0] == usdQuote
                assert arguments[1] == recipientId
                assert arguments[2] == profile.getUserId()
                List<TransferAttribute> attributes = arguments[5]
                assert attributes.size() == 2
                assert attributes.stream().anyMatch({ it -> it.type == TransferAttributeType.INITIATION_FLOW.name() && it.value == TransferAttributeValue.EXCESS_BALANCE_REFUND.name() })
                assert attributes.stream().anyMatch({ it -> it.type == TransferAttributeType.USER_CANCELLATION.name() && it.value == TransferAttributeValue.FORBIDDEN.name() })
                assert arguments[6] == uniqueTransferId
                Transfer.builder().id(100L).build()
            }
            1 * excessMoneyTransferPipeline.payinServiceClient.makePayment({ it.transferId == 100L })
            1 * excessMoneyTransferPipeline.notificationService.notify(_)
            1 * excessMoneyTransferPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.EXCESS_MONEY_TRANSFER_CHECK.name()) })
            0 * excessMoneyTransferPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.EXCESS_MONEY_TRANSFER_FAILED.name()) })
    }

    def "excess money transfer pipeline doesn't use more than the available balance"() {
        given:
            def profileId = 10L
            def excessMoneyProfileId = 20L
            def depositCurrency = SiteCurrency.USD
            def processingTriesCount = 1L
            UUID uniqueTransferId = UUID.randomUUID()
            Profile profile = new PersonalProfile(
                id: excessMoneyProfileId,
                userId: 2L
            )
            Long recipientId = 10L
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                userProfileId: excessMoneyProfileId,
                recipientId: recipientId)
            ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
                new ExcessMoney(getDefaultTestRuleForSingapore(), new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.EUR), new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.SGD), ProfileFactory.aProfileWithProperties([id: excessMoneyProfileId])),
                excessMoneyAccountModel,
                recipientId)
            QuoteClient.QuoteResponse quote = aQuoteResponse(
                "quote-1",
                excessMoneyProfileId,
                excessMoneyTransfer.getExcessMoney().getExcessAmount(),
                new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.USD),
                BigDecimal.TEN
            )

            def balanceValues = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(100), SiteCurrency.EUR, true, true),
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(5), SiteCurrency.USD, true, true),
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(50000), SiteCurrency.SGD, true, true, true),
            ]
        when:
            excessMoneyTransferPipeline.process(profileId, excessMoneyProfileId, depositCurrency, uniqueTransferId, processingTriesCount)
        then:
            1 * excessMoneyTransferPipeline.excessMoneyTransferService.getExcessMoneyTransfer(profileId, depositCurrency) >> Optional.of(excessMoneyTransfer)
            1 * excessMoneyTransferPipeline.accountDetailsClient.getAccount(recipientId) >> new Account(
                id: 1L,
                creatorId: 2L,
                country: "US",
                currency: SiteCurrency.USD
            )
            1 * excessMoneyTransferPipeline.profileClient.getProfileById(excessMoneyProfileId) >> profile
            1 * excessMoneyTransferPipeline.quoteClient.newQuote(
                excessMoneyTransfer.getExcessMoney().getExcessAmount().getCurrency(),
                SiteCurrency.USD,
                excessMoneyTransfer.getExcessMoney().getExcessAmount().getValue(),
                profile,
                QuoteClient.ConfigurationOverrides.withOverrides()
            ) >> quote
            1 * excessMoneyTransferPipeline.balanceClient.getProfileBalances(*_) >> balanceValues
            1 * excessMoneyTransferPipeline.rateClient.getRate(SiteCurrency.EUR, SiteCurrency.EUR) >> new SimpleRateImpl(1.0)
            1 * excessMoneyTransferPipeline.rateClient.getRate(SiteCurrency.USD, SiteCurrency.EUR) >> new SimpleRateImpl(1.0)
            0 * excessMoneyTransferPipeline.rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR) >> new SimpleRateImpl(1.0)
            1 * excessMoneyTransferPipeline.quoteClient.newQuote(
                SiteCurrency.EUR,
                SiteCurrency.USD,
                BigDecimal.valueOf(1000),
                profile,
                QuoteClient.ConfigurationOverrides.withOverrides()
            ) >> quote
            1 * excessMoneyTransferPipeline.quoteClient.newQuote(
                excessMoneyTransfer.getExcessMoney().getExcessAmount().getCurrency(),
                SiteCurrency.USD,
                BigDecimal.valueOf(90),
                profile,
                QuoteClient.ConfigurationOverrides.withOverrides()
            ) >> quote
            1 * excessMoneyTransferPipeline.publicTransferClient.createTransfer(*_) >> { arguments ->
                assert arguments[0] == quote
                assert arguments[1] == recipientId
                assert arguments[2] == profile.getUserId()
                List<TransferAttribute> attributes = arguments[5]
                assert attributes.size() == 2
                assert attributes.stream().anyMatch({ it -> it.type == TransferAttributeType.INITIATION_FLOW.name() && it.value == TransferAttributeValue.EXCESS_BALANCE_REFUND.name() })
                assert attributes.stream().anyMatch({ it -> it.type == TransferAttributeType.USER_CANCELLATION.name() && it.value == TransferAttributeValue.FORBIDDEN.name() })
                assert arguments[6] == uniqueTransferId
                Transfer.builder().id(100L).build()
            }
            1 * excessMoneyTransferPipeline.payinServiceClient.makePayment({ it.transferId == 100L })
            1 * excessMoneyTransferPipeline.notificationService.notify(_)
            1 * excessMoneyTransferPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.EXCESS_MONEY_TRANSFER_CHECK.name()) })
            0 * excessMoneyTransferPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.EXCESS_MONEY_TRANSFER_FAILED.name()) })
    }

    def "excess money transfer pipeline uses the currency with the largest non-invested balance"() {
        given:
            def profileId = 10L
            def excessMoneyProfileId = 20L
            def depositCurrency = SiteCurrency.USD
            def processingTriesCount = 1L
            UUID uniqueTransferId = UUID.randomUUID()
            Profile profile = new PersonalProfile(
                id: excessMoneyProfileId,
                userId: 2L
            )
            Long recipientId = 10L
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                userProfileId: excessMoneyProfileId,
                recipientId: recipientId)
            ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
                new ExcessMoney(getDefaultTestRuleForSingapore(), new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.EUR), new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.SGD), ProfileFactory.aProfileWithProperties([id: excessMoneyProfileId])),
                excessMoneyAccountModel,
                recipientId)
            QuoteClient.QuoteResponse eurQuote = aQuoteResponse(
                "quote-1",
                excessMoneyProfileId,
                excessMoneyTransfer.getExcessMoney().getExcessAmount(),
                new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.USD),
                BigDecimal.TEN
            )
            QuoteClient.QuoteResponse usdQuote = aQuoteResponse(
                "quote-2",
                profileId,
                new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.USD),
                new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.USD),
                BigDecimal.TEN
            )

            def balanceValues = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(100), SiteCurrency.EUR, true, true),
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(10000), SiteCurrency.USD, true, true),
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(15000), SiteCurrency.SGD, true, true, true)
            ]

        when:
            excessMoneyTransferPipeline.process(profileId, excessMoneyProfileId, depositCurrency, uniqueTransferId, processingTriesCount)
        then:
            1 * excessMoneyTransferPipeline.excessMoneyTransferService.getExcessMoneyTransfer(profileId, depositCurrency) >> Optional.of(excessMoneyTransfer)
            1 * excessMoneyTransferPipeline.accountDetailsClient.getAccount(recipientId) >> new Account(
                id: 1L,
                creatorId: 2L,
                country: "US",
                currency: SiteCurrency.USD
            )
            1 * excessMoneyTransferPipeline.profileClient.getProfileById(excessMoneyProfileId) >> profile
            1 * excessMoneyTransferPipeline.quoteClient.newQuote(
                excessMoneyTransfer.getExcessMoney().getExcessAmount().getCurrency(),
                SiteCurrency.USD,
                excessMoneyTransfer.getExcessMoney().getExcessAmount().getValue(),
                profile,
                QuoteClient.ConfigurationOverrides.withOverrides()
            ) >> eurQuote
            1 * excessMoneyTransferPipeline.balanceClient.getProfileBalances(*_) >> balanceValues
            1 * excessMoneyTransferPipeline.rateClient.getRate(SiteCurrency.EUR, SiteCurrency.EUR) >> new SimpleRateImpl(1.0)
            1 * excessMoneyTransferPipeline.rateClient.getRate(SiteCurrency.USD, SiteCurrency.EUR) >> new SimpleRateImpl(1.0)
            0 * excessMoneyTransferPipeline.rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR) >> new SimpleRateImpl(1.0)
            1 * excessMoneyTransferPipeline.quoteClient.newQuote(
                SiteCurrency.USD,
                SiteCurrency.USD,
                BigDecimal.valueOf(1000),
                profile,
                QuoteClient.ConfigurationOverrides.withOverrides()
            ) >> usdQuote
            1 * excessMoneyTransferPipeline.publicTransferClient.createTransfer(*_) >> { arguments ->
                assert arguments[0] == usdQuote
                assert arguments[1] == recipientId
                assert arguments[2] == profile.getUserId()
                List<TransferAttribute> attributes = arguments[5]
                assert attributes.size() == 2
                assert attributes.stream().anyMatch({ it -> it.type == TransferAttributeType.INITIATION_FLOW.name() && it.value == TransferAttributeValue.EXCESS_BALANCE_REFUND.name() })
                assert attributes.stream().anyMatch({ it -> it.type == TransferAttributeType.USER_CANCELLATION.name() && it.value == TransferAttributeValue.FORBIDDEN.name() })
                assert arguments[6] == uniqueTransferId
                Transfer.builder().id(100L).build()
            }
            1 * excessMoneyTransferPipeline.payinServiceClient.makePayment({ it.transferId == 100L })
            1 * excessMoneyTransferPipeline.notificationService.notify(_)
            1 * excessMoneyTransferPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.EXCESS_MONEY_TRANSFER_CHECK.name()) })
            0 * excessMoneyTransferPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.EXCESS_MONEY_TRANSFER_FAILED.name()) })
    }

    def "excess money transfer pipeline uses the currency with the smallest fee"() {
        given:
            def profileId = 10L
            def excessMoneyProfileId = 20L
            def depositCurrency = SiteCurrency.USD
            def processingTriesCount = 1L
            UUID uniqueTransferId = UUID.randomUUID()
            Profile profile = new PersonalProfile(
                id: excessMoneyProfileId,
                userId: 2L
            )
            Long recipientId = 10L
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                userProfileId: excessMoneyProfileId,
                recipientId: recipientId)
            ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
                new ExcessMoney(getDefaultTestRuleForSingapore(), new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.EUR), new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.SGD), ProfileFactory.aProfileWithProperties([id: excessMoneyProfileId])),
                excessMoneyAccountModel,
                recipientId)
            QuoteClient.QuoteResponse eurQuote = aQuoteResponse(
                "quote-1",
                profileId,
                excessMoneyTransfer.getExcessMoney().getExcessAmount(),
                new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.USD),
                BigDecimal.TEN
            )
            QuoteClient.QuoteResponse sgdQuote = aQuoteResponse(
                "quote-2",
                profileId,
                new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.SGD),
                new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.USD),
                BigDecimal.TEN
            )
            QuoteClient.QuoteResponse usdQuote = aQuoteResponse(
                "quote-3",
                profileId,
                new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.USD),
                new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.USD),
                BigDecimal.valueOf(5)
            )

            def balanceValues = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(10000), SiteCurrency.SGD, true, true),
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(6000), SiteCurrency.USD, true, true),
            ]

        when:
            excessMoneyTransferPipeline.process(profileId, excessMoneyProfileId, depositCurrency, uniqueTransferId, processingTriesCount)
        then:
            1 * excessMoneyTransferPipeline.excessMoneyTransferService.getExcessMoneyTransfer(profileId, depositCurrency) >> Optional.of(excessMoneyTransfer)
            1 * excessMoneyTransferPipeline.accountDetailsClient.getAccount(recipientId) >> new Account(
                id: 1L,
                creatorId: 2L,
                country: "US",
                currency: SiteCurrency.USD
            )
            1 * excessMoneyTransferPipeline.profileClient.getProfileById(excessMoneyProfileId) >> profile
            1 * excessMoneyTransferPipeline.quoteClient.newQuote(
                excessMoneyTransfer.getExcessMoney().getExcessAmount().getCurrency(),
                SiteCurrency.USD,
                excessMoneyTransfer.getExcessMoney().getExcessAmount().getValue(),
                profile,
                QuoteClient.ConfigurationOverrides.withOverrides()
            ) >> eurQuote
            1 * excessMoneyTransferPipeline.balanceClient.getProfileBalances(*_) >> balanceValues
            1 * excessMoneyTransferPipeline.rateClient.getRate(SiteCurrency.USD, SiteCurrency.EUR) >> new SimpleRateImpl(1.0)
            1 * excessMoneyTransferPipeline.rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR) >> new SimpleRateImpl(1.0)
            1 * excessMoneyTransferPipeline.quoteClient.newQuote(
                SiteCurrency.USD,
                SiteCurrency.USD,
                BigDecimal.valueOf(1000),
                profile,
                QuoteClient.ConfigurationOverrides.withOverrides()
            ) >> usdQuote
            1 * excessMoneyTransferPipeline.quoteClient.newQuote(
                SiteCurrency.SGD,
                SiteCurrency.USD,
                BigDecimal.valueOf(1000),
                profile,
                QuoteClient.ConfigurationOverrides.withOverrides()
            ) >> sgdQuote
            1 * excessMoneyTransferPipeline.publicTransferClient.createTransfer(*_) >> { arguments ->
                assert arguments[0] == usdQuote
                assert arguments[1] == recipientId
                assert arguments[2] == profile.getUserId()
                List<TransferAttribute> attributes = arguments[5]
                assert attributes.size() == 2
                assert attributes.stream().anyMatch({ it -> it.type == TransferAttributeType.INITIATION_FLOW.name() && it.value == TransferAttributeValue.EXCESS_BALANCE_REFUND.name() })
                assert attributes.stream().anyMatch({ it -> it.type == TransferAttributeType.USER_CANCELLATION.name() && it.value == TransferAttributeValue.FORBIDDEN.name() })
                assert arguments[6] == uniqueTransferId
                Transfer.builder().id(100L).build()
            }
            1 * excessMoneyTransferPipeline.payinServiceClient.makePayment({ it.transferId == 100L })
            1 * excessMoneyTransferPipeline.notificationService.notify(_)
            1 * excessMoneyTransferPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.EXCESS_MONEY_TRANSFER_CHECK.name()) })
            0 * excessMoneyTransferPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.EXCESS_MONEY_TRANSFER_FAILED.name()) })
    }

    def "excess money transfer pipeline rounds numbers with an infinite number of decimals"() {
        given:
            def profileId = 10L
            def excessMoneyProfileId = 20L
            def depositCurrency = SiteCurrency.USD
            def processingTriesCount = 1L
            UUID uniqueTransferId = UUID.randomUUID()
            Profile profile = new PersonalProfile(
                id: excessMoneyProfileId,
                userId: 2L
            )
            Long recipientId = 10L
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                userProfileId: profileId,
                recipientId: recipientId)
            ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
                new ExcessMoney(getDefaultTestRuleForSingapore(), new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.EUR), new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.SGD), ProfileFactory.aProfileWithProperties([id: excessMoneyProfileId])),
                excessMoneyAccountModel,
                recipientId)
            QuoteClient.QuoteResponse eurQuote = aQuoteResponse(
                "quote-1",
                excessMoneyProfileId,
                excessMoneyTransfer.getExcessMoney().getExcessAmount(),
                new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.USD),
                BigDecimal.TEN
            )
            QuoteClient.QuoteResponse sgdQuote = aQuoteResponse(
                "quote-2",
                excessMoneyProfileId,
                new MoneyValue(BigDecimal.valueOf(1000).divide(0.7, MathContext.DECIMAL32), SiteCurrency.SGD),
                new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.USD),
                BigDecimal.TEN
            )

            def balanceValues = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(6000), SiteCurrency.SGD, true, true),
            ]
        when:
            excessMoneyTransferPipeline.process(profileId, excessMoneyProfileId, depositCurrency, uniqueTransferId, processingTriesCount)
        then:
            1 * excessMoneyTransferPipeline.excessMoneyTransferService.getExcessMoneyTransfer(profileId, depositCurrency) >> Optional.of(excessMoneyTransfer)
            1 * excessMoneyTransferPipeline.accountDetailsClient.getAccount(recipientId) >> new Account(
                id: 1L,
                creatorId: 2L,
                country: "US",
                currency: SiteCurrency.USD
            )
            1 * excessMoneyTransferPipeline.profileClient.getProfileById(excessMoneyProfileId) >> profile
            1 * excessMoneyTransferPipeline.quoteClient.newQuote(
                excessMoneyTransfer.getExcessMoney().getExcessAmount().getCurrency(),
                SiteCurrency.USD,
                excessMoneyTransfer.getExcessMoney().getExcessAmount().getValue(),
                profile,
                QuoteClient.ConfigurationOverrides.withOverrides()
            ) >> eurQuote
            1 * excessMoneyTransferPipeline.balanceClient.getProfileBalances(*_) >> balanceValues
            1 * excessMoneyTransferPipeline.rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR) >> new SimpleRateImpl(0.7)
            1 * excessMoneyTransferPipeline.quoteClient.newQuote(
                SiteCurrency.SGD,
                SiteCurrency.USD,
                BigDecimal.valueOf(1000).divide(0.7, MathContext.DECIMAL32),
                profile,
                QuoteClient.ConfigurationOverrides.withOverrides()
            ) >> sgdQuote
            1 * excessMoneyTransferPipeline.publicTransferClient.createTransfer(*_) >> { arguments ->
                assert arguments[0] == sgdQuote
                assert arguments[1] == recipientId
                assert arguments[2] == profile.getUserId()
                List<TransferAttribute> attributes = arguments[5]
                assert attributes.size() == 2
                assert attributes.stream().anyMatch({ it -> it.type == TransferAttributeType.INITIATION_FLOW.name() && it.value == TransferAttributeValue.EXCESS_BALANCE_REFUND.name() })
                assert attributes.stream().anyMatch({ it -> it.type == TransferAttributeType.USER_CANCELLATION.name() && it.value == TransferAttributeValue.FORBIDDEN.name() })
                assert arguments[6] == uniqueTransferId
                Transfer.builder().id(100L).build()
            }
            1 * excessMoneyTransferPipeline.payinServiceClient.makePayment({ it.transferId == 100L })
            1 * excessMoneyTransferPipeline.notificationService.notify(_)
            1 * excessMoneyTransferPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.EXCESS_MONEY_TRANSFER_CHECK.name()) })
            0 * excessMoneyTransferPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.EXCESS_MONEY_TRANSFER_FAILED.name()) })
    }

    def "excess money transfer pipeline skips transfer if profile does not have excess money anymore"() {
        given:
            def profileId = 10L
            def excessMoneyProfileId = 20L
            def depositCurrency = SiteCurrency.USD
            def processingTriesCount = 1L
            UUID uniqueTransferId = UUID.randomUUID()
            Profile otherProfile = ProfileFactory.aProfileWithProperties([id: 500L])
        and:
            Long recipientId = 10L
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                userProfileId: profileId,
                recipientId: recipientId)
            ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
                new ExcessMoney(getDefaultTestRuleForSingapore(), new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.EUR), new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.SGD), otherProfile),
                excessMoneyAccountModel,
                recipientId)
        when:
            excessMoneyTransferPipeline.process(profileId, excessMoneyProfileId, depositCurrency, uniqueTransferId, processingTriesCount)
        then:
            1 * excessMoneyTransferPipeline.excessMoneyTransferService.getExcessMoneyTransfer(profileId, depositCurrency) >> Optional.of(excessMoneyTransfer)
            0 * excessMoneyTransferPipeline.notificationService.notify(_)
            0 * excessMoneyTransferPipeline.accountDetailsClient.getAccount(_)
            0 * excessMoneyTransferPipeline.profileClient.getProfileById(_)
            0 * excessMoneyTransferPipeline.quoteClient.newQuote(*_)
            0 * excessMoneyTransferPipeline.balanceClient.getProfileBalances(*_)
            0 * excessMoneyTransferPipeline.rateClient.getRate(_)
            0 * excessMoneyTransferPipeline.publicTransferClient.createTransfer(*_)
            0 * excessMoneyTransferPipeline.payinServiceClient.makePayment(_)
            0 * excessMoneyTransferPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.EXCESS_MONEY_TRANSFER_CHECK.name()) })
            0 * excessMoneyTransferPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.EXCESS_MONEY_TRANSFER_FAILED.name()) })
    }

    def "Ownership check works well for Personal Profile when exception thrown"() {
        given:
            def depositCurrency = SiteCurrency.USD
            def profileId = 20L
            def processingTriesCount = 1L
            UUID uniqueTransferId = UUID.randomUUID()
            Profile profile = new PersonalProfile(
                id: profileId,
                userId: profileUserId
            )
            Long recipientId = 10L
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                userProfileId: 99L,
                recipientId: recipientId)
            ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
                new ExcessMoney(getDefaultTestRuleForSingapore(), new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.EUR), new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.SGD), profile),
                excessMoneyAccountModel,
                recipientId)

            1 * excessMoneyTransferPipeline.excessMoneyTransferService.getExcessMoneyTransfer(profileId, depositCurrency) >> Optional.of(excessMoneyTransfer)
            1 * excessMoneyTransferPipeline.accountDetailsClient.getAccount(recipientId) >> new Account(
                id: 1L,
                creatorId: recipientAccountCreatorId,
                currency: SiteCurrency.USD
            )
            1 * excessMoneyTransferPipeline.profileClient.getProfileById(_) >> profile

        when:
            excessMoneyTransferPipeline.process(profileId, profileId, depositCurrency, uniqueTransferId, processingTriesCount)
        then:
            thrown OwnershipException
        where:
            recipientAccountCreatorId | profileUserId
            10L                       | 100L         // mismatch in user Id + no bypass clientId
    }

    @Unroll
    def "Ownership check works well for Personal Profile when no exception thrown"() {
        given:
            def depositCurrency = SiteCurrency.USD
            def profileId = 20L
            def processingTriesCount = 1L
            UUID uniqueTransferId = UUID.randomUUID()
            Profile profile = new PersonalProfile(
                id: profileId,
                userId: profileUserId,
                creatorClientId: clientId
            )
            Long recipientId = 10L
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                userProfileId: 99L,
                recipientId: recipientId)
            ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
                new ExcessMoney(getDefaultTestRuleForSingapore(), new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.EUR), new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.SGD), profile),
                excessMoneyAccountModel,
                recipientId)
            QuoteClient.QuoteResponse quote = aQuoteResponse(
                "quote-1",
                profileId,
                new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR),
                new MoneyValue(BigDecimal.valueOf(11), SiteCurrency.USD),
                BigDecimal.ONE
            )

            def balanceValues = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(4000), SiteCurrency.EUR, true, true),
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(3000), SiteCurrency.USD, true, true),
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1500), SiteCurrency.SGD, true, true, true)
            ]

            1 * excessMoneyTransferPipeline.excessMoneyTransferService.getExcessMoneyTransfer(profileId, depositCurrency) >> Optional.of(excessMoneyTransfer)
            1 * excessMoneyTransferPipeline.accountDetailsClient.getAccount(recipientId) >> new Account(
                id: 1L,
                creatorId: recipientAccountCreatorId,
                currency: SiteCurrency.USD
            )
            1 * excessMoneyTransferPipeline.profileClient.getProfileById(_) >> profile
            0 * excessMoneyTransferPipeline.rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR)
            1 * excessMoneyTransferPipeline.quoteClient.newQuote(*_) >> quote
            1 * excessMoneyTransferPipeline.balanceClient.getProfileBalances(*_) >> balanceValues
            excessMoneyTransferPipeline.publicTransferClient.createTransfer(*_) >> Transfer.builder().id(100L).build()

        when:
            excessMoneyTransferPipeline.process(profileId, profileId, depositCurrency, uniqueTransferId, processingTriesCount)
        then:
            noExceptionThrown()
        where:
            recipientAccountCreatorId | profileUserId | clientId
            10L                       | 10L           | NOT_BYPASS_CLIENT_ID  // no mismatch is userId and creatorId
            10L                       | 100L          | BYPASS_CLIENT_ID // bypass clientId
    }

    def "Ownership check works well for Business Profile when exception thrown"() {
        given:
            def profileId = 10L
            def depositCurrency = SiteCurrency.USD
            def processingTriesCount = 1L
            UUID uniqueTransferId = UUID.randomUUID()
            Profile profile = new BusinessProfile(
                id: profileId,
                userId: businessProfileUserId
            )
            def associatedUser1 = new AssociatedUser(id: associatedUserId1,
                email: "dummyemail1@example.com",
                dateCreated: LocalDateTime.now())
            def associatedUser2 = new AssociatedUser(id: associatedUserId2,
                email: "dummyemail2@example.com",
                dateCreated: LocalDateTime.now())
            QuoteClient.QuoteResponse quote = aQuoteResponse(
                "quote-1",
                profileId,
                new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR),
                new MoneyValue(BigDecimal.valueOf(11), SiteCurrency.USD),
                BigDecimal.ONE
            )
            Long recipientId = 10L
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                userProfileId: 99L,
                recipientId: recipientId)
            ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
                new ExcessMoney(getDefaultTestRuleForSingapore(), new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.EUR), new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.SGD), profile),
                excessMoneyAccountModel,
                recipientId)

            def balanceValues = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(4000), SiteCurrency.EUR, true, true),
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(3000), SiteCurrency.USD, true, true),
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1500), SiteCurrency.SGD, true, true, true)
            ]

            excessMoneyTransferPipeline.excessMoneyTransferService.getExcessMoneyTransfer(profileId, depositCurrency) >> Optional.of(excessMoneyTransfer)
            excessMoneyTransferPipeline.accountDetailsClient.getAccount(recipientId) >> new Account(
                id: 1L,
                creatorId: recipientAccountCreatorId,
                country: "US",
                currency: SiteCurrency.USD
            )
            excessMoneyTransferPipeline.profileClient.getProfileById(_) >> profile
            0 * excessMoneyTransferPipeline.rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR)
            excessMoneyTransferPipeline.quoteClient.newQuote(*_) >> quote
            0 * excessMoneyTransferPipeline.balanceClient.getProfileBalances(*_) >> balanceValues
            excessMoneyTransferPipeline.profileClient.getAssociatedUsers(_) >> List.of(associatedUser1, associatedUser2)
        when:
            excessMoneyTransferPipeline.process(profileId, profileId, depositCurrency, uniqueTransferId, processingTriesCount)
        then:
            thrown OwnershipException
        where:
            recipientAccountCreatorId | businessProfileUserId | associatedUserId1 | associatedUserId2
            100L                      | 101L                  | 102L              | 103L
    }

    @Unroll
    def "Ownership check works well for Business Profile when no exception thrown"() {
        given:
            def profileId = 10L
            def depositCurrency = SiteCurrency.USD
            def processingTriesCount = 1L
            UUID uniqueTransferId = UUID.randomUUID()
            Profile profile = new BusinessProfile(
                id: profileId,
                userId: businessProfileUserId,
                creatorClientId: clientId
            )
            def associatedUser1 = new AssociatedUser(id: associatedUserId1,
                email: "dummyemail1@example.com",
                dateCreated: LocalDateTime.now())
            def associatedUser2 = new AssociatedUser(id: associatedUserId2,
                email: "dummyemail2@example.com",
                dateCreated: LocalDateTime.now())
            QuoteClient.QuoteResponse quote = aQuoteResponse(
                "quote-1",
                profileId,
                new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR),
                new MoneyValue(BigDecimal.valueOf(11), SiteCurrency.USD),
                BigDecimal.ONE
            )
            Long recipientId = 10L
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                userProfileId: 99L,
                recipientId: recipientId)
            ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
                new ExcessMoney(getDefaultTestRuleForSingapore(), new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.EUR), new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.SGD), profile),
                excessMoneyAccountModel,
                recipientId)

            def balanceValues = [
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(4000), SiteCurrency.EUR, true, true),
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(3000), SiteCurrency.USD, true, true),
                BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1500), SiteCurrency.SGD, true, true, true)
            ]

            excessMoneyTransferPipeline.excessMoneyTransferService.getExcessMoneyTransfer(profileId, depositCurrency) >> Optional.of(excessMoneyTransfer)
            excessMoneyTransferPipeline.accountDetailsClient.getAccount(recipientId) >> new Account(
                id: 1L,
                creatorId: recipientAccountCreatorId,
                country: "US",
                currency: SiteCurrency.USD
            )
            excessMoneyTransferPipeline.profileClient.getProfileById(_) >> profile
            excessMoneyTransferPipeline.quoteClient.newQuote(*_) >> quote
            1 * excessMoneyTransferPipeline.balanceClient.getProfileBalances(*_) >> balanceValues
            0 * excessMoneyTransferPipeline.rateClient.getRate(SiteCurrency.SGD, SiteCurrency.EUR)
            checkForAssociatedUsers * excessMoneyTransferPipeline.profileClient.getAssociatedUsers(_) >> List.of(associatedUser1, associatedUser2)
            excessMoneyTransferPipeline.publicTransferClient.createTransfer(*_) >> Transfer.builder().id(100L).build()
        when:
            excessMoneyTransferPipeline.process(profileId, profileId, depositCurrency, uniqueTransferId, processingTriesCount)
        then:
            noExceptionThrown()
        where:
            recipientAccountCreatorId | businessProfileUserId | associatedUserId1 | associatedUserId2 | clientId             | checkForAssociatedUsers
            100L                      | 100L                  | 102L              | 103L              | NOT_BYPASS_CLIENT_ID | 0                        // created by profile itself
            100L                      | 101L                  | 100L              | 103L              | NOT_BYPASS_CLIENT_ID | 1                        // created by associated user
            100L                      | 101L                  | 102L              | 103L              | BYPASS_CLIENT_ID     | 0                        // bypass client id
    }

}
