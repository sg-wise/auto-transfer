package com.transferwise.autotransfer.infrastructure.pipeline;

import com.google.common.collect.ImmutableList;
import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.account.interfaces.v2.parameters.EmptyAccount;
import com.transferwise.autotransfer.client.ClientException;
import com.transferwise.autotransfer.client.accountdetails.AccountDetailsClient;
import com.transferwise.autotransfer.client.approvedsender.ApprovedSenderClient;
import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient;
import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.bss.BssClient;
import com.transferwise.autotransfer.client.capability.CapabilityClient;
import com.transferwise.autotransfer.client.depositaccount.DepositAccountClient;
import com.transferwise.autotransfer.client.feature.Features;
import com.transferwise.autotransfer.client.notification.INotificationServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.autotransfer.client.quote.QuoteClient.QuoteType;
import com.transferwise.autotransfer.client.sepa.SepaClient;
import com.transferwise.autotransfer.client.transfer.PublicTransferClient;
import com.transferwise.autotransfer.infrastructure.service.DoubleApprovalService;
import com.transferwise.autotransfer.infrastructure.service.UserTagsService;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoneyRefundRule;
import com.transferwise.autotransfer.infrastructure.watchdog.MetricsTemplate;
import com.transferwise.autotransfer.model.DepositIssueParams;
import com.transferwise.autotransfer.model.notification.AmountInformationPayload;
import com.transferwise.autotransfer.model.notification.CreateMessageCommand;
import com.transferwise.autotransfer.model.notification.DepositIssueNotificationPayload;
import com.transferwise.autotransfer.service.messaging.domain.actor.Actor;
import com.transferwise.autotransfer.service.messaging.linking.AsyncLinkingClient;
import com.transferwise.autotransfer.service.messaging.transfer.AsyncTransferClient;
import com.transferwise.autotransfer.switchoff.AutoTransferSwitchOffContext;
import com.transferwise.autotransfer.switchoff.GlobalSwitchOffService;
import com.transferwise.common.domain.Country;
import com.transferwise.common.systemoption.domain.ISystemOptionService;
import com.transferwise.deposit.api.vo.AccountSettlementType;
import com.transferwise.deposit.api.vo.Balance;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.kycp.client.v2.DeactivationClientV2;
import com.transferwise.kycp.interfaces.DeactivationState;
import com.transferwise.kycp.interfaces.DeactivationUserStateV2;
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
import com.wise.linkstate.interfaces.legacy.LegacyLinkType;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.Objects;

import static com.transferwise.autotransfer.infrastructure.watchdog.MetricsTemplate.*;
import static com.transferwise.fx.payment.SiteCurrency.AED;
import static com.transferwise.fx.payment.SiteCurrency.BDT;
import static com.transferwise.fx.payment.SiteCurrency.BRL;
import static com.transferwise.fx.payment.SiteCurrency.CLP;
import static com.transferwise.fx.payment.SiteCurrency.CNY;
import static com.transferwise.fx.payment.SiteCurrency.CRC;
import static com.transferwise.fx.payment.SiteCurrency.EGP;
import static com.transferwise.fx.payment.SiteCurrency.EUR;
import static com.transferwise.fx.payment.SiteCurrency.GEL;
import static com.transferwise.fx.payment.SiteCurrency.GBP;
import static com.transferwise.fx.payment.SiteCurrency.HKD;
import static com.transferwise.fx.payment.SiteCurrency.IDR;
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
import static com.transferwise.fx.payment.SiteCurrency.PKR;
import static com.transferwise.fx.payment.SiteCurrency.RUB;
import static com.transferwise.fx.payment.SiteCurrency.THB;
import static com.transferwise.fx.payment.SiteCurrency.UAH;
import static com.transferwise.fx.payment.SiteCurrency.VND;
import static com.transferwise.fx.payment.SiteCurrency.ZAR;
import static com.transferwise.linking.constant.DepositIssueType.RANDOM_DEPOSIT;
import static com.transferwise.linking.constant.SenderIdentificationMethod.NOT_APPLICABLE;
import static com.transferwise.transfer.api.entity.enums.TransferAttributeType.INITIATION_FLOW;
import static com.transferwise.transfer.api.entity.enums.TransferAttributeType.TRANSFER_TYPE;
import static com.transferwise.transfer.api.entity.enums.TransferAttributeValue.BALANCE_INCOMING_DEPOSIT;
import static com.transferwise.transfer.api.entity.enums.TransferAttributeValue.OPS_TRANSFER;
import static com.transferwise.transfer.api.entity.enums.TransferAttributeValue.TRANSACTION_REFUND;
import static java.util.Optional.empty;
import static java.util.Optional.of;

@Slf4j
@Component
public class DepositIssueTransferPipeline implements AutoTransferPipeline<DepositIssueParams> {

