/*
 * This file is part of ViaVersion - https://github.com/ViaVersion/ViaVersion
 * Copyright (C) 2016-2026 ViaVersion and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package com.viaversion.viaversion.common.scheduler;

import com.viaversion.viaversion.api.scheduler.Task;
import com.viaversion.viaversion.api.scheduler.TaskStatus;
import com.viaversion.viaversion.scheduler.TaskScheduler;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class ScheduledTaskTest {

    @Test
    void cancelBeforeFirstRun() {
        final TaskScheduler scheduler = new TaskScheduler();
        try {
            final Runnable task = () -> Assertions.fail("Cancelled task should not run");
            checkCancellation(scheduler.schedule(task, 1, TimeUnit.DAYS));
            checkCancellation(scheduler.scheduleRepeating(task, 1, 1, TimeUnit.DAYS));
        } finally {
            scheduler.shutdown();
        }
    }

    private static void checkCancellation(final Task task) {
        try {
            Assertions.assertEquals(TaskStatus.SCHEDULED, task.status());
        } finally {
            task.cancel();
        }
        Assertions.assertEquals(TaskStatus.STOPPED, task.status());
    }
}
