package com.transferwise.autotransfer.transferestimates.tasks.processor.jpn

import com.transferwise.autotransfer.client.quote.QuoteClient.QuoteResponse
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.deliveryestimator.api.client.DeliveryEstimatorClient
import com.transferwise.deliveryestimator.api.response.EstimateWithDelay
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile
import com.transferwise.transfer.api.RequestStateName
import com.transferwise.transfer.api.TransferStateChangeEvent
import com.wise.balance.interfaces.vo.MoneyValue
import org.mockito.ArgumentCaptor
import org.springframework.beans.factory.annotation.Autowired

import static com.transferwise.autotransfer.factory.ProfileFactory.aProfileWithProperties
import static com.transferwise.autotransfer.factory.QuoteResponseFactory.aQuoteResponse
import static com.transferwise.autotransfer.tasks.TaskType.JPN_TYPE_1_NEW_TRANSFER_ESTIMATION
import static com.transferwise.autotransfer.transferestimates.service.jpn.JpnType1ShadowService.JPN_TYPE1_ALLOWED_AMOUNT_FOR_ESTIMATES
import static com.transferwise.autotransfer.transferestimates.utils.TransferEstimatesUtils.aTransferStateChangeEventWithLicenseTypeAttribute
import static com.transferwise.fx.payment.SiteCurrency.SGD
import static com.transferwise.fx.payment.SiteCurrency.USD
import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify

class JpnType1NewTransferEstimationProcessorIntTest extends BaseIntegrationSpec {

    final PROFILE_ID = 100
    final TRANSFER_ID = 1

    @Autowired
    DeliveryEstimatorClient deliveryEstimatorClient


    def setup() {
        rateClient.addRate(SiteCurrency.JPY, USD, 0.0066)
        rateClient.addRate(SiteCurrency.JPY, SGD, 1)
    }

    def "should be able to process task successfully and get details from downstream APIs"() {

        given:
            ArgumentCaptor<BigDecimal> quoteAmountArgumentCaptor = ArgumentCaptor.forClass(BigDecimal.class)

            TransferStateChangeEvent event = aTransferStateChangeEventWithLicenseTypeAttribute(PROFILE_ID, TRANSFER_ID, RequestStateName.NEW)
            event.transferSnapshot.sourceCurrency = SGD.name()
            event.transferSnapshot.targetCurrency = USD.name()

            Profile mockProfile = aProfileWithProperties()

            doReturn(mockProfile).when(profileClient).getProfileById(any())
            doReturn(aQuoteResponse()).when(quoteClient).newQuote(any(), any(), any(), any())
            doReturn(estimatorWithDelayResponse()).when(deliveryEstimatorClient).calculateEstimatesWithDelay(any())

        when:
            testTaskHelper.submitTask(JPN_TYPE_1_NEW_TRANSFER_ESTIMATION.name(),
                null,
                event);
        then:
            testTaskHelper.waitForTaskToFinish(JPN_TYPE_1_NEW_TRANSFER_ESTIMATION.name(), null);

            verify(quoteClient, times(1)).newQuote(eq(SGD), eq(USD), quoteAmountArgumentCaptor.capture(), eq(mockProfile))  || true
            assert JPN_TYPE1_ALLOWED_AMOUNT_FOR_ESTIMATES == quoteAmountArgumentCaptor.getValue()

            verify(deliveryEstimatorClient, times(1)).calculateEstimatesWithDelay(any()) || true

            //TODO: Add verifications when saving data to JVS.
    }

    private QuoteResponse aQuoteResponse() {
        QuoteResponse quoteResponse = aQuoteResponse("quote-1", PROFILE_ID,
            new MoneyValue(BigDecimal.valueOf(100_000), SiteCurrency.JPY),
            new MoneyValue(BigDecimal.valueOf(100_000) * 0.0066, USD),
            BigDecimal.TEN)
        return quoteResponse
    }

    private Map<String, EstimateWithDelay> estimatorWithDelayResponse() {
        Map<String, EstimateWithDelay> estimatorResponse = new HashMap<>()
        estimatorResponse.put("BALANCE", EstimateWithDelay.builder().build())
        return estimatorResponse
    }
}
