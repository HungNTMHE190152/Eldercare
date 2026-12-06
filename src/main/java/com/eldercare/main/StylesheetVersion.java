package com.eldercare.main;

import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@WebListener
public final class StylesheetVersion implements ServletContextListener {
    @Override
    public void contextInitialized(ServletContextEvent event) {
        var context = event.getServletContext();
        try (var stylesheet = context.getResourceAsStream("/assets/css/app.css")) {
            if (stylesheet == null) {
                throw new IllegalStateException("Missing /assets/css/app.css");
            }
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(stylesheet.readAllBytes());
            context.setAttribute("stylesheetVersion", HexFormat.of().formatHex(hash, 0, 12));
        } catch (IOException | NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Could not fingerprint app.css", exception);
        }
    }
}
