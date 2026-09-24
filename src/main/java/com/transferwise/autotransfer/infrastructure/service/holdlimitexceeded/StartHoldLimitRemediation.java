package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.autotransfer.client.accountdetails.AccountDetailsClient;
import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient;
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel;
import com.transferwise.autotransfer.client.notification.INotificationServiceClient;
import com.transferwise.autotransfer.infrastructure.service.MCADeactivationLogService;
import com.transferwise.autotransfer.infrastructure.service.MCADeactivationService;
import com.transferwise.autotransfer.infrastructure.service.NotificationHandlerService;
import com.transferwise.autotransfer.infrastructure.service.common.BalanceService;
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.TransferFromBalanceReservationCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.OpenHoldLimitBreachTaskCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand;
import com.transferwise.autotransfer.service.messaging.notification.Notification;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.tasks.ITaskDataSerializer;
import com.transferwise.tasks.ITasksService;
import com.wise.balance.interfaces.vo.MoneyValue;
import com.wise.service.task.interfaces.Money;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.transferwise.autotransfer.persistence.model.MCADeactivationLog.activationStatus.ACTIVATE;

@Component
@Slf4j
@AllArgsConstructor
public class StartHoldLimitRemediation {

    private final AsiaGatewayClient asiaGatewayClient;
    private final AccountDetailsClient accountDetailsClient;
    private final NotificationHandlerService notificationHandlerService;
    private final INotificationServiceClient notificationServiceClient;
    private final ProfileService profileService;
    private final CreateBalanceReservation createBalanceReservation;
    private final ITaskDataSerializer taskDataSerializer;
    private final ITasksService tasksService;
    private final GetExcessMoney getExcessMoney;
    private final BalanceService balanceService;
    private final NotificationService notificationService;
    private final MCADeactivationLogService mcaDeactivationLogService;
    private final MCADeactivationService mcaDeactivationService;

    private static final Map<Country, List<SiteCurrency>> VALID_CURRENCIES_FOR_PROFILE_COUNTRY = Map.of(
        Country.MY, List.of(SiteCurrency.MYR),
        Country.SG, List.of(SiteCurrency.SGD, SiteCurrency.NZD, SiteCurrency.AUD, SiteCurrency.USD, SiteCurrency.GBP, SiteCurrency.EUR)
    );

    public void execute(StartHoldLimitRemediationCommand command) {

        var excessMoney = getExcessMoney.execute(command.profileId());

        if (excessMoney.isEmpty()) {
            log.info("Excess money for profile with id {} does not exist. Skip task creation", command.profileId());
            return;
        }

        if (!excessMoney.get().exceedsRemediationThreshold()) {
            log.info("Profile {} has excess money but does not exceed remediation trigger threshold. Skip remediation", command.profileId());
            return;
        }

        // activate MCA if deactivated for balance reservation to work
        activateMcaIfDeactivated(command.profileId());

        if (SiteCurrency.SGD == excessMoney.get().getExcessAmountInLimitCurrency().getCurrency()) {
            // overrides the command with balance with most balance
            command = getCommandWithHighestBalance(command, excessMoney.get());
        }

        Long balanceReservationId = createBalanceReservation.reserve(command.profileId(),
                command.depositEventBalanceId(),
                command.depositEventGroupId(),
                command.launchpadTaskAmountCurrency(),
                command.launchpadTaskAmountValue(),
                command.reservationIdempotencyId());

        ExcessMoneyAccountModel externalAccount = asiaGatewayClient.getExcessMoneyAccount(command.profileId());

        if (externalAccount == null) {
            createHoldLimitBreachTask(balanceReservationId, command, excessMoney.get());
            return;
        }

        Profile profile = profileService.getProfileById(externalAccount.getUserProfileId());
        if (isValidExternalAccountForProfile(profile, externalAccount)) {
            log.info("[StartHoldLimitRemediation] Valid external account found for profile {}, scheduling transfer to recipient {}",
                command.profileId(), externalAccount.getRecipientId());
            scheduleTransfer(command.profileId(), externalAccount.getRecipientId(), balanceReservationId);
            return;
        }

        processInvalidExternalAccountForProfile(profile, externalAccount);
        createHoldLimitBreachTask(balanceReservationId, command, excessMoney.get());
    }

