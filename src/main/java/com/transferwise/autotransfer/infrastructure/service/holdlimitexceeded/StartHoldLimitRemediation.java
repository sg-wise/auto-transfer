package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.autotransfer.client.accountdetails.AccountDetailsClient;
import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient;
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel;
import com.transferwise.autotransfer.client.notification.INotificationServiceClient;
import com.transferwise.autotransfer.infrastructure.service.NotificationHandlerService;
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService;
import com.transferwise.autotransfer.model.TransferFromBalanceReservationCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.OpenLaunchpadTaskCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.tasks.ITaskDataSerializer;
import com.transferwise.tasks.ITasksService;
import com.wise.service.task.interfaces.Money;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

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

    private static final Map<Country, List<SiteCurrency>> VALID_CURRENCIES_FOR_PROFILE_COUNTRY = Map.of(Country.MY, List.of(SiteCurrency.MYR));

    public void execute(StartHoldLimitRemediationCommand command) {

        Long balanceReservationId = createBalanceReservation.reserve(command.profileId(),
            command.depositEventBalanceId(),
            command.depositEventGroupId(),
            command.launchpadTaskAmountCurrency(),
            command.launchpadTaskAmountValue(),
            command.reservationIdempotencyId());

        if (command.disableAutoTransfer()) {
            createLaunchpadTask(balanceReservationId, command);
            return;
        }

        ExcessMoneyAccountModel externalAccount = asiaGatewayClient.getExcessMoneyAccount(command.profileId());

        if (externalAccount == null) {
            createLaunchpadTask(balanceReservationId, command);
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
        createLaunchpadTask(balanceReservationId, command);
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

    private void createLaunchpadTask(Long balanceReservationId, StartHoldLimitRemediationCommand command) {
        Long profileId = command.profileId();
        Long transferId = command.transferId();
        Money transferAmount = new Money(command.launchpadTaskAmountCurrency(), command.launchpadTaskAmountValue());

        ZonedDateTime now = ZonedDateTime.now(ClockHolder.getClock());
        OpenLaunchpadTaskCommand data = new OpenLaunchpadTaskCommand(profileId, balanceReservationId, transferAmount, transferId);

        UUID taskId = UUID.nameUUIDFromBytes(("start-hold-limit-remediation-" + "open-launchpad-task-" + profileId + "-" + balanceReservationId).getBytes());
        log.info("[StartHoldLimitRemediation] Scheduling OPEN_LAUNCHPAD_TASK task {} for profile {}", taskId, profileId);

        tasksService.addTask(new ITasksService
            .AddTaskRequest()
            .setTaskId(taskId)
            .setData(taskDataSerializer.serializeToJson(data))
            .setType(TaskType.OPEN_LAUNCHPAD_TASK.name())
            .setRunAfterTime(now));
    }

}
