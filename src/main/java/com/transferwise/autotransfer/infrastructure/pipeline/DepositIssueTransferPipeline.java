package com.transferwise.autotransfer.infrastructure.pipeline;

import com.google.common.collect.ImmutableList;
import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.account.interfaces.v2.AccountDetailsType;
import com.transferwise.account.interfaces.v2.Address;
import com.transferwise.account.interfaces.v2.LegalEntityType;
import com.transferwise.account.interfaces.v2.Name;
import com.transferwise.autotransfer.client.accountdetails.AccountDetailsClient;
import com.transferwise.autotransfer.client.approvedsender.ApprovedSenderClient;
import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient;
import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.bss.BssClient;
import com.transferwise.autotransfer.client.capability.CapabilityClient;
import com.transferwise.autotransfer.client.deactivation.DeactivationClient;
import com.transferwise.autotransfer.client.deactivation.model.DeactivationState;
import com.transferwise.autotransfer.client.deactivation.model.DeactivationUserState;
import com.transferwise.autotransfer.client.depositaccount.DepositAccountClient;
import com.transferwise.autotransfer.client.feature.FeatureServiceClient;
import com.transferwise.autotransfer.client.notification.INotificationServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.autotransfer.client.quote.QuoteClient.QuoteType;
import com.transferwise.autotransfer.client.sepa.SepaClient;
import com.transferwise.autotransfer.client.transfer.PublicTransferClient;
import com.transferwise.autotransfer.infrastructure.service.DoubleApprovalService;
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyConditionService;
import com.transferwise.autotransfer.infrastructure.service.UserTagsService;
import com.transferwise.autotransfer.model.DepositIssueParams;
import com.transferwise.autotransfer.model.notification.AmountInformationPayload;
import com.transferwise.autotransfer.model.notification.CreateMessageCommand;
import com.transferwise.autotransfer.model.notification.DepositIssueNotificationPayload;
import com.transferwise.autotransfer.service.messaging.linking.AsyncLinkingClient;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.autotransfer.service.messaging.transfer.AsyncTransferClient;
import com.transferwise.autotransfer.switchoff.AutoTransferSwitchOffContext;
import com.transferwise.autotransfer.switchoff.GlobalSwitchOffService;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.linking.api.dto.manual.DoubleApprovalResponse;
import com.transferwise.linking.constant.DepositIssueType;
import com.transferwise.linking.constant.SenderIdentificationMethod;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.publictransfer.api.PublicTransferDto;
import com.transferwise.publictransfer.api.TransferAttribute;
import com.transferwise.publictransfer.api.TransferCreationCommand;
import com.transferwise.publictransfer.api.TransferMetadata;
import com.wise.balance.interfaces.response.AccountResponse;
import com.wise.balance.interfaces.vo.v2.BalanceValue;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.math.BigDecimal;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static com.transferwise.autotransfer.infrastructure.service.DoubleApprovalService.buildDoubleApprovalRequestForReceiveLink;
import static com.transferwise.fx.payment.SiteCurrency.AED;
import static com.transferwise.fx.payment.SiteCurrency.BDT;
import static com.transferwise.fx.payment.SiteCurrency.BRL;
import static com.transferwise.fx.payment.SiteCurrency.CLP;
import static com.transferwise.fx.payment.SiteCurrency.CNY;
import static com.transferwise.fx.payment.SiteCurrency.CRC;
import static com.transferwise.fx.payment.SiteCurrency.EGP;
import static com.transferwise.fx.payment.SiteCurrency.EUR;
import static com.transferwise.fx.payment.SiteCurrency.GEL;
import static com.transferwise.fx.payment.SiteCurrency.HKD;
import static com.transferwise.fx.payment.SiteCurrency.IDR;
import static com.transferwise.fx.payment.SiteCurrency.ILS;
import static com.transferwise.fx.payment.SiteCurrency.INR;
import static com.transferwise.fx.payment.SiteCurrency.JPY;
import static com.transferwise.fx.payment.SiteCurrency.KES;
import static com.transferwise.fx.payment.SiteCurrency.LKR;
import static com.transferwise.fx.payment.SiteCurrency.MAD;
import static com.transferwise.fx.payment.SiteCurrency.MXN;
import static com.transferwise.fx.payment.SiteCurrency.MYR;
import static com.transferwise.fx.payment.SiteCurrency.NGN;
import static com.transferwise.fx.payment.SiteCurrency.NPR;
import static com.transferwise.fx.payment.SiteCurrency.PEN;
import static com.transferwise.fx.payment.SiteCurrency.PHP;
import static com.transferwise.fx.payment.SiteCurrency.PKR;
import static com.transferwise.fx.payment.SiteCurrency.RUB;
import static com.transferwise.fx.payment.SiteCurrency.THB;
import static com.transferwise.fx.payment.SiteCurrency.UAH;
import static com.transferwise.fx.payment.SiteCurrency.VND;
import static com.transferwise.fx.payment.SiteCurrency.ZAR;
import static com.transferwise.linking.constant.DepositIssueType.BALANCE_FALLBACK;
import static com.transferwise.linking.constant.DepositIssueType.B_REF_MISMATCH;
import static com.transferwise.linking.constant.DepositIssueType.RANDOM_DEPOSIT;
import static com.transferwise.linking.constant.SenderIdentificationMethod.NOT_APPLICABLE;
import static com.transferwise.transfer.api.entity.enums.TransferAttributeType.INITIATION_FLOW;
import static com.transferwise.transfer.api.entity.enums.TransferAttributeType.TRANSFER_TYPE;
import static com.transferwise.transfer.api.entity.enums.TransferAttributeValue.BALANCE_INCOMING_DEPOSIT;
import static com.transferwise.transfer.api.entity.enums.TransferAttributeValue.OPS_TRANSFER;
import static com.transferwise.transfer.api.entity.enums.TransferAttributeValue.TRANSACTION_REFUND;
import static java.lang.String.format;
import static java.util.Optional.empty;
import static java.util.Optional.of;

