package com.transferwise.autotransfer.receiveonly.tasks;

import com.transferwise.autotransfer.client.feature.Features;
import com.transferwise.autotransfer.client.notification.INotificationServiceClient;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.ExcessMoneyCheckCommand;
import com.transferwise.autotransfer.model.HandleExpiredLimitsPayload;
import com.transferwise.autotransfer.model.notification.CreateMessageCommand;
import com.transferwise.autotransfer.persistence.model.jpydefaultholdinglimitnotif.JpyDefaultHoldingLimitTrackingActivity;
import com.transferwise.autotransfer.persistence.repository.jpydefaultholdinglimitnotif.JpyDefaultHoldingLimitTrackingActivityRepository;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.tasks.ITasksService;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.wise.mmruleexecutor.limits.interfaces.model.LimitKey;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.transferwise.autotransfer.persistence.model.jpydefaultholdinglimitnotif.JpyDefaultHoldingLimitTrackingActivity.stopReason.LIMIT_RESET_DEFAULT;

@Slf4j
@Service
public class HandleExpiredLimitsTaskProcessor implements ISyncTaskProcessor {
    private final ITasksService tasksService;
    private final GetExcessMoney getExcessMoney;
    private final Features features;
    private final INotificationServiceClient iNotificationServiceClient;
    private final JpyDefaultHoldingLimitTrackingActivityRepository repository;

    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();
    private final DateTimeFormatter dateTimeFormatter = DateTimeFormatter.ofPattern("MMMM dd, yyyy");
    private final ZoneId zoneId = ZoneId.of("Asia/Tokyo");
    private final DecimalFormat decimalFormatter = new DecimalFormat("#,###");

    public static final String FEATURE_FLAG_TO_SOFT_BLOCK_CUSTOMERS_FROM_INCREASING_LIMIT = "softblock_jpn_cst_increase_limit";
    public static final String EXCESS_WHEN_LIMIT_RESET_NOTIFICATION_ID = "jpy-default-limit-reset-excess";

    public HandleExpiredLimitsTaskProcessor(ITasksService tasksService, GetExcessMoney getExcessMoney, Features features, INotificationServiceClient iNotificationServiceClient, JpyDefaultHoldingLimitTrackingActivityRepository repository) {
        this.tasksService = tasksService;
        this.getExcessMoney = getExcessMoney;
        this.features = features;
        this.iNotificationServiceClient = iNotificationServiceClient;
        this.repository = repository;
    }

    @Override
    public ProcessResult process(ITask task) {
        // Here we want to do three things:
        // The first is to fire off an excess money check event
        // The second is to soft block the customer IF they still have an excess money after expiry - to be confirmed
        // Notify customer that they still have excess money after expiry - IF they still have an excess money after expiry - to be confirmed

        HandleExpiredLimitsPayload payload = jsonConverter.toObject(task.getData(), HandleExpiredLimitsPayload.class);
        log.info("[HandleExpiredLimitsTaskProcessor] Processing expired limits: {}", payload);

        if (!LimitKey.HOLD_JPY_LIMITS.equals(payload.limitKey())) {
            log.info("[LimitChangedEventTaskProcessor] Non-HOLD_JPY_LIMITS limit expiry received. Profile id - {}", payload.profileId());
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.DONE);
        }

        startExcessMoneyCheckTask(payload.profileId(), payload.currency(), payload.expiredLimitExpirationTime());
        updateJpyDefaultHoldingLimitTrackingActivity(payload.profileId());
        
        Optional<ExcessMoney> maybeExcessMoney = getExcessMoney.execute(payload.profileId());
        if (maybeExcessMoney.isPresent()) {
            ExcessMoney excessMoney = maybeExcessMoney.get();
            turnOnSoftBlock(payload.profileId());
            notifyCustomer(excessMoney.getProfile(), payload.expiredLimitCreationTime(), payload.expiredLimitExpirationTime(), payload.expiredLimitValue());
        }

        return new ISyncTaskProcessor.ProcessResult().setResultCode(ISyncTaskProcessor.ProcessResult.ResultCode.DONE);
    }

    @Override
    public boolean isTransactional(ITask task) {
        return ISyncTaskProcessor.super.isTransactional(task);
    }

    private void startExcessMoneyCheckTask(Long profileId, SiteCurrency siteCurrency, Instant limitExpirationTime) {
        log.info("[HandleExpiredLimitsTaskProcessor] Starting excess money check task for profile id: {}", profileId);

        ExcessMoneyCheckCommand command = new ExcessMoneyCheckCommand(profileId, siteCurrency, limitExpirationTime);

        tasksService.addTask(
            new ITasksService.AddTaskRequest()
                .setTaskId(UUID.randomUUID())
                .setType(TaskType.EXCESS_MONEY_CHECK.name())
                .setData(jsonConverter.fromObjectToBytes(command))
        );
    }

    private void turnOnSoftBlock(Long profileId) {
        boolean isEnabled = features.saveAssignmentForProfile(FEATURE_FLAG_TO_SOFT_BLOCK_CUSTOMERS_FROM_INCREASING_LIMIT, profileId, true);
        log.info("[HandleExpiredLimitsTaskProcessor] softblock turned {} for profile id {}", isEnabled ? "on" : "off", profileId);
    }

    private void notifyCustomer(Profile profile, Instant oldLimitCreationDate, Instant limitExpirationDate, BigDecimal oldLimitAmount) {
        CreateMessageCommand createMessageCommand = CreateMessageCommand.builder()
            .notificationId(EXCESS_WHEN_LIMIT_RESET_NOTIFICATION_ID)
            .profileId(profile.getId())
            .payload(
                Map.of(
                    "locale", profile.getAddress().getCountryIso2Code(),
                    "limit_set_date", dateTimeFormatter.format(ZonedDateTime.ofInstant(oldLimitCreationDate, zoneId)),
                    "limit_set_amount", decimalFormatter.format(oldLimitAmount.setScale(0, RoundingMode.UP)),
                    "limit_set_days", decimalFormatter.format(Math.ceil(Duration.between(oldLimitCreationDate, limitExpirationDate).toDays()))
                )
            )
            .build();
        iNotificationServiceClient.sendNotification(createMessageCommand);
    }

    private void updateJpyDefaultHoldingLimitTrackingActivity(Long profileId) {
        JpyDefaultHoldingLimitTrackingActivity activity = repository.findLatestNotStoppedActivity(profileId);
        if (activity != null) {
            activity.setStopReason(LIMIT_RESET_DEFAULT.name());
            activity.setStoppedAt(ClockHolder.getClock().instant());
            repository.save(activity);
        }
    }
}
