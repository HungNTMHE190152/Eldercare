package com.eldercare.controller;

import com.eldercare.dto.SepayGatewayOrder;
import com.eldercare.dto.SepaySyncResult;
import com.eldercare.dto.SepayWebhookPayload;
import com.eldercare.service.AdmissionPaymentService;
import com.eldercare.utils.SepayClient;
import com.eldercare.utils.SepayConfig;
import com.eldercare.utils.SepayConfig.AuthStatus;
import com.fasterxml.jackson.databind.JsonNode;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.Instant;
import java.util.LinkedHashMap;

@WebServlet("/webhooks/sepay")
public final class SepayWebhookServlet extends HttpServlet {
    private static final int MAX_BODY_BYTES = 1024 * 1024;
    private final AdmissionPaymentService payments = new AdmissionPaymentService();

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
        response.setHeader("Cache-Control", "no-store");
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json; charset=UTF-8");

        byte[] rawBody = readBoundedBody(request.getInputStream(), MAX_BODY_BYTES);
        if (rawBody == null) {
            writeJson(response, 413, false, "Payload too large", null);
            return;
        }

        SepayConfig config;
        try {
            config = SepayConfig.fromEnvironment();
        } catch (IllegalStateException exception) {
            log("Invalid SePay configuration", exception);
            writeJson(response, 503, false, "SePay configuration error", null);
            return;
        }

        JsonNode root;
        try {
            if (rawBody.length == 0) {
                throw new IllegalArgumentException("Empty body");
            }
            root = SepayClient.mapper().readTree(rawBody);
            if (!root.isObject()) {
                throw new IllegalArgumentException("JSON object expected");
            }
        } catch (IOException | IllegalArgumentException exception) {
            writeJson(response, 400, false, "Invalid JSON payload", null);
            return;
        }

        String rawText = new String(rawBody, StandardCharsets.UTF_8);
        boolean isGatewayIpn = request.getHeader("X-Secret-Key") != null
                || root.has("notification_type")
                || (root.has("order") && root.get("order").isObject());

        try {
            if (isGatewayIpn) {
                handleGatewayIpn(request, response, config, root, rawBody, rawText);
            } else {
                handleBankWebhook(request, response, config, rawBody, rawText);
            }
        } catch (SQLException exception) {
            log("SePay webhook reconciliation failed", exception);
            writeJson(response, 500, false, "Database error", null);
        }
    }

    private void handleGatewayIpn(
            HttpServletRequest request,
            HttpServletResponse response,
            SepayConfig config,
            JsonNode root,
            byte[] rawBody,
            String rawText
    ) throws IOException, SQLException {
        AuthStatus auth = config.verifyGatewayIpnSecret(request.getHeader("X-Secret-Key"));
        if (auth == AuthStatus.NOT_CONFIGURED) {
            writeJson(response, 503, false, "SePay gateway secret key is not configured", null);
            return;
        }
        if (auth == AuthStatus.UNAUTHORIZED) {
            writeJson(response, 401, false, "Unauthorized", null);
            return;
        }
        var parsed = SepayClient.parseGatewayIpnPayload(rawBody);
        if (parsed.isEmpty()) {
            writeJson(response, 400, false, "Missing order in IPN payload", null);
            return;
        }
        SepayGatewayOrder order = parsed.get();
        String notificationType = root.path("notification_type").asText("");
        if (!notificationType.isBlank() && !"ORDER_PAID".equalsIgnoreCase(notificationType)) {
            writeJson(response, 200, true, "Ignored notification: " + notificationType, null);
            return;
        }
        SepaySyncResult result = payments.reconcileGatewayOrder(order, rawText, config);
        writeJson(response, 200, true, result.message(), result);
    }

    private void handleBankWebhook(
            HttpServletRequest request,
            HttpServletResponse response,
            SepayConfig config,
            byte[] rawBody,
            String rawText
    ) throws IOException, SQLException {
        AuthStatus auth = config.verifyWebhook(
                request.getHeader("Authorization"),
                request.getHeader("X-SePay-Signature"),
                request.getHeader("X-SePay-Timestamp"),
                rawBody,
                Instant.now()
        );
        if (auth == AuthStatus.NOT_CONFIGURED) {
            writeJson(response, 503, false, "SePay webhook authentication is not configured", null);
            return;
        }
        if (auth == AuthStatus.UNAUTHORIZED) {
            writeJson(response, 401, false, "Unauthorized", null);
            return;
        }

        SepayWebhookPayload payload;
        try {
            payload = SepayClient.parseWebhookPayload(rawBody);
            if (payload.id() <= 0) {
                throw new IllegalArgumentException("Missing positive transaction id.");
            }
        } catch (IOException | IllegalArgumentException exception) {
            writeJson(response, 400, false, "Invalid SePay webhook payload", null);
            return;
        }

        SepaySyncResult result = payments.reconcileSepay(payload, rawText, config);
        writeJson(response, 200, true, result.message(), result);
    }

    private static byte[] readBoundedBody(InputStream input, int maxBytes) throws IOException {
        var buffer = new byte[4096];
        var out = new ByteArrayOutputStream();
        int total = 0;
        int read;
        while ((read = input.read(buffer)) != -1) {
            total += read;
            if (total > maxBytes) {
                return null;
            }
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private static void writeJson(
            HttpServletResponse response,
            int status,
            boolean success,
            String message,
            SepaySyncResult result
    ) throws IOException {
        response.setStatus(status);
        var body = new LinkedHashMap<String, Object>();
        body.put("success", success);
        body.put("message", message);
        if (result != null) {
            body.put("outcome", result.outcome().name());
            body.put("invoiceId", result.invoiceId());
            body.put("requestId", result.requestId());
            body.put("paid", result.paid());
        }
        SepayClient.mapper().writeValue(response.getWriter(), body);
    }
}