    private static final List<SiteCurrency> CURRENCIES_WITH_FORCED_REFUND = ImmutableList.of(
        AED, BDT, BRL, CLP, CNY, CRC, EGP, GEL, HKD, IDR, INR, KES, LKR,
        MAD, MXN, MYR, NGN, NPR, PEN, PKR, RUB, THB, UAH, VND, ZAR);

    private static final String ACTOR = "auto-transfer";
    private static final String RECIPIENT_NAME = "Wise";
    private static final String PAYIN_CHANNEL = "BANK_TRANSFER";

    // Transfer references
    private static final String TOPUP_REFERENCE = "AutoCredit";
    private static final String REFUND_REFERENCE = "AutoRefund";
    private static final String BALANCE_FALLBACK_REFERENCE = "Balance topup";
    private static final String D_REF_TOP_UP_REFERENCE = "D Ref topup";

    // Link remarks
    private static final String BALANCE_TOPUP_REMARK = "Deposit no order - topup";
    private static final String BALANCE_FALLBACK_REMARK = "Deposit no order - topup - BALANCE_FALLBACK";
    private static final String REFUND_TRANSFER_REMARK = "Deposit no order - refund";
    private static final String BALANCE_FALLBACK_REFUND_REMARK = "Deposit no order - refund - BALANCE_FALLBACK";
    static final String BREF_REFUND_REMARK = "BREF mismatch refund";
    private static final String VIA_ASA_REMARK = " via ASA";
    private static final String VIA_RANDOM_DEPO_REMARK = " via random depo automation";
    private static final String VIA_RANDOM_DEPO_REMARK_SEPA = VIA_RANDOM_DEPO_REMARK + " - sepa";

    // Notifications
    private static final String ADMIN_NO_PAYMENT_REFUND = "admin-no-payment-refund";
    private static final String ADMIN_DEPO_NO_ORDER_BALANCE = "admin-depo-no-order-balance";

    //Features
    static final String SKIP_EXISTING_BALANCE_CHECK = "skip-existing-balance-check";

    private static final String BALANCE_FALLBACK_REFUND_FULLY_ENABLED = "BALANCE_FALLBACK_REFUND_FULLY_ENABLED";
    private static final String BALANCE_FALLBACK_REFUND_PARTIALLY_ENABLED = "BALANCE_FALLBACK_REFUND_PARTIALLY_ENABLED";
    private static final String BALANCE_CHECK_SHOULD_TRIGGER_REFUND_FEATURE = "BALANCE_CHECK_SHOULD_TRIGGER_REFUND_FEATURE";

    private static final Set<String> BALANCE_FALLBACK_REFUND_ENABLED_CURRENCIES = Set.of(GBP.name());
    private static final Set<String> BALANCE_FALLBACK_REFUND_PARTIALLY_ENABLED_CURRENCIES = Set.of(EUR.name());

    private static final String RANDOM_DEPOSIT_LOG_PREFIX = "RANDOM DEPOSIT";
    private static final String RANDOM_DEPOSIT_REFUND_REASON = "unknown sender detected";

    public static final int MAX_JPY_NO_DEPO_TOP_UP_AMOUNT = 1000000;

    private static final Set<Long> BRL_PAGAMENTOS_BANK_ACCOUNT_IDS = Set.of(
        1487L, // BV Pagamentos
        1335L,  // JPM Pagamentos
        2131L, // StarkBank Pagamentos
        2283L // StarkInfra Pagamentos
    );

    private static final Set<Long> BRL_CORRETORA_BANK_ACCOUNT_IDS = Set.of(
        1340L, // BV Corretora
        1212L,  // JPM Corretora
        1900L, // BV Corretora Wise Platform
        323L // Wise Balance BRL
    );

    @Autowired
    DeactivationClientV2 deactivationClient;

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
    GetExcessMoneyRefundRule getExcessMoneyRefundRule;

    @Autowired
    DepositAccountClient depositAccountClient;

    @Autowired
    BssClient bssClient;

    @Autowired
    INotificationServiceClient kafkaNotificationClient;

    @Autowired
    ApprovedSenderClient approvedSenderClient;

    @Autowired
    DoubleApprovalService doubleApprovalService;

    @Autowired
    Features features;

    @Autowired
    GlobalSwitchOffService globalSwitchOffService;

    @Autowired
    CapabilityClient capabilityClient;

    @Autowired
    SepaClient sepaclient;

    @Autowired
    MetricsTemplate metricsTemplate;

    @Autowired
    ISystemOptionService systemOptionService;

