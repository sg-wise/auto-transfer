package com.transferwise.autotransfer.infrastructure.pipeline

import com.transferwise.account.interfaces.v2.Account
import com.transferwise.autotransfer.client.accountdetails.AccountDetailsClient
import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.payin.PayinServiceClient
import com.transferwise.autotransfer.client.quote.QuoteClient
import com.transferwise.autotransfer.client.transfer.PublicTransferClient
import com.transferwise.autotransfer.client.transfer.TransferClient
import com.transferwise.autotransfer.client.transfer.TransferClientException
import com.transferwise.autotransfer.factory.AccountFactory
import com.transferwise.autotransfer.factory.BalanceTestFactory
import com.transferwise.autotransfer.factory.QuoteResponseFactory
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.CreateTransferFromBalanceReservation
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.HoldLimitTransferQuoteService
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.TransferSetupFailedException
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService
import com.transferwise.autotransfer.integration.common.PersonalProfileTestBuilder
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.common.systemoption.domain.ISystemOptionService
import com.transferwise.payin.interfaces.balance.ReservedBalancePayinRequest
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.profile.interfaces.Profile
import com.transferwise.autotransfer.model.Transfer
import com.transferwise.publictransfer.api.TransferAttribute
import com.transferwise.transfer.api.entity.enums.TransferAttributeType
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue
import com.wise.balance.interfaces.vo.MoneyValue
import spock.lang.Specification


class CreateTransferFromBalanceReservationTest extends Specification {

    private static final String PAYMENT_REFERENCE = "Excess money"

    CreateTransferFromBalanceReservation createTransferFromBalanceReservation
    AccountDetailsClient accountDetailsClient = Mock()
    QuoteClient quoteClient = Mock()
    ProfileService profileService = Mock()
    PublicTransferClient publicTransferClient = Mock()
    PayinServiceClient payinServiceClient = Mock()
    TransferClient transferClient = Mock()
    BalanceClient balanceClient = Mock()

    def setup() {
        createTransferFromBalanceReservation = new CreateTransferFromBalanceReservation(accountDetailsClient, new HoldLimitTransferQuoteService(quoteClient, Mock(ISystemOptionService)), profileService, publicTransferClient, payinServiceClient, transferClient, balanceClient)
    }

    def "[HAPPY FLOW] createTransferFromBalanceReservation pipeline works correctly"() {
        given:
            Long profileId = 1L
            Long recipientId = 2L
            Long balanceReservationId = 3L
            Profile profile = PersonalProfileTestBuilder.aPersonalProfile(profileId).build()
            BigDecimal amount = BigDecimal.TEN
            SiteCurrency currency = SiteCurrency.MYR
            String quoteId = "100"
            QuoteClient.QuoteResponse quote = QuoteResponseFactory.aQuoteResponse(quoteId,
                profileId,
                new MoneyValue(amount, currency),
                new MoneyValue(amount, currency),
                BigDecimal.ZERO)
            Long transferId = 123L
            String payinSessionId = "payin-session-100"
            def transfer = Transfer.builder().id(transferId).payinSessionId(payinSessionId).build()
            Account recipientAccount = AccountFactory.anAccount(profileId, SiteCurrency.MYR)
        when:
            createTransferFromBalanceReservation.execute(profileId, recipientId, balanceReservationId)
        then:
            1 * balanceClient.getBalanceReservation(balanceReservationId) >> BalanceTestFactory.aWithdrawalResponse(amount, currency, balanceReservationId)
            1 * accountDetailsClient.getAccount(recipientId) >> recipientAccount
            1 * profileService.getProfileById(profileId) >> profile
            1 * quoteClient.newQuote(currency, SiteCurrency.valueOf(recipientAccount.getCurrency()), amount, _, { QuoteClient.ConfigurationOverrides overrides -> overrides.payInMethod == "BALANCE" }) >> { args ->
                PersonalProfile commandProfile = args[3] as PersonalProfile
                assert commandProfile.getId() == profileId
                return quote
            }
            1 * publicTransferClient.createTransfer(_, recipientId, profile.getUserId(), PAYMENT_REFERENCE, PAYMENT_REFERENCE, _, _) >> { args ->
                QuoteClient.QuoteResponse quoteArg = args[0] as QuoteClient.QuoteResponse
                List<TransferAttribute> attributes = args[5] as List<TransferAttribute>
                assert quoteArg.profile == profileId
                assert quoteArg.id == quoteId
                assert attributes.size() == 2
                assert attributes.stream().anyMatch({ it -> it.type == TransferAttributeType.INITIATION_FLOW.name() && it.value == TransferAttributeValue.EXCESS_BALANCE_REFUND.name() })
                assert attributes.stream().anyMatch({ it -> it.type == TransferAttributeType.USER_CANCELLATION.name() && it.value == TransferAttributeValue.FORBIDDEN.name() })
                return Transfer.builder().id(transferId).build()
            }
            1 * transferClient.findForFunding(transferId) >> Optional.of(transfer)
            1 * payinServiceClient.processReservedBalancePayin(profileId, _ as ReservedBalancePayinRequest) >> { args ->
                ReservedBalancePayinRequest request = args[1] as ReservedBalancePayinRequest
                assert request.payinSessionId == payinSessionId
                assert request.balanceTransactionId == balanceReservationId
            }
    }

