package com.eldercare.main;

import com.eldercare.repository.ResidentRepository;

import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;

import java.sql.SQLException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@WebListener
public final class ResidentExpiryJob implements ServletContextListener {
    private final ResidentRepository residents = new ResidentRepository();
    private ScheduledExecutorService worker;

    @Override
    public void contextInitialized(ServletContextEvent event) {
        ServletContext context = event.getServletContext();
        worker = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "eldercare-contract-expiry");
            thread.setDaemon(true);
            return thread;
        });
        worker.scheduleWithFixedDelay(() -> check(context), 1, 5, TimeUnit.MINUTES);
    }

    private void check(ServletContext context) {
        try {
            com.eldercare.service.StayLifecycle.runDue();
            residents.queueExpiredContracts();
        } catch (SQLException | RuntimeException exception) {
            context.log("Could not queue expired residency contracts", exception);
        }
    }

    @Override
    public void contextDestroyed(ServletContextEvent event) {
        if (worker != null) {
            worker.shutdownNow();
        }
    }
}
