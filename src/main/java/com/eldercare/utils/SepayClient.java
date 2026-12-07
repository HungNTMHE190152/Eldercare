package com.eldercare.utils;

import com.eldercare.dto.SepayGatewayOrder;
import com.eldercare.dto.SepayWebhookPayload;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class SepayClient {
    private static final ObjectMapper JSON = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();
    private final HttpClient http;

    public SepayClient() {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
    }

    public SepayClient(HttpClient http) {
        this.http = http;
    }

    public static ObjectMapper mapper() {
        return JSON;
    }

    public static SepayWebhookPayload parseWebhookPayload(byte[] rawBody) throws IOException {
        if (rawBody == null || rawBody.length == 0) {
            throw new IllegalArgumentException("Empty webhook payload.");
        }
        return JSON.readValue(rawBody, SepayWebhookPayload.class);
    }

    public static Optional<SepayGatewayOrder> parseGatewayIpnPayload(byte[] rawBody) throws IOException {
        if (rawBody == null || rawBody.length == 0) {
            throw new IllegalArgumentException("Empty IPN payload.");
        }
        JsonNode root = JSON.readTree(rawBody);
        JsonNode order = root.path("order");
        if (order.isMissingNode() || order.isNull() || !order.isObject()) {
            return Optional.empty();
        }
        return Optional.of(mapGatewayOrder(order, root.path("transaction")));
    }

    public Optional<SepayGatewayOrder> fetchGatewayOrderDetail(SepayConfig config, String orderInvoiceNumber)
            throws IOException, InterruptedException {
        if (!config.isGatewayConfigured()) {
            throw new IllegalStateException("Chưa cấu hình SEPAY_MERCHANT_ID và SEPAY_SECRET_KEY.");
        }
        if (orderInvoiceNumber == null || orderInvoiceNumber.isBlank()) {
            return Optional.empty();
        }
        String uri = config.pgApiBaseUrl() + "/order/detail/"
                + URLEncoder.encode(orderInvoiceNumber.strip(), StandardCharsets.UTF_8);
        HttpRequest request = HttpRequest.newBuilder(URI.create(uri))
                .timeout(Duration.ofSeconds(10))
                .header("Authorization", config.basicAuthHeader())
                .header("Accept", "application/json")
                .GET()
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() == 404) {
            return Optional.empty();
        }
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IOException("SePay Gateway API trả về mã HTTP " + response.statusCode() + ".");
        }
        return parseGatewayOrderResponse(response.body());
    }

    public List<SepayGatewayOrder> fetchGatewayOrders(SepayConfig config, String query)
            throws IOException, InterruptedException {
        if (!config.isGatewayConfigured()) {
            throw new IllegalStateException("Chưa cấu hình SEPAY_MERCHANT_ID và SEPAY_SECRET_KEY.");
        }
        var uri = new StringBuilder(config.pgApiBaseUrl()).append("/order?per_page=20");
        if (query != null && !query.isBlank()) {
            uri.append("&q=").append(URLEncoder.encode(query.strip(), StandardCharsets.UTF_8));
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(uri.toString()))
                .timeout(Duration.ofSeconds(10))
                .header("Authorization", config.basicAuthHeader())
                .header("Accept", "application/json")
                .GET()
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IOException("SePay Gateway API trả về mã HTTP " + response.statusCode() + ".");
        }
        return parseGatewayOrderListResponse(response.body());
    }

    public static Optional<SepayGatewayOrder> parseGatewayOrderResponse(String jsonBody) throws IOException {
        JsonNode root = JSON.readTree(jsonBody);
        JsonNode data = root.path("data");
        if (data.isMissingNode() || data.isNull() || !data.isObject()) {
            return Optional.empty();
        }
        JsonNode latestTx = firstApprovedPaymentTx(data.path("transactions"));
        return Optional.of(mapGatewayOrder(data, latestTx));
    }

    public static List<SepayGatewayOrder> parseGatewayOrderListResponse(String jsonBody) throws IOException {
        JsonNode root = JSON.readTree(jsonBody);
        JsonNode data = root.path("data");
        if (data.isObject() && data.has("orders")) {
            data = data.path("orders");
        }
        var results = new ArrayList<SepayGatewayOrder>();
        if (data.isArray()) {
            for (JsonNode item : data) {
                if (item.isObject()) {
                    results.add(mapGatewayOrder(item, firstApprovedPaymentTx(item.path("transactions"))));
                }
            }
        }
        return results;
    }

    private static JsonNode firstApprovedPaymentTx(JsonNode transactions) {
        if (!transactions.isArray()) {
            return null;
        }
        JsonNode fallback = null;
        for (JsonNode tx : transactions) {
            if (fallback == null) {
                fallback = tx;
            }
            if ("APPROVED".equalsIgnoreCase(tx.path("transaction_status").asText(""))) {
                return tx;
            }
        }
        return fallback;
    }

    private static SepayGatewayOrder mapGatewayOrder(JsonNode order, JsonNode tx) {
        JsonNode txNode = tx != null && tx.isObject() ? tx : JSON.createObjectNode();
        return new SepayGatewayOrder(
                textOrNull(order, "id"),
                textOrNull(order, "order_id"),
                textOrNull(order, "order_invoice_number"),
                textOrNull(order, "order_status"),
                parseAmount(order.path("order_amount")),
                textOrNull(order, "order_currency"),
                textOrNull(order, "order_description"),
                textOrNull(txNode, "payment_method"),
                firstNonBlank(textOrNull(txNode, "transaction_id"), textOrNull(txNode, "id")),
                textOrNull(txNode, "transaction_status"),
                parseAmount(txNode.path("transaction_amount"))
        );
    }

    public List<SepayWebhookPayload> fetchRecentTransactions(SepayConfig config)
            throws IOException, InterruptedException {
        if (!config.isApiSyncConfigured()) {
            throw new IllegalStateException("Chưa cấu hình SEPAY_API_TOKEN để đồng bộ giao dịch SePay.");
        }
        var uri = new StringBuilder(config.apiBaseUrl())
                .append("/userapi/transactions/list?limit=50");
        if (!config.accountNumber().isBlank()) {
            uri.append("&account_number=")
                    .append(URLEncoder.encode(config.accountNumber(), StandardCharsets.UTF_8));
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(uri.toString()))
                .timeout(Duration.ofSeconds(10))
                .header("Authorization", "Bearer " + config.apiToken())
                .header("Accept", "application/json")
                .GET()
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IOException("SePay API trả về mã HTTP " + response.statusCode() + ".");
        }
        return parseTransactionsResponse(response.body());
    }

    public static List<SepayWebhookPayload> parseTransactionsResponse(String jsonBody) throws IOException {
        TransactionListResponse parsed = JSON.readValue(jsonBody, TransactionListResponse.class);
        if (parsed.status() != 0 && parsed.status() != 200) {
            throw new IOException("SePay API trả về trạng thái " + parsed.status() + ".");
        }
        if (parsed.error() != null && !parsed.error().isBlank()) {
            throw new IOException("SePay API lỗi: " + parsed.error());
        }
        var results = new ArrayList<SepayWebhookPayload>();
        if (parsed.transactions() == null) {
            return results;
        }
        for (ApiTransaction tx : parsed.transactions()) {
            if (tx.id() == null || tx.id().isBlank()) {
                continue;
            }
            long id;
            try {
                id = Long.parseLong(tx.id().strip());
                if (id <= 0) {
                    continue;
                }
            } catch (NumberFormatException ignored) {
                continue;
            }
            BigDecimal amountIn = parseAmount(tx.amount_in());
            if (amountIn.signum() <= 0) {
                continue;
            }
            results.add(new SepayWebhookPayload(
                    id,
                    tx.bank_brand_name(),
                    tx.transaction_date(),
                    tx.account_number(),
                    tx.sub_account(),
                    tx.code(),
                    tx.transaction_content(),
                    "in",
                    tx.transaction_content(),
                    amountIn,
                    parseAmount(tx.accumulated()),
                    tx.reference_number(),
                    tx.reference_number()
            ));
        }
        return results;
    }

    private static BigDecimal parseAmount(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            return BigDecimal.ZERO;
        }
        if (node.isNumber()) {
            return node.decimalValue();
        }
        String text = node.asText("").strip();
        if (text.isEmpty()) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(text);
        } catch (NumberFormatException ignored) {
            return BigDecimal.ZERO;
        }
    }

    private static String textOrNull(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? null : value.asText();
    }

    private static String firstNonBlank(String primary, String fallback) {
        if (primary != null && !primary.isBlank()) {
            return primary;
        }
        return fallback != null && !fallback.isBlank() ? fallback : null;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record TransactionListResponse(int status, String error, List<ApiTransaction> transactions) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ApiTransaction(
            String id,
            String transaction_date,
            String account_number,
            String sub_account,
            JsonNode amount_in,
            JsonNode amount_out,
            JsonNode accumulated,
            String code,
            String transaction_content,
            String reference_number,
            String bank_brand_name
    ) {}
}
