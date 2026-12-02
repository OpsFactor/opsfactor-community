package com.opsfactor.community.platform.scheduler.services;

import com.opsfactor.community.platform.scheduler.domain.ScheduledTaskAbstract;

import java.time.LocalDateTime;
import java.util.function.Supplier;

/** Provides operational timestamps for results produced by a scheduled task. */
public final class TaskExecutionTime implements AutoCloseable {

    private static final ThreadLocal<String> TASK_TIME_ZONE = new ThreadLocal<>();

    private final String previousTimeZone;

    private TaskExecutionTime(String timeZone) {

        previousTimeZone = TASK_TIME_ZONE.get();
        setTaskTimeZone(timeZone);

    }

    /** Makes the saved zone available until the scheduler leaves the task body. */
    public static TaskExecutionTime useTimeZone(String timeZone) {

        return new TaskExecutionTime(timeZone);

    }

    @Override
    public void close() {

        setTaskTimeZone(previousTimeZone);

    }

    /**
     * Uses the same saved zone as Process Status. Calls made outside a scheduled
     * task resolve the platform's current operational zone through the supplier.
     */
    public static LocalDateTime now(Supplier<String> platformTimeZone) {

        String taskTimeZone = TASK_TIME_ZONE.get();
        return ScheduledTaskAbstract.getDataHorarioAtualNoTimeZone(
                taskTimeZone != null ? taskTimeZone : platformTimeZone.get());

    }

    private static void setTaskTimeZone(String timeZone) {

        if (timeZone == null) {
            TASK_TIME_ZONE.remove();
        } else {
            TASK_TIME_ZONE.set(timeZone);
        }

    }
}