    @Override
    public void process(DepositIssueParams params, long processingTriesCount, Actor actor) {
        log.info("[DEPO NO ORDER] processing message: {}", params);

        SiteCurrency currency = SiteCurrency.valueOf(params.getCurrency());
        if (globalSwitchOffService.isOff(new AutoTransferSwitchOffContext(currency, params.getBankAccountId(), params.getSenderProfileId()))) {
            log.info("[global-switch-off] BankAccountId {} and Currency {} is turned off, skipping processing for transferId: {}; bankTransactionId: {}.",
                params.getBankAccountId(), params.getCurrency(), params.getTransferId(), params.getBankTransactionId());
            return;
        }

        if (processingTriesCount > 4) {
            log.info("[DEPO NO ORDER] Task {} for transaction #{} failed 4 times, mark as DONE", params, params.getBankTransactionId());
            return;
        }

        boolean manual = params.getIdentifiedBy() == SenderIdentificationMethod.MANUAL;
        if (manual && !(actor instanceof Actor.BackofficeActor)) {
            log.error("[DEPO NO ORDER] This user cannot create transfer");
            throw new RuntimeException("This user cannot create transfer");
        }

        Profile profile = profileClient.getProfileById(params.getSenderProfileId());
        if (!params.getLinkAsLossRefund() && manual && userTagsService.hasUserAnyProblematicLossTag(profile.getUserId())) {
            throw new RuntimeException("This customer has problematic tags.");
        }

        UUID eventId = params.getEventId();
        if (isRandomDeposit(params, actor)) {
            refundRandomDeposit(params, eventId, profile);
            return;
        }

        BigDecimal amount = BigDecimal.valueOf(params.getAmount());

        Optional<Long> transferId;
        if (Boolean.TRUE.equals(params.getShouldRefundDirectly())) {
            transferId = performRefund(
                profile,
                params,
                eventId,
                actor,
                "shouldRefundDirectly is true in the DepositIssueFound params for transaction #" + params.getBankTransactionId(),
                REFUND_TRANSFER_REMARK
            );

        } else {
            transferId = switch (params.getIssueType()) {
                case B_REF_MISMATCH -> createBrefMismatchRefundTransferAndLink(params, profile, eventId, actor);
                case BALANCE_FALLBACK -> createBalanceFallbackTransferAndLink(params, profile, currency, amount, eventId, actor);
                case D_REF_TOP_UP -> createDRefTopUpTransferAndLink(params, profile, currency, amount, eventId, actor);
                default -> createDepoNoOrderOrRefundTransferAndLink(params, profile, currency, amount, eventId, actor);
            };
        }

        if (transferId.isPresent() && Boolean.TRUE.equals(params.getCreateSenderAccount())) {

            if (actor instanceof Actor.BackofficeActor backofficeActor) {
                approvedSenderClient.saveApprovedSender(
                    params.getBankTransactionId(),
                    transferId.get(),
                    backofficeActor
                );
            } else {
                log.error("Non-backoffice actor '{}' attempted to create ASA for deposit '{}' with transfer '{}'",
                    actor, params.getBankTransactionId(), transferId.get());
            }
        }

        log.info("[DEPO NO ORDER] message processed: {}", params);
    }

    private Optional<Long> createBrefMismatchRefundTransferAndLink(DepositIssueParams params, Profile profile, UUID eventId, Actor actor) {
        return performRefund(profile, params, eventId, actor, "forced refund for deposit with BREF", BREF_REFUND_REMARK);
    }

    private Optional<Long> createDepoNoOrderOrRefundTransferAndLink(DepositIssueParams params, Profile profile, SiteCurrency currency, BigDecimal amount, UUID eventId, Actor actor) {
        try {
            long balanceRecipientId = eligibleBalanceRecipientForAutoTransfer(params, profile, currency, amount.doubleValue());

            PublicTransferDto createdTransfer = createTransferWithQuote(
                profile,
                currency,
                amount,
                balanceRecipientId,
                eventId,
                params.getBankAccountId(),
                params.getLinkAsLossRefund()
            );

            sendCustomerNotification(ADMIN_DEPO_NO_ORDER_BALANCE, createdTransfer, profile);

            DoubleApprovalResponse doubleApprovalResponse = shouldRequireDoubleApproval(params, actor, createdTransfer.getId());
            sendCreateLinkEvent(params, createdTransfer.getId(), actor, doubleApprovalResponse, BALANCE_TOPUP_REMARK);

            return Optional.of(createdTransfer.getId());

        } catch (BalanceTopupNotPossibleException e) {
            return performRefund(profile, params, eventId, actor, e.getMessage(), REFUND_TRANSFER_REMARK);
        }
    }