    def "pipeline throws exception when no Account present for recipient"() {
        given:
            Long profileId = 1L
            Long recipientId = 2L
            Long balanceReservationId = 3L
            BigDecimal amount = BigDecimal.TEN
            SiteCurrency currency = SiteCurrency.MYR
        when:
            createTransferFromBalanceReservation.execute(profileId, recipientId, balanceReservationId)
        then:
            1 * balanceClient.getBalanceReservation(balanceReservationId) >> BalanceTestFactory.aWithdrawalResponse(amount, currency, balanceReservationId)
            1 * accountDetailsClient.getAccount(recipientId) >> null
            thrown(TransferSetupFailedException)
    }

    def "does not create a transfer for a reservation in state #state"() {
        given:
            def reservation = BalanceTestFactory.aWithdrawalResponse(BigDecimal.TEN, SiteCurrency.MYR, 3L)
            reservation.state = state
        when:
            createTransferFromBalanceReservation.execute(1L, 2L, 3L)
        then:
            1 * balanceClient.getBalanceReservation(3L) >> reservation
            0 * accountDetailsClient._
            0 * quoteClient._
            0 * publicTransferClient._
            0 * transferClient._
            0 * payinServiceClient._
        where:
            state << ['COMPLETED', 'CANCELLED', 'REVERSED', 'UNKNOWN']
    }

    def "pipeline throws exception when transfer not found on lookup"() {
        given:
            Long profileId = 1L
            Long recipientId = 2L
            Long balanceReservationId = 3L
            Profile profile = PersonalProfileTestBuilder.aPersonalProfile(profileId).build()
            Account recipientAccount = AccountFactory.anAccount(profileId, SiteCurrency.MYR)
            String quoteId = "100"
            BigDecimal amount = BigDecimal.TEN
            SiteCurrency currency = SiteCurrency.MYR
            QuoteClient.QuoteResponse quote = QuoteResponseFactory.aQuoteResponse(quoteId,
                profileId,
                new MoneyValue(BigDecimal.TEN, SiteCurrency.MYR),
                new MoneyValue(BigDecimal.TEN, SiteCurrency.MYR),
                BigDecimal.ZERO)
            Long transferId = 123L
        when:
            createTransferFromBalanceReservation.execute(profileId, recipientId, balanceReservationId)
        then:
            1 * balanceClient.getBalanceReservation(balanceReservationId) >> BalanceTestFactory.aWithdrawalResponse(amount, currency, balanceReservationId)
            1 * accountDetailsClient.getAccount(recipientId) >> recipientAccount
            1 * profileService.getProfileById(profileId) >> profile
            1 * quoteClient.newQuote(currency, SiteCurrency.valueOf(recipientAccount.getCurrency()), amount, _, { QuoteClient.ConfigurationOverrides overrides -> overrides.payInMethod == "BALANCE" }) >> { args ->
                PersonalProfile commandProfile = args[3] as PersonalProfile
                assert commandProfile.getId() == profileId
                return quote
            }
            1 * publicTransferClient.createTransfer(_, recipientId, profile.getUserId(), PAYMENT_REFERENCE, PAYMENT_REFERENCE, _, _) >> { args ->
                QuoteClient.QuoteResponse quoteArg = args[0] as QuoteClient.QuoteResponse
                List<TransferAttribute> attributes = args[5] as List<TransferAttribute>
                assert quoteArg.profile == profileId
                assert quoteArg.id == quoteId
                assert attributes.size() == 2
                assert attributes.stream().anyMatch({ it -> it.type == TransferAttributeType.INITIATION_FLOW.name() && it.value == TransferAttributeValue.EXCESS_BALANCE_REFUND.name() })
                assert attributes.stream().anyMatch({ it -> it.type == TransferAttributeType.USER_CANCELLATION.name() && it.value == TransferAttributeValue.FORBIDDEN.name() })
                return Transfer.builder().id(transferId).build()
            }
            1 * transferClient.findForFunding(transferId) >> Optional.empty()
            0 * payinServiceClient.processReservedBalancePayin(profileId, _ as ReservedBalancePayinRequest)
            thrown(TransferSetupFailedException)
    }

