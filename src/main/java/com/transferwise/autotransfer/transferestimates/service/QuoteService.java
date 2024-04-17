package com.transferwise.autotransfer.transferestimates.service;

import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.autotransfer.transferestimates.exception.TransferEstimatesProcessingException;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.transfer.api.entity.TransferDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
@Slf4j
public class QuoteService {

    @Qualifier("cached") private final ProfileClient profileClient;
    private final QuoteClient quoteClient;

    public QuoteClient.QuoteResponse newQuoteFromTransferDtoAndSourceAmount(TransferDto transferDto,
                                                                            BigDecimal sourceAmount) {
        Profile userProfile = profileClient.getProfileById(transferDto.getProfileId());
        log.info("[QuoteService] Calling quote service for transfer #{} and amount {} {}", transferDto.getId(), sourceAmount, transferDto.getSourceCurrency());
        QuoteClient.QuoteResponse quoteResponse =
            quoteClient.newQuote(SiteCurrency.valueOf(transferDto.getSourceCurrency()), SiteCurrency.valueOf(transferDto.getTargetCurrency()),
                sourceAmount, userProfile);
        if (CollectionUtils.isEmpty(quoteResponse.getPaymentOptions())) {
            log.error("Unable to find payment options from quote response for quote id: {}, transfer id: {}", quoteResponse.getId(),
                transferDto.getId());
            throw new TransferEstimatesProcessingException("Unable to fetch payment options for " + transferDto.getId());
        }

        return quoteResponse;
    }

}