@Slf4j
@Component
public class DepositIssueTransferPipeline implements AutoTransferPipeline<DepositIssueParams> {

    private static final List<SiteCurrency> CURRENCIES_WITH_FORCED_REFUND = ImmutableList.of(
            AED, BDT, CLP, CRC, EGP, HKD, GEL, IDR, ILS, INR, KES, MXN, LKR,
            NGN, NPR, MAD, MYR, PEN, PKR, RUB, THB, UAH, VND, ZAR, CNY, BRL);

    private static final String ACTOR = "auto-transfer";
    private static final String RECIPIENT_NAME = "Wise";
    private static final String TOPUP_REFERENCE = "AutoCredit";
    private static final String REFUND_REFERENCE = "AutoRefund";
    private static final String BALANCE_TOPUP_REMARK = "Deposit no order - topup";
    private static final String REFUND_TRANSFER_REMARK = "Deposit no order - refund";
    private static final String ADMIN_NO_PAYMENT_REFUND = "admin-no-payment-refund";
    private static final String ADMIN_DEPO_NO_ORDER_BALANCE = "admin-depo-no-order-balance";
    private static final String BALANCE_FALLBACK_REFERENCE = "Balance topup";
    private static final String PAYIN_CHANNEL = "BANK_TRANSFER";
    private static final String VIA_ASA_REMARK = " via ASA";
    private static final String VIA_RANDOM_DEPO_REMARK = " via random depo automation";
    private static final String VIA_RANDOM_DEPO_REMARK_SEPA = VIA_RANDOM_DEPO_REMARK + " - sepa";
    private static final String JPY_DEPO_NO_ORDER_TOP_UP = "jpy-depo-no-order-top-up";
    private static final String BALANCE_CHECK_SHOULD_TRIGGER_REFUND = "balance-check-should-trigger-refund";

    static final String SKIP_EXISTING_BALANCE_CHECK = "skip-existing-balance-check";

    private static final String RANDOM_DEPOSIT_LOG_PREFIX = "RANDOM DEPOSIT";
    private static final String RANDOM_DEPOSIT_REFUND_REASON = "unknown sender detected";


    public static final int MAX_JPY_NO_DEPO_TOP_UP_AMOUNT = 1000000;

    public static final Set<Long> BRL_PAGAMENTOS_BANK_ACCOUNT_IDS = new HashSet<>() {{
        add(1487L);
        add(1335L);
        add(2131L);
    }};

    @Autowired
    @Qualifier("non-cached")
    BalanceClient balanceClient;

    @Autowired
    @Qualifier("cached")
    ProfileClient profileClient;