    def "pipeline throws exception when transferClient throws exception"() {
        given:
            Long profileId = 1L
            Long recipientId = 2L
            Long balanceReservationId = 3L
            Profile profile = PersonalProfileTestBuilder.aPersonalProfile(profileId).build()
            Account recipientAccount = AccountFactory.anAccount(profileId, SiteCurrency.MYR)
            BigDecimal amount = BigDecimal.TEN
            SiteCurrency currency = SiteCurrency.MYR
            String quoteId = "100"
            QuoteClient.QuoteResponse quote = QuoteResponseFactory.aQuoteResponse(quoteId,
                profileId,
                new MoneyValue(BigDecimal.TEN, SiteCurrency.MYR),
                new MoneyValue(BigDecimal.TEN, SiteCurrency.MYR),
                BigDecimal.ZERO)
            Long transferId = 123L
        when:
            createTransferFromBalanceReservation.execute(profileId, recipientId, balanceReservationId)
        then:
            1 * balanceClient.getBalanceReservation(balanceReservationId) >> BalanceTestFactory.aWithdrawalResponse(amount, currency, balanceReservationId)
            1 * accountDetailsClient.getAccount(recipientId) >> recipientAccount
            1 * profileService.getProfileById(profileId) >> profile
            1 * quoteClient.newQuote(currency, SiteCurrency.valueOf(recipientAccount.getCurrency()), amount, _, { QuoteClient.ConfigurationOverrides overrides -> overrides.payInMethod == "BALANCE" }) >> { args ->
                PersonalProfile commandProfile = args[3] as PersonalProfile
                assert commandProfile.getId() == profileId
                return quote
            }
            1 * publicTransferClient.createTransfer(_, recipientId, profile.getUserId(), PAYMENT_REFERENCE, PAYMENT_REFERENCE, _, _) >> { args ->
                QuoteClient.QuoteResponse quoteArg = args[0] as QuoteClient.QuoteResponse
                List<TransferAttribute> attributes = args[5] as List<TransferAttribute>
                assert quoteArg.profile == profileId
                assert quoteArg.id == quoteId
                assert attributes.size() == 2
                assert attributes.stream().anyMatch({ it -> it.type == TransferAttributeType.INITIATION_FLOW.name() && it.value == TransferAttributeValue.EXCESS_BALANCE_REFUND.name() })
                assert attributes.stream().anyMatch({ it -> it.type == TransferAttributeType.USER_CANCELLATION.name() && it.value == TransferAttributeValue.FORBIDDEN.name() })
                return Transfer.builder().id(transferId).build()
            }
            1 * transferClient.findForFunding(transferId) >> { throw new TransferClientException(new RuntimeException("test exception")) }
            0 * payinServiceClient.processReservedBalancePayin(profileId, _ as ReservedBalancePayinRequest)
            thrown(TransferClientException)
    }

    def "pipeline throws exception when payinSessionId not available"() {
        given:
            Long profileId = 1L
            Long recipientId = 2L
            Long balanceReservationId = 3L
            Profile profile = PersonalProfileTestBuilder.aPersonalProfile(profileId).build()
            Account recipientAccount = AccountFactory.anAccount(profileId, SiteCurrency.MYR)
            String quoteId = "100"
            BigDecimal amount = BigDecimal.TEN
            SiteCurrency currency = SiteCurrency.MYR
            QuoteClient.QuoteResponse quote = QuoteResponseFactory.aQuoteResponse(quoteId,
                profileId,
                new MoneyValue(BigDecimal.TEN, SiteCurrency.MYR),
                new MoneyValue(BigDecimal.TEN, SiteCurrency.MYR),
                BigDecimal.ZERO)
            Long transferId = 123L
            def transfer = Transfer.builder().id(transferId).build()
        when:
            createTransferFromBalanceReservation.execute(profileId, recipientId, balanceReservationId)
        then:
            1 * balanceClient.getBalanceReservation(balanceReservationId) >> BalanceTestFactory.aWithdrawalResponse(amount, currency, balanceReservationId)
            1 * accountDetailsClient.getAccount(recipientId) >> recipientAccount
            1 * profileService.getProfileById(profileId) >> profile
            1 * quoteClient.newQuote(currency, SiteCurrency.valueOf(recipientAccount.getCurrency()), amount, _, { QuoteClient.ConfigurationOverrides overrides -> overrides.payInMethod == "BALANCE" }) >> { args ->
                PersonalProfile commandProfile = args[3] as PersonalProfile
                assert commandProfile.getId() == profileId
                return quote
            }
            1 * publicTransferClient.createTransfer(_, recipientId, profile.getUserId(), PAYMENT_REFERENCE, PAYMENT_REFERENCE, _, _) >> { args ->
                QuoteClient.QuoteResponse quoteArg = args[0] as QuoteClient.QuoteResponse
                List<TransferAttribute> attributes = args[5] as List<TransferAttribute>
                assert quoteArg.profile == profileId
                assert quoteArg.id == quoteId
                assert attributes.size() == 2
                assert attributes.stream().anyMatch({ it -> it.type == TransferAttributeType.INITIATION_FLOW.name() && it.value == TransferAttributeValue.EXCESS_BALANCE_REFUND.name() })
                assert attributes.stream().anyMatch({ it -> it.type == TransferAttributeType.USER_CANCELLATION.name() && it.value == TransferAttributeValue.FORBIDDEN.name() })
                return Transfer.builder().id(transferId).build()
            }
            1 * transferClient.findForFunding(transferId) >> Optional.of(transfer)
            thrown(TransferSetupFailedException)
    }

}