    private Optional<Long> createBalanceFallbackTransferAndLink(DepositIssueParams params, Profile profile, SiteCurrency currency, BigDecimal amount, UUID eventId, Actor actor) {
        try {
            long balanceRecipientId = eligibleBalanceRecipientForAutoTransfer(params, profile, currency, amount.doubleValue());
            return performBalanceFallback(profile, params, currency, amount, balanceRecipientId, eventId, actor);

        } catch (BalanceTopupNotPossibleException e) {
            if (Boolean.TRUE.equals(params.getIsAutoRefundable())) {
                return performRefund(profile, params, eventId, actor, e.getMessage(), BALANCE_FALLBACK_REFUND_REMARK);
            }

            log.info("[DEPO NO ORDER] [Balance Fallback] Refund will not be created for deposit {} and profile {}, because {}",
                params.getBankTransactionId(), params.getSenderProfileId(), e.getMessage());

            return Optional.empty();
        }
    }

    private Optional<Long> createDRefTopUpTransferAndLink(DepositIssueParams params, Profile profile, SiteCurrency currency, BigDecimal amount, UUID eventId, Actor actor) {
        try {
            long balanceRecipientId = eligibleBalanceRecipientForAutoTransfer(params, profile, currency, amount.doubleValue(), true);
            return performDRefTopUp(profile, params, currency, amount, balanceRecipientId, eventId, actor);

        } catch (BalanceTopupNotPossibleException e) {
            log.info("[D REF TOP UP] - #{} - d-ref top ups are not auto refundable and profile {}, because {}", params.getBankTransactionId(),
                params.getSenderProfileId(), e.getMessage());
            return Optional.empty();
        }
    }

    private Optional<Long> performDRefTopUp(Profile profile, DepositIssueParams params, SiteCurrency currency, BigDecimal amount, long balanceRecipientId, UUID event, Actor actor) {
        QuoteClient.QuoteResponse quoteResponse = quoteClient.newQuoteWithRecipient(currency, currency, amount, profile, balanceRecipientId, QuoteType.RECEIVE, QuoteClient.ConfigurationOverrides.noOverrides());

        log.info("[D REF TOP UP] Quote id: {}", quoteResponse.getId());

        long transferId = publicTransferClient.createTransfer(createTopUpTransferCommandWithDefaultReference(quoteResponse.getId(), balanceRecipientId, profile.getUserId(), params.getBankTransactionId(), D_REF_TOP_UP_REFERENCE), event).getId();

        sendCreateLinkEvent(params, transferId, actor, null, D_REF_TOP_UP_REFERENCE);

        metricsTemplate.registerDepositIssueCounter(DREF_TOP_UP);

        return Optional.of(transferId);
    }

    private Optional<Long> performBalanceFallback(Profile profile, DepositIssueParams params, SiteCurrency currency, BigDecimal amount, long balanceRecipientId, UUID eventId, Actor actor) throws BalanceTopupNotPossibleException {
        try {
            if (!depositAccountClient.hasActiveBalanceDetails(profile.getId(), currency)) {
                log.info("No active balance details for profile_id={} and currency={}, skipping BALANCE_FALLBACK", profile.getId(), currency);
                if (isEnabledForCurrency(BALANCE_FALLBACK_REFUND_FULLY_ENABLED, currency, BALANCE_FALLBACK_REFUND_ENABLED_CURRENCIES)) {
                    throw new BalanceTopupNotPossibleException("no active balance details for profile and currency");
                }

                if (isEnabledForCurrency(BALANCE_FALLBACK_REFUND_PARTIALLY_ENABLED, currency, BALANCE_FALLBACK_REFUND_PARTIALLY_ENABLED_CURRENCIES)) {
                    if (features.assignForProfile(BALANCE_CHECK_SHOULD_TRIGGER_REFUND_FEATURE, profile.getId())) {
                        throw new BalanceTopupNotPossibleException("no active balance details for profile and currency");
                    }
                }

                String eligibility = params.getIsAutoRefundable() ? "ELIGIBLE" : "INELIGIBLE";
                log.info("[BALANCE FALLBACK] [AUTO REFUND] [{}] #{} - currency: {}.",
                    eligibility, params.getBankTransactionId(), currency);

                metricsTemplate.registerDepositIssueCounter(BALANCE_FALLBACK_SKIP);
                return Optional.empty();
            }

            QuoteClient.QuoteResponse quoteResponse = quoteClient.newQuoteWithRecipient(currency, currency, amount, profile, balanceRecipientId, QuoteType.RECEIVE, QuoteClient.ConfigurationOverrides.noOverrides());

            log.info("[BALANCE FALLBACK] Quote id: {}", quoteResponse.getId());

            long transferId = publicTransferClient.createTransfer(createTopUpTransferCommandWithDefaultReference(quoteResponse.getId(), balanceRecipientId, profile.getUserId(), params.getBankTransactionId(), BALANCE_FALLBACK_REFERENCE), eventId).getId();

            sendCreateLinkEvent(params, transferId, actor, null, BALANCE_FALLBACK_REMARK);

            metricsTemplate.registerDepositIssueCounter(BALANCE_FALLBACK_ENTRY);

            return Optional.of(transferId);

        } catch (Exception e) {
            metricsTemplate.registerDepositIssueCounter(BALANCE_FALLBACK_ERROR);
            throw e;
        }
    }