    @Autowired
    AccountDetailsClient accountDetailsClient;

    @Autowired
    QuoteClient quoteClient;

    @Autowired
    PublicTransferClient publicTransferClient;

    @Autowired
    AsyncTransferClient asyncTransferClient;

    @Autowired
    AsyncLinkingClient asyncLinkingClient;

    @Autowired
    UserTagsService userTagsService;

    @Autowired
    AsiaGatewayClient asiaGatewayClient;

    @Autowired
    ExcessMoneyConditionService excessMoneyConditionService;

    @Autowired
    DepositAccountClient depositAccountClient;

    @Autowired
    MeterRegistry meterRegistry;

    @Autowired
    BssClient bssClient;

    @Autowired
    INotificationServiceClient kafkaNotificationClient;

    @Autowired
    ApprovedSenderClient approvedSenderClient;

    @Autowired
    DoubleApprovalService doubleApprovalService;

    @Autowired
    FeatureServiceClient featureServiceClient;

    @Autowired
    GlobalSwitchOffService globalSwitchOffService;

    @Autowired
    DeactivationClient deactivationClient;

    @Autowired
    CapabilityClient capabilityClient;

    @Autowired
    SepaClient sepaclient;

    @Override
    public void process(DepositIssueParams params, long processingTriesCount, Long actorId) {
        UUID eventId = params.getEventId();
        log.info("[DEPO NO ORDER] processing message: {}", params);

        SiteCurrency currency = SiteCurrency.valueOf(params.getCurrency());
        if (globalSwitchOffService.isOff(new AutoTransferSwitchOffContext(currency, params.getBankAccountId()))) {
            log.info("[global-switch-off] BankAccountId {} and Currency {} is turned off, skipping processing for transferId: {}; bankTransactionId: {}.",
                params.getBankAccountId(), params.getCurrency(), params.getTransferId(), params.getBankTransactionId());
            return;
        }

        if (processingTriesCount > 4) {
            log.info("[DEPO NO ORDER] Task {} for transaction #{} failed 4 times, mark as DONE", params, params.getBankTransactionId());
            return;
        }

        Profile profile = profileClient.getProfileById(params.getSenderProfileId());
        BigDecimal amount = BigDecimal.valueOf(params.getAmount());
        boolean manual = params.getIdentifiedBy() == SenderIdentificationMethod.MANUAL;
        if (manual && actorId == null) {
            log.error("[DEPO NO ORDER] This user cannot create transfer");
            throw new RuntimeException("This user cannot create transfer");
        }

        if (!params.getLinkAsLossRefund() && manual && userTagsService.hasUserAnyProblematicLossTag(profile.getUserId())) {
            throw new RuntimeException("This customer has problematic tags.");
        }

        if (isRandomDeposit(params, actorId)) {
            refundRandomDeposit(params, eventId, profile);
            return;
        }

        Optional<Long> transferId;
        if (params.getShouldRefundDirectly() != null && params.getShouldRefundDirectly()) {
            transferId = performRefund(profile, params, eventId, actorId, "shouldRefundDirectly is true in the DepositIssueFound params for transaction #" + params.getBankTransactionId());
        } else {
            transferId = performBalanceTopUpOrRefund(params, profile, currency, amount, eventId, actorId);
        }

        if (transferId.isPresent() && Boolean.TRUE.equals(params.getCreateSenderAccount())) {
            approvedSenderClient.saveApprovedSender(params.getBankTransactionId(), transferId.get(), actorId);
        }

        log.info("[DEPO NO ORDER] message processed: {}", params);
    }

