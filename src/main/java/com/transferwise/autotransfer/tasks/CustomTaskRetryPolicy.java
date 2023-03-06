package com.transferwise.autotransfer.tasks;

import com.google.common.math.LongMath;
import com.transferwise.common.context.TwContextClockHolder;
import com.transferwise.tasks.domain.IBaseTask;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ITaskRetryPolicy;
import lombok.Getter;
import lombok.NonNull;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;

@Getter
@Setter
@Accessors(chain = true)
public class CustomTaskRetryPolicy implements ITaskRetryPolicy {
    private final ArrayList<Long> customRetryLogicInDays;
    @NonNull
    private Duration delay = Duration.ofDays(1);

    public CustomTaskRetryPolicy(ArrayList<Long> customRetryLogicInDays) {
        this.customRetryLogicInDays = customRetryLogicInDays;
    }

    @Override
    public ZonedDateTime getRetryTime(ITask task, Throwable t) {
        // Starts from 1
        long processingTriesCount = task.getProcessingTriesCount();

        if (processingTriesCount > customRetryLogicInDays.size()) {
            return null;
        } else {
            long addedTimeMs = LongMath.checkedMultiply(delay.toMillis(), customRetryLogicInDays.get((int) (processingTriesCount - 1)));
            return ZonedDateTime.now(TwContextClockHolder.getClock()).plus(addedTimeMs, ChronoUnit.MILLIS);
        }
    }
}