    private Optional<Long> performRefund(Profile profile, DepositIssueParams params, UUID eventId, Actor actor, String reason, String remark) {
        recordTransactionRefund(params, "DEPO NO ORDER", reason);
        PublicTransferDto transfer = refundAndGetCancelledTransfer(params, eventId, actor, profile, remark);

        sendCustomerNotification(ADMIN_NO_PAYMENT_REFUND, transfer, profile);
        return Optional.of(transfer.getId());
    }

    private void refundRandomDeposit(DepositIssueParams params, UUID eventId, Profile profile) {
        recordTransactionRefund(params, RANDOM_DEPOSIT_LOG_PREFIX, RANDOM_DEPOSIT_REFUND_REASON);

        String remarkSuffix = EUR.name().equals(params.getCurrency()) && sepaclient.isAutomaticReturn(params.getBankTransactionId())
            ? VIA_RANDOM_DEPO_REMARK_SEPA
            : VIA_RANDOM_DEPO_REMARK;
        String remark = REFUND_TRANSFER_REMARK + remarkSuffix;

        refundAndGetCancelledTransfer(params, eventId, Actor.ServiceActor.create(), profile, remark);
    }

    private boolean isRandomDeposit(DepositIssueParams params, Actor actor) {
        return RANDOM_DEPOSIT.equals(params.getIssueType()) &&
            NOT_APPLICABLE.equals(params.getIdentifiedBy()) &&
            actor instanceof Actor.ServiceActor;
    }

    private PublicTransferDto refundAndGetCancelledTransfer(DepositIssueParams params, UUID eventId, Actor actor, Profile profile, String remark) {
        SiteCurrency currency = SiteCurrency.valueOf(params.getCurrency());
        BigDecimal amount = BigDecimal.valueOf(params.getAmount());

        Account recipient = getOrCreateEmptyRecipient(profile, currency, params.getBankAccountId());
        PublicTransferDto transfer = createRefundTransferWithQuote(profile, currency, amount, recipient.getId(), eventId, params.getBankAccountId());

        triggerRefundByCancellingTransfer(transfer.getId());

        DoubleApprovalResponse doubleApproval = shouldRequireDoubleApproval(params, actor, transfer.getId());
        sendCreateLinkEvent(params, transfer.getId(), actor, doubleApproval, remark);

        return transfer;
    }

    private static void recordTransactionRefund(DepositIssueParams params, String logPrefix, String reason) {
        log.info("[{}] Refund transfer will be created for deposit {} - {} and profile {}, because {}",
            logPrefix, params.getBankTransactionId(), params.getCurrency(), params.getSenderProfileId(), reason);
    }

    public void eligibleBalanceRecipientForAutoTransfer(DepositIssueParams params) throws BalanceTopupNotPossibleException {
        SiteCurrency currency = SiteCurrency.valueOf(params.getCurrency());
        if (globalSwitchOffService.isOff(new AutoTransferSwitchOffContext(currency, params.getBankAccountId(), params.getSenderProfileId()))) {
            log.info("[global-switch-off] BankAccountId {} and Currency {} is turned off, skipping processing for transferId: {}; bankTransactionId: {}.",
                params.getBankAccountId(), params.getCurrency(), params.getTransferId(), params.getBankTransactionId());
            throw new BalanceTopupNotPossibleException("Global switch off");
        }
        Profile profile = profileClient.getProfileById(params.getSenderProfileId());
        BigDecimal amount = BigDecimal.valueOf(params.getAmount());
        eligibleBalanceRecipientForAutoTransfer(params, profile, currency, amount.doubleValue());
    }

    private long eligibleBalanceRecipientForAutoTransfer(DepositIssueParams params, Profile profile, SiteCurrency currency, Double amount) throws BalanceTopupNotPossibleException {
        return eligibleBalanceRecipientForAutoTransfer(params, profile, currency, amount, false);
    }