    private Optional<Long> performBalanceTopUpOrRefund(DepositIssueParams params, Profile profile, SiteCurrency currency, BigDecimal amount, UUID eventId, Long actorId) {
        boolean isBRefMismatch = B_REF_MISMATCH.equals(params.getIssueType());
        boolean isBalanceFallback = BALANCE_FALLBACK.equals(params.getIssueType());

        try {
            long balanceRecipientId = eligibleBalanceRecipientForAutoTransfer(params, profile, currency, amount.doubleValue());
            if (isBalanceFallback) {
                return performBalanceFallback(profile, params, currency, amount, balanceRecipientId, eventId, actorId);
            }

            if (isBRefMismatch) {
                throw new BalanceTopupNotPossibleException("forced refund for deposit with BREF");
            }

            PublicTransferDto createdTransfer = createTransferWithQuote(profile, currency, amount, balanceRecipientId, eventId, true,
                params.getBankAccountId(), params.getLinkAsLossRefund());
            sendCustomerNotification(ADMIN_DEPO_NO_ORDER_BALANCE, createdTransfer, profile);
            DoubleApprovalResponse doubleApprovalResponse = doubleApprovalService.shouldRequireDoubleApproval(buildDoubleApprovalRequestForReceiveLink(params, actorId, createdTransfer.getId()), true);
            triggerLinkCreateEvent(params, createdTransfer.getId(), true, actorId, doubleApprovalResponse, params.getIssueType());

            return Optional.of(createdTransfer.getId());

        } catch (BalanceTopupNotPossibleException e) {
            if (canRefund(params, isBalanceFallback)) {
                return performRefund(profile, params, eventId, actorId, e.getMessage());
            }

            log.info("[DEPO NO ORDER] [Balance Fallback] Refund will not be created for deposit {} and profile {}, because {}",
                params.getBankTransactionId(), params.getSenderProfileId(), e.getMessage());

            return Optional.empty();
        }
    }

    private Optional<Long> performBalanceFallback(Profile profile, DepositIssueParams params, SiteCurrency currency, BigDecimal amount, long balanceRecipientId, UUID eventId, Long actorId) {
        try {
            if (!depositAccountClient.hasActiveBalanceDetails(profile.getId(), currency)) {
                log.info("No active balance details for profile_id={} and currency={}, skipping BALANCE_FALLBACK", profile.getId(), currency);
                if (featureServiceClient.assignForProfile(BALANCE_CHECK_SHOULD_TRIGGER_REFUND, profile.getId())) {
                    throw new BalanceTopupNotPossibleException("no active balance details for profile and currency");
                }

                log.info("[AUTO-REFUND-FEAT] - #{} - refundable candidate eligibility: {}.", params.getBankTransactionId(), params.getIsAutoRefundable());
                meterRegistry.counter("DepositIssueTransferPipeline.BalanceFallbackSkip").increment();
                return Optional.empty();
            }

            long transferId = createBalanceFallbackTransfer(profile, currency, amount, balanceRecipientId, params.getBankTransactionId(), eventId);
            triggerConfirmedLinkCreateEvent(params, transferId, actorId, params.getIssueType());
            meterRegistry.counter("DepositIssueTransferPipeline.BalanceFallback").increment();
            return Optional.of(transferId);

        } catch (Exception e) {
            meterRegistry.counter("DepositIssueTransferPipeline.BalanceFallbackError").increment();
            throw e;
        }
    }

    private Optional<Long> performRefund(Profile profile, DepositIssueParams params, UUID eventId, Long actorId, String reason) {
        recordTransactionRefund(params, "DEPO NO ORDER", reason);
        PublicTransferDto transfer = refundAndGetCancelledTransfer(params, eventId, actorId, profile);
        sendCustomerNotification(ADMIN_NO_PAYMENT_REFUND, transfer, profile);
        return Optional.of(transfer.getId());
    }

    private boolean canRefund(DepositIssueParams params, boolean isBalanceFallback) {
        Boolean isAutoRefundable = params.getIsAutoRefundable();
        return !isBalanceFallback || Boolean.TRUE.equals(isAutoRefundable);
    }

    private void refundRandomDeposit(DepositIssueParams params, UUID eventId, Profile profile) {
        recordTransactionRefund(params, RANDOM_DEPOSIT_LOG_PREFIX, RANDOM_DEPOSIT_REFUND_REASON);
        refundAndGetCancelledTransfer(params, eventId, null, profile);
    }

    private boolean isRandomDeposit(DepositIssueParams params, Long actorId) {
        return RANDOM_DEPOSIT.equals(params.getIssueType()) &&
            NOT_APPLICABLE.equals(params.getIdentifiedBy()) &&
            actorId == null;
    }

