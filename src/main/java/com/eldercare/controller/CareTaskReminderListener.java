package com.eldercare.controller;

import com.eldercare.service.CareService;
import com.eldercare.service.MedicationService;

import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;

import java.sql.SQLException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Reminds on overdue tasks and repeats medication reminders every five minutes until reported. */
@WebListener
public final class CareTaskReminderListener implements ServletContextListener {
    private final CareService care = new CareService();
    private final MedicationService medications = new MedicationService();
    private ScheduledExecutorService scheduler;

    @Override
    public void contextInitialized(ServletContextEvent event) {
        scheduler = Executors.newSingleThreadScheduledExecutor(task -> {
            var thread = new Thread(task, "eldercare-care-task-reminders");
            thread.setDaemon(true);
            return thread;
        });
        scheduler.scheduleWithFixedDelay(() -> {
            try {
                care.sendOverdueTaskReminders();
            } catch (SQLException exception) {
                event.getServletContext().log("Could not send due care task reminders", exception);
            }
            try {
                medications.remindDueDoses();
            } catch (SQLException exception) {
                event.getServletContext().log("Could not send medicine dose reminders", exception);
            }
        }, 1, 5, TimeUnit.MINUTES);
    }

    @Override
    public void contextDestroyed(ServletContextEvent event) {
        if (scheduler != null) {
            scheduler.shutdownNow();
        }
    }
}