    private boolean isValidExternalAccountForProfile(Profile profile, ExcessMoneyAccountModel externalAccount) {

        Optional<Country> profileCountry = Country.findByIso3Code(profile.getAddress().getCountryIso3Code());
        if (profileCountry.isPresent() && VALID_CURRENCIES_FOR_PROFILE_COUNTRY.containsKey(profileCountry.get())) {
            SiteCurrency recipientCurrency = externalAccountCurrency(externalAccount);
            List<SiteCurrency> validCurrencies = VALID_CURRENCIES_FOR_PROFILE_COUNTRY.get(profileCountry.get());
            return recipientCurrency != null && validCurrencies.contains(recipientCurrency);
        }
        return profileCountry.isPresent();
    }

    private SiteCurrency externalAccountCurrency(ExcessMoneyAccountModel externalAccount) {
        Account externalAccountRecipient = accountDetailsClient.getAccount(externalAccount.getRecipientId());
        return SiteCurrency.valueOf(externalAccountRecipient.getCurrency());
    }

    private void processInvalidExternalAccountForProfile(Profile profile, ExcessMoneyAccountModel externalAccount) {
        SiteCurrency recipientCurrency = externalAccountCurrency(externalAccount);
        log.info("[StartHoldLimitRemediation] Invalid external account {} found for profile {}, in currency {}, "
                + "deleting excess money account and notifying customer",
            externalAccount.getRecipientId(), externalAccount.getUserProfileId(), recipientCurrency);
        asiaGatewayClient.deleteExcessMoneyAccount(externalAccount.getUserProfileId());

        notificationServiceClient.sendNotification(notificationHandlerService.buildNotificationCommandForDeletingInvalidExternalAccount(externalAccount.getUserProfileId(), profile.getUserId(), recipientCurrency));
    }

    private void scheduleTransfer(Long profileId, Long recipientId, Long balanceReservationId) {

        ZonedDateTime now = ZonedDateTime.now(ClockHolder.getClock());
        TransferFromBalanceReservationCommand data = new TransferFromBalanceReservationCommand(profileId, recipientId, balanceReservationId);

        UUID taskId = UUID.nameUUIDFromBytes(("start-hold-limit-remediation-" + "transfer-from-balance-reservation-" + profileId + "-" + recipientId + "-" + balanceReservationId).getBytes());
        log.info("[StartHoldLimitRemediation] Scheduling TRANSFER_FROM_BALANCE_RESERVATION task {}", taskId);

        tasksService.addTask(new ITasksService
            .AddTaskRequest()
            .setTaskId(taskId)
            .setData(taskDataSerializer.serializeToJson(data))
            .setType(TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name())
            .setRunAfterTime(now));
    }

    private void createHoldLimitBreachTask(Long balanceReservationId, StartHoldLimitRemediationCommand command, ExcessMoney excessMoney) {
        Long profileId = command.profileId();
        Long transferId = command.transferId();
        Money transferAmount = new Money(command.launchpadTaskAmountCurrency(), command.launchpadTaskAmountValue());
        MoneyValue limitAmount = new MoneyValue(excessMoney.getTriggeredRule().getLimitAmount(excessMoney.getProfile()), excessMoney.getTriggeredRule().getLimitCurrency());
        String profileCreatorClientId = excessMoney.getProfile().getCreatorClientId();

        ZonedDateTime now = ZonedDateTime.now(ClockHolder.getClock());
        OpenHoldLimitBreachTaskCommand data = new OpenHoldLimitBreachTaskCommand(profileId, balanceReservationId, transferAmount, transferId,
            limitAmount, excessMoney.getExcessAmount(), profileCreatorClientId);

        UUID taskId = UUID.nameUUIDFromBytes(("start-hold-limit-remediation-" + "open-launchpad-task-" + profileId + "-" + balanceReservationId).getBytes());
        log.info("[StartHoldLimitRemediation] Scheduling OPEN_LAUNCHPAD_TASK task {} for profile {}", taskId, profileId);

        tasksService.addTask(new ITasksService
            .AddTaskRequest()
            .setTaskId(taskId)
            .setData(taskDataSerializer.serializeToJson(data))
            .setType(TaskType.OPEN_LAUNCHPAD_TASK.name())
            .setRunAfterTime(now));
    }