    private long eligibleBalanceRecipientForAutoTransfer(DepositIssueParams params, Profile profile, SiteCurrency currency, Double amount, boolean isDRef) throws BalanceTopupNotPossibleException {
        if (!params.getLinkAsLossRefund() && isUserDeactivated(Objects.requireNonNull(deactivationClient.getUserStateV2(profile.getUserId()).block()))) {
            metricsTemplate.registerDepositIssueCounter(USER_NOT_ACTIVE);
            throw new BalanceTopupNotPossibleException("User #" + profile.getUserId() + " is not active");
        }

        if (!capabilityClient.isCapabilityPermittedDepositToBalance(profile)) {
            throw new BalanceTopupNotPossibleException("Deposit to balance capability is disabled for user #" + profile.getUserId() + " and profile #" + profile.getId());
        }

        boolean withinLimits = isCurrencyAndAmountTopUpWithinLimits(profile, currency, amount, isDRef);
        if (!withinLimits) {
            throw new BalanceTopupNotPossibleException("currency and amount not eligible for top up");
        }

        return getBalanceLevelRecipientIfAvailable(params, profile, currency)
            .or(() -> getProfileLevelRecipientIfAvailable(profile, currency))
            .orElseThrow(() -> new BalanceTopupNotPossibleException("no active balance for this profile and currency"));
    }

    SiteCurrency getTargetCurrency(SiteCurrency sourceCurrency, Long bankAccountId) {
        return sourceCurrency == SiteCurrency.BRL ? getTargetCurrencyForBrlDeposit(bankAccountId) : sourceCurrency;
    }

    private SiteCurrency getTargetCurrencyForBrlDeposit(Long bankAccountId) {
        if (BRL_PAGAMENTOS_BANK_ACCOUNT_IDS.contains(bankAccountId)) {
            return SiteCurrency.BRL;
        } else if (BRL_CORRETORA_BANK_ACCOUNT_IDS.contains(bankAccountId)) {
            return SiteCurrency.USD;
        } else {
            throw new UnknownBrlBankAccountIdException(bankAccountId);
        }
    }

    private boolean isCurrencyAndAmountTopUpWithinLimits(Profile profile, SiteCurrency currency, Double amount, boolean isDRef) {
        if (isResidentInCountryAndWithoutExcessAccount(profile, Country.SG)) {
            log.info("[DEPO NO ORDER] Forced {} refund for Singaporean customer profile {}, as it exceeded regulatory limit defined in SingaporeLimitProvider",
                currency, profile.getId());
            return false;
        }

        if (isResidentInCountryAndWithoutExcessAccount(profile, Country.MY)) {
            log.info("[DEPO NO ORDER] Forced {} refund for Malaysian customer profile {}, as it exceeded regulatory limit defined in MalaysiaExcessMoneyRefundRule",
                currency, profile.getId());
            return false;
        }

        if (!isJpyDepoNoOrderTopUpAllowed(profile, currency, amount)) {
            log.info("[JPY DEPO NO ORDER] Forced JPY refund for amount {}. profile {}, as it exceeded regulatory limit defined in JapanLimitProvider",
                amount, profile.getId());
            return false;
        }

        // DREF is an explicit sender opt-in (CRC-verified profile ID in remark) — forced-refund does not apply.
        return !CURRENCIES_WITH_FORCED_REFUND.contains(currency) || isDRef;
    }

    private PublicTransferDto createTransferWithQuote(Profile profile, SiteCurrency currency, BigDecimal amount, Long recipientId, UUID eventId, Long bankAccountId, boolean linkAsLossRefund) throws BalanceTopupNotPossibleException {
        SiteCurrency targetCurrency = getTargetCurrency(currency, bankAccountId);
        QuoteType quoteType = !linkAsLossRefund || currency != targetCurrency ? QuoteType.REGULAR : QuoteType.OPS; // OPS type has no fees and validation
        QuoteClient.QuoteResponse quoteResponse;
        try {
            quoteResponse = quoteClient.newQuoteWithRecipient(currency, targetCurrency, amount, profile, recipientId, quoteType, QuoteClient.ConfigurationOverrides.noOverrides());
            validateQuoteAmountFeeRatio(quoteResponse, amount);
        } catch (RuntimeException e) {
            if (isTransientException(e)) {
                throw e;
            } else {
                throw new BalanceTopupNotPossibleException("new quote request failed with '%s'".formatted(e.getMessage()));
            }
        }
        log.info("[DEPO NO ORDER] Quote id: {}", quoteResponse.getId());
        try {
            TransferCreationCommand command = createTransferCommand(quoteResponse.getId(), recipientId, profile.getUserId(), true);
            return publicTransferClient.createTransfer(command, eventId);
        } catch (RuntimeException e) {
            if (isTransientException(e)) {
                throw e;
            } else {
                throw new BalanceTopupNotPossibleException("balance transfer creation failed with '%s'".formatted(e.getMessage()));
            }
        }
    }

    private boolean isTransientException(RuntimeException ex) {
        return ex instanceof ClientException clientException && clientException.isTransient();
    }