    private PublicTransferDto refundAndGetCancelledTransfer(DepositIssueParams params, UUID eventId, Long actorId, Profile profile) {
        SiteCurrency currency = SiteCurrency.valueOf(params.getCurrency());
        BigDecimal amount = BigDecimal.valueOf(params.getAmount());

        Account recipient = getOrCreateEmptyRecipient(profile, currency, params.getBankAccountId());
        PublicTransferDto transfer = createTransferWithQuote(profile, currency, amount, recipient.getId(), eventId, false,
            params.getBankAccountId(), params.getLinkAsLossRefund());

        triggerRefundByCancellingTransfer(transfer.getId());

        DoubleApprovalResponse doubleApproval = runDoubleApprovalCheck(params, actorId, transfer.getId(), false);
        triggerLinkCreateEvent(params, transfer.getId(), false, actorId, doubleApproval, params.getIssueType());

        return transfer;
    }

    private DoubleApprovalResponse runDoubleApprovalCheck(DepositIssueParams params, Long actorId, Long transferId, boolean isBalanceTopUp) {
        DoubleApprovalService.DoubleApprovalRequest request = buildDoubleApprovalRequestForReceiveLink(params, actorId, transferId);

        return doubleApprovalService.shouldRequireDoubleApproval(request, isBalanceTopUp);
    }

    private static void recordTransactionRefund(DepositIssueParams params, String logPrefix, String reason) {
        log.info("[{}] Refund transfer will be created for deposit {} - {} and profile {}, because {}",
            logPrefix, params.getBankTransactionId(), params.getCurrency(), params.getSenderProfileId(), reason);
    }

    public void eligibleBalanceRecipientForAutoTransfer(DepositIssueParams params) {
        SiteCurrency currency = SiteCurrency.valueOf(params.getCurrency());
        if (globalSwitchOffService.isOff(new AutoTransferSwitchOffContext(currency, params.getBankAccountId()))) {
            log.info("[global-switch-off] BankAccountId {} and Currency {} is turned off, skipping processing for transferId: {}; bankTransactionId: {}.",
                params.getBankAccountId(), params.getCurrency(), params.getTransferId(), params.getBankTransactionId());
            throw new BalanceTopupNotPossibleException("Global switch off");
        }
        Profile profile = profileClient.getProfileById(params.getSenderProfileId());
        BigDecimal amount = BigDecimal.valueOf(params.getAmount());
        eligibleBalanceRecipientForAutoTransfer(params, profile, currency, amount.doubleValue());
    }

    private long eligibleBalanceRecipientForAutoTransfer(DepositIssueParams params, Profile profile, SiteCurrency currency, Double amount) {

        if (!params.getLinkAsLossRefund() && isUserDeactivated(deactivationClient.getUserState(profile.getUserId()))) {
            meterRegistry.counter("DepositIssueTransferPipeline.UserNotActive").increment();
            throw new BalanceTopupNotPossibleException("User #" + profile.getUserId() + "is not active");
        }

        if (!capabilityClient.isCapabilityPermittedDepositToBalance(profile)) {
            throw new BalanceTopupNotPossibleException("Deposit to balance capability is disabled for user #" + profile.getUserId() + " and profile #" + profile.getId());
        }

        return getBalanceRecipientIfAvailable(profile, currency, amount)
                .orElseThrow(() -> new BalanceTopupNotPossibleException("no active balance for this profile and currency"));
    }

    SiteCurrency getTargetCurrency(SiteCurrency sourceCurrency, Long bankAccountId) {
        if (sourceCurrency == SiteCurrency.BRL && !BRL_PAGAMENTOS_BANK_ACCOUNT_IDS.contains(bankAccountId)) {
            return SiteCurrency.USD;
        }
        return sourceCurrency;
    }