    private StartHoldLimitRemediationCommand getCommandWithHighestBalance(StartHoldLimitRemediationCommand command, ExcessMoney excessMoney) {
        Optional<BalanceService.BalanceToReserve> balanceToReserve = balanceService
            .getBalanceToReserveForExcessMoney(command.profileId(), excessMoney.getExcessAmount());
        if (balanceToReserve.isEmpty()) {
            log.error("Eligible balance is empty for profile: {} having excess money", command.profileId());
            throw new IllegalArgumentException("eligible balance is empty");
        }

        log.info("[StartHoldLimitRemediation] Creating reservation for SG customer: {} for balance: {}",
            command.profileId(), balanceToReserve.get().amountToReserve().getCurrency());

        // Send Slack notification if balance is insufficient
        if (balanceToReserve.get().isBalanceInsufficient()) {
            Profile profile = profileService.getProfileById(command.profileId());
            Country profileCountry = Country.findByIso3Code(profile.getAddress().getCountryIso3Code()).orElse(null);
            sendSlackNotificationForInsufficientBalance(profile, profileCountry, excessMoney, balanceToReserve.get());
        }

        return new StartHoldLimitRemediationCommand(command.profileId(),
            balanceToReserve.get().amountToReserve().getValue(),
            balanceToReserve.get().amountToReserve().getCurrency(),
            command.transferId(),
            balanceToReserve.get().balanceValue().getId(),
            balanceToReserve.get().balanceValue().getGroupId(),
            command.reservationIdempotencyId());
    }

    private void sendSlackNotificationForInsufficientBalance(Profile profile, Country country, ExcessMoney excessMoney, BalanceService.BalanceToReserve balanceToReserve) {
        if (country == null) {
            log.warn("[StartHoldLimitRemediation] Cannot send Slack notification - country is null for profile {}", profile.getId());
            return;
        }

        String slackMessage = String.format(
            "Insufficient balance for automatic reservation. Manual reservation required. Profile: %s, User: %s," +
                " Excess amount: %s %s, Reserved amount: %s %s.Please create manual reservation for the remaining amount.",
            NotificationService.getFriendlyProfileString(profile.getId()),
            NotificationService.getFriendlyUserString(profile.getUserId()),
            excessMoney.getExcessAmount().getValue(),
            excessMoney.getExcessAmount().getCurrency().getCode(),
            balanceToReserve.amountToReserve().getValue(),
            balanceToReserve.amountToReserve().getCurrency().getCode());

        Notification notification = Notification.builder()
            .username("auto-transfer")
            .channel("#" + country.name().toLowerCase() + "-balance-limit-cs-handling")
            .text(slackMessage)
            .build();

        notificationService.notify(notification);
        log.info("[StartHoldLimitRemediation] Slack notification sent for insufficient balance - profile: {}, country: {}", profile.getId(), country);
    }

    private void activateMcaIfDeactivated(Long profileId) {
        if (!mcaDeactivationLogService.latestLogIsDeactivate(profileId)) {
            log.info("[StartHoldLimitRemediation] Profile {} Latest log isn't deactivated", profileId);
            return;
        }
        log.info("[StartHoldLimitRemediation] mcaActivating {}", profileId);
        mcaDeactivationService.activateMcaWithSafeDepositAccountActivation(profileId);
        mcaDeactivationLogService.log(profileId, ACTIVATE);
    }

}