    private PublicTransferDto createRefundTransferWithQuote(Profile profile, SiteCurrency currency, BigDecimal amount, Long recipientId, UUID eventId, Long bankAccountId) {
        SiteCurrency targetCurrency = getTargetCurrency(currency, bankAccountId);
        QuoteType quoteType = currency != targetCurrency ? QuoteType.REGULAR : QuoteType.OPS; // OPS type has no fees and validation

        QuoteClient.QuoteResponse quoteResponse = quoteClient.newQuoteWithRecipient(currency, targetCurrency, amount, profile, null, quoteType, QuoteClient.ConfigurationOverrides.noOverrides());

        log.info("[DEPO NO ORDER] Quote id: {}", quoteResponse.getId());

        TransferCreationCommand command = createTransferCommand(quoteResponse.getId(), recipientId, profile.getUserId(), false);
        return publicTransferClient.createTransfer(command, eventId);
    }

    private void validateQuoteAmountFeeRatio(QuoteClient.QuoteResponse quoteResponse, BigDecimal amount) throws BalanceTopupNotPossibleException {
        BigDecimal totalFee = quoteResponse.getPaymentOptions().stream()
            .filter(po -> po.getPayIn().equals(PAYIN_CHANNEL))
            .map(po -> po.getFee().getTotal()).findFirst()
            .orElse(BigDecimal.valueOf(0.0));
        BigDecimal twentyPercentOfAmount = amount.divide(BigDecimal.valueOf(5.0));
        if (totalFee.compareTo(twentyPercentOfAmount) > 0) {
            throw new BalanceTopupNotPossibleException("fee would be relatively high");
        }
    }

    private void triggerRefundByCancellingTransfer(Long transferId) {
        asyncTransferClient.publishCancelInitiatedEvent(transferId, ACTOR);
    }

    private void sendCreateLinkEvent(
        DepositIssueParams params,
        long transferId,
        Actor reviewer,
        DoubleApprovalResponse doubleApprovalResponse,
        String remark
    ) {
        StringBuilder remarkBuilder = new StringBuilder();
        boolean confirmLink = true;
        if (doubleApprovalResponse != null && doubleApprovalResponse.isRequired()) {
            remarkBuilder.append(StringUtils.defaultIfEmpty(doubleApprovalResponse.getRemark(), "Double approval required"));
            remarkBuilder.append(" - ");
            confirmLink = !doubleApprovalResponse.isRequired();
        }

        remarkBuilder.append(remark);

        if (params.getIdentifiedBy() == SenderIdentificationMethod.APPROVED_SENDER_ACCOUNT) {
            remarkBuilder.append(VIA_ASA_REMARK);
        }

        asyncLinkingClient.publishCreateLinksCommand(
            transferId,
            params.getBankTransactionId(),
            params.getCurrency(),
            params.getAmount(),
            remarkBuilder.toString(),
            reviewer,
            confirmLink
        );
    }

    private boolean isJpyDepoNoOrderTopUpAllowed(Profile profile, SiteCurrency currency, Double amount) {
        if (currency != JPY) {
            return true;
        }

        return amount <= MAX_JPY_NO_DEPO_TOP_UP_AMOUNT && profileAddressIsCountry(profile, Country.JP);
    }

    private boolean profileAddressIsCountry(Profile profile, Country country) {
        return profile.getAddress() != null && profile.getAddress().getCountryIso3Code() != null && country.countryISO3code().equals(profile.getAddress().getCountryIso3Code());
    }