    private PublicTransferDto createTransferWithQuote(Profile profile, SiteCurrency currency, BigDecimal amount, Long recipientId, UUID eventId, boolean balanceTopup, Long bankAccountId, boolean linkAsLossRefund) {
        SiteCurrency targetCurrency = getTargetCurrency(currency, bankAccountId);
        QuoteType quoteType = (!linkAsLossRefund && balanceTopup || currency != targetCurrency) ? QuoteType.REGULAR : QuoteType.OPS; // OPS type has no fees and validation
        QuoteClient.QuoteResponse quoteResponse;
        try {
            Long recipientIdForQuote = balanceTopup ? recipientId : null;
            quoteResponse = quoteClient.newQuoteWithRecipient(currency, targetCurrency, amount, profile, recipientIdForQuote, quoteType, QuoteClient.ConfigurationOverrides.noOverrides());
            if (balanceTopup) {
                validateQuoteAmountFeeRatio(quoteResponse, amount);
            }
        } catch (Exception e) {
            if (balanceTopup && isNotTransientException(e)) {
                throw new BalanceTopupNotPossibleException(format("new quote request failed with '%s'", e.getMessage()));
            } else {
                throw e;
            }
        }
        log.info("[DEPO NO ORDER] Quote id: {}", quoteResponse.getId());
        try {
            TransferCreationCommand command = createTransferCommand(quoteResponse.getId(), recipientId, profile.getUserId(), balanceTopup);
            return publicTransferClient.createTransfer(command, eventId);
        } catch (Exception e) {
            if (balanceTopup && isNotTransientException(e)) {
                throw new BalanceTopupNotPossibleException(format("balance transfer creation failed with '%s'", e.getMessage()));
            } else {
                throw e;
            }
        }
    }

    private boolean isNotTransientException(Exception ex) {
        return !(ex instanceof WebClientResponseException wcre && wcre.getStatusCode().is5xxServerError());
    }

    private void validateQuoteAmountFeeRatio(QuoteClient.QuoteResponse quoteResponse, BigDecimal amount) {
        BigDecimal totalFee = quoteResponse.getPaymentOptions().stream()
                .filter(po -> po.getPayIn().equals(PAYIN_CHANNEL))
                .map(po -> po.getFee().getTotal()).findFirst()
                .orElse(BigDecimal.valueOf(0.0));
        BigDecimal twentyPercentOfAmount = amount.divide(BigDecimal.valueOf(5.0));
        if (totalFee.compareTo(twentyPercentOfAmount) > 0) {
            throw new BalanceTopupNotPossibleException("fee would be relatively high");
        }
    }

    private long createBalanceFallbackTransfer(Profile profile, SiteCurrency currency, BigDecimal amount, Long recipientId, Long bankTransactionId, UUID eventId) {
        QuoteClient.QuoteResponse quoteResponse = quoteClient.newQuoteWithRecipient(currency, currency, amount, profile, recipientId, QuoteType.RECEIVE, QuoteClient.ConfigurationOverrides.noOverrides());
        log.info("[BALANCE FALLBACK] Quote id: {}", quoteResponse.getId());
        return publicTransferClient.createTransfer(createBalanceFallbackTransferCommand(quoteResponse.getId(), recipientId, profile.getUserId(), bankTransactionId), eventId).getId();
    }

    private void triggerRefundByCancellingTransfer(Long transferId) {
        asyncTransferClient.publishCancelInitiatedEvent(transferId, ACTOR);
    }

    private void triggerConfirmedLinkCreateEvent(DepositIssueParams params, long transferId, Long reviewerId, DepositIssueType depositIssueType) {
        triggerLinkCreateEvent(params, transferId, true, reviewerId, null, depositIssueType);
    }

    private void triggerLinkCreateEvent(DepositIssueParams params, long transferId, boolean isBalanceTopup, Long reviewerId, DoubleApprovalResponse doubleApprovalResponse, DepositIssueType depositIssueType) {
        StringBuilder remarkBuilder = new StringBuilder();
        boolean confirmLink = true;
        if (doubleApprovalResponse != null && doubleApprovalResponse.isRequired()) {
            remarkBuilder.append(StringUtils.defaultIfEmpty(doubleApprovalResponse.getRemark(), "Double approval required"));
            remarkBuilder.append(" - ");
            confirmLink = !doubleApprovalResponse.isRequired();
        }

        remarkBuilder.append(isBalanceTopup ? BALANCE_TOPUP_REMARK : REFUND_TRANSFER_REMARK);
        if (depositIssueType.equals(BALANCE_FALLBACK)) {
            remarkBuilder.append(" - ");
            remarkBuilder.append(depositIssueType.name());
        }
        if (isRandomDeposit(params, reviewerId)) {
            buildRandomDepositRemark(params, remarkBuilder);
        }

        if (params.getIdentifiedBy() == SenderIdentificationMethod.APPROVED_SENDER_ACCOUNT) {
            remarkBuilder.append(VIA_ASA_REMARK);
        }

        asyncLinkingClient.publishCreateLinksCommand(transferId, params.getBankTransactionId(), params.getCurrency(), params.getAmount(), remarkBuilder.toString(), reviewerId, confirmLink);
    }

