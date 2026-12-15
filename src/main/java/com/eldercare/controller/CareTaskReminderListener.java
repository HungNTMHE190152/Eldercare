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

/**
 * Every 5 minutes: one in-app reminder for each due task that still has no staff report, and a reminder to the
 * nurses on shift for each due medicine dose not recorded yet (repeated until it is).
 */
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