    private Optional<Long> getBalanceLevelRecipientIfAvailable(DepositIssueParams params, Profile profile, SiteCurrency currency) {
        if (!DepositIssueType.DEPOSIT_NO_ORDER.equals(params.getIssueType())) {
            log.info("[DEPO NO ORDER] Issue type is not DEPOSIT_NO_ORDER. Cannot use balance-level recipient.");
            return empty();
        }

        var creditorAccountNumber = bssClient.getCreditorAccountNumber(params.getBankTransactionId());
        if (creditorAccountNumber.isEmpty()) {
            log.info("[DEPO NO ORDER] " +
                "No creditor account number found for bank transaction id {}. " +
                "Cannot use balance-level recipient.", params.getBankTransactionId());

            return empty();
        }

        log.info("[DEPO NO ORDER] Found creditor account number for bank transaction id {}.", params.getBankTransactionId());

        var depositAccounts = depositAccountClient.getActiveDepositAccounts(profile.getId(), currency, AccountSettlementType.BALANCE);
        if (depositAccounts.isEmpty()) {
            log.info("[DEPO NO ORDER] " +
                "No active deposit-account found for profile id {} and currency {} of settlement balance. " +
                "Cannot use balance-level recipient.", profile.getId(), currency);

            return empty();
        }

        log.info("[DEPO NO ORDER] Found {} deposit-accounts for profile id {} and currency {} of settlement balance.",
            depositAccounts.size(), profile.getId(), currency);

        var depositAccount = depositAccounts.stream()
            .filter(account -> account.getAccountNumber().equals(creditorAccountNumber.get().value()))
            .findFirst();

        if (depositAccount.isEmpty()) {
            log.info("[DEPO NO ORDER] " +
                "No deposit-account found that matches creditor account number from bank transaction id for profile id {} and currency {}. " +
                "Cannot use balance-level recipient.", profile.getId(), currency);

            return empty();
        }

        log.info("[DEPO NO ORDER] Found matching deposit-account with id {} for profile id {} and currency {}.",
                depositAccount.get().getId(), profile.getId(), currency);

        var group = depositAccount.get().getGroup();
        if (group == null || group.getId() == null) {
            log.info("[DEPO NO ORDER] " +
                "Deposit-account with id {} has no group or candidate group id is null" +
                "Cannot use balance-level recipient.", depositAccount.get().getId());

            return empty();
        }

        var balance = group.getBalanceForCurrency(currency);
        if (balance.isEmpty()) {
            log.info("[DEPO NO ORDER] " +
                "No balances found in deposit-account from group {} that matches currency {}. " +
                "Cannot use balance-level recipient.", group, currency);

            return empty();
        }

        var recipientId = balance.map(Balance::id)
            .flatMap(id -> balanceClient.getBalance(profile.getId(), id))
            .filter(balanceValue -> balanceValue.getCurrency().equals(currency))
            .map(com.wise.balance.interfaces.vo.v4.BalanceValue::getRecipientId);

        recipientId.ifPresent(id -> log.info("[DEPO NO ORDER] Using balance-level recipient " +
            "for profile {} and recipient {}", profile.getId(), id));

        return recipientId;
    }

    private Optional<Long> getProfileLevelRecipientIfAvailable(Profile profile, SiteCurrency currency) {
        Optional<AccountResponse> borderlessAccount = balanceClient.getActiveAccount(profile.getId());
        log.info("[DEPO NO ORDER] borderless account exists: {}", borderlessAccount.isPresent());
        if (borderlessAccount.isEmpty() || !borderlessAccount.get().isActive()) {
            return empty();
        } else {

            AccountResponse account = borderlessAccount.get();

            boolean isActive;

            if (features.assignForProfile(SKIP_EXISTING_BALANCE_CHECK, profile.getId())) {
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

            if (isActive) {
                log.info("[DEPO NO ORDER] Using profile-level recipient for profile {} and recipient {}" , profile.getId(), account.getRecipientId());
                return of(account.getRecipientId());
            }

            return empty();
        }
    }

    private boolean isResidentInCountryAndWithoutExcessAccount(Profile profile, Country country) {
        return getExcessMoneyRefundRule.hasApplicableRule(profile, country)
            && asiaGatewayClient.getExcessMoneyAccount(profile.getId()) == null;
    }

    private Account getOrCreateEmptyRecipient(Profile profile, SiteCurrency currency, Long bankAccountId) {
        EmptyAccount emptyAccount = new EmptyAccount();
        emptyAccount.setUserId(profile.getUserId());
        emptyAccount.setProfileId(profile.getId());
        emptyAccount.setName(RECIPIENT_NAME + " " + currency.getCode());
        emptyAccount.setCurrency(getTargetCurrency(currency, bankAccountId).getCode());

        log.info("[DEPO NO ORDER] Creating empty recipient: {}", emptyAccount.getName());
        return accountDetailsClient.createEmptyAccount(emptyAccount);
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

    private TransferCreationCommand createTopUpTransferCommandWithDefaultReference(String quoteId, Long recipientId, Long userId, Long bankTransactionId, String paymentReference) {
        TransferCreationCommand transferCreationCommand = new TransferCreationCommand();
        transferCreationCommand.setPaymentReference(bssClient.getReference(bankTransactionId).orElse(paymentReference));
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

    private boolean isUserDeactivated(DeactivationUserStateV2 userState) {
        return !userState.getState().equals(DeactivationState.ACTIVE);
    }

    private DoubleApprovalResponse shouldRequireDoubleApproval(DepositIssueParams params, Actor reviewer, Long transferId) {
        return doubleApprovalService.shouldRequireDoubleApproval(
            params.getIdentifiedBy() == SenderIdentificationMethod.MANUAL,
            params.getBankTransactionId(),
            transferId,
            LegacyLinkType.RECEIVE,
            reviewer
        );
    }

    /**
     * Checks if the given currency is enabled for the specified key.
     * Uses {@code defaultCurrencies} as a fallback if the system option is not configured.
     */
    public boolean isEnabledForCurrency(String key, SiteCurrency value, Set<String> defaultCurrencies) {
        return systemOptionService.getOptionAsSet(key, defaultCurrencies).contains(value.name());
    }
}