    private void buildRandomDepositRemark(DepositIssueParams params, StringBuilder remarkBuilder) {
        if (EUR.name().equals(params.getCurrency()) && sepaclient.isAutomaticReturn(params.getBankTransactionId())) {
            remarkBuilder.append(VIA_RANDOM_DEPO_REMARK_SEPA);
        } else {
            remarkBuilder.append(VIA_RANDOM_DEPO_REMARK);
        }
    }

    private boolean isJpyDepoNoOrderTopUpAllowed(Profile profile, SiteCurrency currency, Double amount) {
        if (currency != JPY) {
            return true;
        }

        if (featureServiceClient.isEnabledForProfile(JPY_DEPO_NO_ORDER_TOP_UP, profile.getId())) {
            log.info("[JPY DEPO NO ORDER] Permitted JPY depo no order topup for amount {}, profile {}", amount, profile.getId());
            return amount <= MAX_JPY_NO_DEPO_TOP_UP_AMOUNT && profileAddressIsCountry(profile, Country.JP);
        } else {
            return false;
        }
    }

    private boolean profileAddressIsCountry(Profile profile, Country country) {
        return profile.getAddress() != null && profile.getAddress().getCountryIso3Code() != null && country.countryISO3code().equals(profile.getAddress().getCountryIso3Code());
    }

    private Optional<Long> getBalanceRecipientIfAvailable(Profile profile, SiteCurrency currency, Double amount) {
        if (isResidentInCountryAndWithoutExcessAccount(profile, Country.SG)) {
            log.info("[DEPO NO ORDER] Forced {} refund for Singaporean customer profile {}", currency, profile.getId());
            return empty();
        }

        if (isResidentInCountryAndWithoutExcessAccount(profile, Country.MY)) {
            log.info("[DEPO NO ORDER] Forced {} refund for Malaysian customer profile {}", currency, profile.getId());
            return empty();
        }

        if (!isJpyDepoNoOrderTopUpAllowed(profile, currency, amount)) {
            log.info("[JPY DEPO NO ORDER] Forced JPY refund for amount {}. profile {}", amount, profile.getId());
            return empty();
        }

        if (CURRENCIES_WITH_FORCED_REFUND.contains(currency)) {
            return empty();
        }

        Optional<AccountResponse> borderlessAccount = balanceClient.getActiveAccount(profile.getId());
        log.info("[DEPO NO ORDER] borderless account exists: {}", borderlessAccount.isPresent());
        if (borderlessAccount.isEmpty() || !borderlessAccount.get().isActive()) {
            return empty();
        } else {

            AccountResponse account = borderlessAccount.get();

            boolean isActive;

            if (featureServiceClient.assignForProfile(SKIP_EXISTING_BALANCE_CHECK, profile.getId())) {
                isActive = true;
                log.info("[DEPO NO ORDER] isActive, profile: {}: enabled with feature flag", profile.getId());
            } else {
                Optional<SiteCurrency> targetBalance = account.getBalances().stream()
                    .filter(BalanceValue::isVisible)
                    .map(BalanceValue::getCurrency)
                    .filter(currency::equals).findFirst();

                isActive = targetBalance.isPresent();

                log.info("[DEPO NO ORDER] target balance: {}, isActive: {}", targetBalance.orElse(null), isActive);
            }

            return isActive ? of(account.getRecipientId()) : empty();
        }
    }

    private boolean isResidentInCountryAndWithoutExcessAccount(Profile profile, Country country) {
        return excessMoneyConditionService.isApplicable(profile, country)
                && asiaGatewayClient.getExcessMoneyAccount(profile.getId()) == null;
    }

    private Account getOrCreateEmptyRecipient(Profile profile, SiteCurrency currency, Long bankAccountId) {
        Account recipient = new Account();
        Name name = new Name();
        name.setFullName(RECIPIENT_NAME + " " + currency.getCode());
        recipient.setType(AccountDetailsType.Empty.name());
        recipient.setName(name);
        recipient.setAddress(convertToRecipientAddress(profile.getAddress()));
        recipient.setProfileId(profile.getId());
        recipient.setCreatorId(profile.getUserId());
        recipient.setLegalEntityType(LegalEntityType.INSTITUTION);
        recipient.setCountry(profile.getAddress().getCountryIso2Code());
        recipient.setCurrency(getTargetCurrency(currency, bankAccountId).getCode());
        recipient.setActive(true);
        log.info("[DEPO NO ORDER] Creating recipient: {}", recipient.getName().getFullName());
        return accountDetailsClient.createAccount(recipient);
    }

    private Address convertToRecipientAddress(com.transferwise.profile.interfaces.Address profileAddress) {
        var address = new Address();
        address.setCountry(profileAddress.getCountryIso2Code());
        address.setFirstLine(profileAddress.getAddressFirstLine());
        address.setPostCode(profileAddress.getPostCode());
        address.setCity(profileAddress.getCity());
        address.setState(profileAddress.getStateCode());
        return address;
    }

    private void sendCustomerNotification(String notificationId, PublicTransferDto transfer, Profile profile) {
        kafkaNotificationClient.sendNotification(prepareCommand(notificationId, transfer, profile));
    }

    private TransferCreationCommand createTransferCommand(String quoteId, Long recipientId, Long userId, boolean balanceTopup) {
        TransferCreationCommand transferCreationCommand = new TransferCreationCommand();
        transferCreationCommand.setPaymentReference(balanceTopup ? TOPUP_REFERENCE : REFUND_REFERENCE);
        transferCreationCommand.setRecipientId(recipientId);
        transferCreationCommand.setTransferMetadata(getTransferMetadata());
        transferCreationCommand.setQuoteUuid(quoteId);
        transferCreationCommand.setUserId(userId);
        if (balanceTopup) {
            transferCreationCommand.setTransferAttributes(
                    ImmutableList.of(new TransferAttribute(INITIATION_FLOW.name(), OPS_TRANSFER.name()))
            );
        } else {
            transferCreationCommand.setTransferAttributes(
                    ImmutableList.of(new TransferAttribute(INITIATION_FLOW.name(), TRANSACTION_REFUND.name()))
            );
        }
        return transferCreationCommand;
    }

    private TransferCreationCommand createBalanceFallbackTransferCommand(String quoteId, Long recipientId, Long userId, Long bankTransactionId) {
        TransferCreationCommand transferCreationCommand = new TransferCreationCommand();
        transferCreationCommand.setPaymentReference(bssClient.getReference(bankTransactionId).orElse(BALANCE_FALLBACK_REFERENCE));
        transferCreationCommand.setRecipientId(recipientId);
        transferCreationCommand.setTransferMetadata(getTransferMetadata());
        transferCreationCommand.setQuoteUuid(quoteId);
        transferCreationCommand.setUserId(userId);
        transferCreationCommand.setTransferAttributes(ImmutableList.of(
                new TransferAttribute(INITIATION_FLOW.name(), BALANCE_INCOMING_DEPOSIT.name()),
                new TransferAttribute(TRANSFER_TYPE.name(), BALANCE_INCOMING_DEPOSIT.name()))
        );
        return transferCreationCommand;
    }

    private TransferMetadata getTransferMetadata() {
        TransferMetadata transferMetadata = new TransferMetadata();
        transferMetadata.setClientId(ACTOR);
        return transferMetadata;
    }

    private static CreateMessageCommand prepareCommand(String notificationId, PublicTransferDto transfer, Profile profile) {
        CreateMessageCommand command = CreateMessageCommand.builder().build();
        command.setId(UUID.randomUUID().toString());
        command.setNotificationId(notificationId);
        command.setProfileId(profile.getId());
        command.setUserId(profile.getUserId());
        command.setPayload(
                DepositIssueNotificationPayload.builder()
                        .transfer(
                                DepositIssueNotificationPayload.TransferInformation.builder()
                                        .source(
                                                AmountInformationPayload.builder()
                                                        .amount(transfer.getSourceValue())
                                                        .currency(transfer.getSourceCurrency())
                                                        .build()
                                        )
                                        .target(
                                                AmountInformationPayload.builder()
                                                        .amount(transfer.getTargetValue())
                                                        .currency(transfer.getTargetCurrency())
                                                        .build()
                                        )
                                        .build()
                        ).build()
        );
        return command;
    }

    private boolean isUserDeactivated(DeactivationUserState userState) {
        return !userState.getState().equals(DeactivationState.ACTIVE);
    }
}
