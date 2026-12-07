package com.eldercare.utils;

import jakarta.servlet.http.HttpServletRequest;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class SepayConfig {
    public static final String DEFAULT_PREFIX = "EC";
    public static final String DEFAULT_TEMPLATE = "compact";
    public static final String DEFAULT_QR_BASE = "https://qr.sepay.vn/img";
    public static final String DEFAULT_API_BASE = "https://my.sepay.vn";
    public static final String SANDBOX_CHECKOUT_URL = "https://pay-sandbox.sepay.vn/v1/checkout/init";
    public static final String PRODUCTION_CHECKOUT_URL = "https://pay.sepay.vn/v1/checkout/init";
    public static final String SANDBOX_PG_API_BASE = "https://pgapi-sandbox.sepay.vn/v1";
    public static final String PRODUCTION_PG_API_BASE = "https://pgapi.sepay.vn/v1";
    public static final long DEFAULT_TOLERANCE_SECONDS = 300;

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Set<String> GATEWAY_SIGNED_FIELDS = Set.of(
            "merchant",
            "env",
            "operation",
            "payment_method",
            "order_amount",
            "currency",
            "order_invoice_number",
            "order_description",
            "customer_id",
            "agreement_id",
            "agreement_name",
            "agreement_type",
            "agreement_payment_frequency",
            "agreement_amount_per_payment",
            "success_url",
            "error_url",
            "cancel_url",
            "order_id"
    );

    public enum AuthStatus {
        AUTHORIZED,
        UNAUTHORIZED,
        NOT_CONFIGURED
    }

    private final String env;
    private final String merchantId;
    private final String secretKey;
    private final String frontendUrl;
    private final String bank;
    private final String accountNumber;
    private final String accountName;
    private final String prefix;
    private final String template;
    private final String qrBaseUrl;
    private final String apiBaseUrl;
    private final String apiToken;
    private final String webhookApiKey;
    private final String webhookSecret;
    private final long webhookToleranceSeconds;
    private final Pattern strictCodePattern;

    public SepayConfig(
            String bank,
            String accountNumber,
            String accountName,
            String prefix,
            String template,
            String qrBaseUrl,
            String apiBaseUrl,
            String apiToken,
            String webhookApiKey,
            String webhookSecret,
            long webhookToleranceSeconds
    ) {
        this("", "", "", "", bank, accountNumber, accountName, prefix, template,
                qrBaseUrl, apiBaseUrl, apiToken, webhookApiKey, webhookSecret, webhookToleranceSeconds);
    }

    public SepayConfig(
            String env,
            String merchantId,
            String secretKey,
            String frontendUrl,
            String bank,
            String accountNumber,
            String accountName,
            String prefix,
            String template,
            String qrBaseUrl,
            String apiBaseUrl,
            String apiToken,
            String webhookApiKey,
            String webhookSecret,
            long webhookToleranceSeconds
    ) {
        this.merchantId = clean(merchantId);
        this.secretKey = clean(secretKey);
        String chosenEnv = clean(env).toLowerCase(Locale.ROOT);
        if (chosenEnv.isEmpty()) {
            chosenEnv = this.merchantId.startsWith("SP-TEST-") ? "sandbox" : "production";
        }
        this.env = "sandbox".equals(chosenEnv) ? "sandbox" : "production";
        this.frontendUrl = trimTrailingSlash(clean(frontendUrl));
        this.bank = clean(bank);
        this.accountNumber = clean(accountNumber);
        this.accountName = clean(accountName);
        String normalizedPrefix = clean(prefix);
        if (normalizedPrefix.isEmpty()) {
            normalizedPrefix = DEFAULT_PREFIX;
        }
        if (!normalizedPrefix.matches("[A-Za-z0-9]{2,8}")) {
            throw new IllegalStateException("SEPAY_PREFIX must be 2 to 8 alphanumeric characters.");
        }
        this.prefix = normalizedPrefix.toUpperCase(Locale.ROOT);
        String chosenTemplate = clean(template);
        this.template = chosenTemplate.isEmpty() ? DEFAULT_TEMPLATE : chosenTemplate.toLowerCase(Locale.ROOT);
        String chosenQrBase = clean(qrBaseUrl);
        this.qrBaseUrl = trimTrailingSlash(chosenQrBase.isEmpty() ? DEFAULT_QR_BASE : chosenQrBase);
        String chosenApiBase = clean(apiBaseUrl);
        this.apiBaseUrl = trimTrailingSlash(chosenApiBase.isEmpty() ? DEFAULT_API_BASE : chosenApiBase);
        this.apiToken = clean(apiToken);
        this.webhookApiKey = clean(webhookApiKey);
        this.webhookSecret = clean(webhookSecret);
        this.webhookToleranceSeconds = webhookToleranceSeconds > 0 ? webhookToleranceSeconds : DEFAULT_TOLERANCE_SECONDS;
        String quotedPrefix = Pattern.quote(this.prefix);
        this.strictCodePattern = Pattern.compile("(?i)(?<![A-Z0-9])" + quotedPrefix + "0*([1-9][0-9]{0,8})(?![A-Z0-9])");
    }

    public static SepayConfig fromEnvironment() {
        long tolerance = DEFAULT_TOLERANCE_SECONDS;
        String rawTolerance = env("SEPAY_WEBHOOK_TOLERANCE_SECONDS", "ELDERCARE_SEPAY_WEBHOOK_TOLERANCE_SECONDS");
        if (!rawTolerance.isEmpty()) {
            tolerance = Long.parseLong(rawTolerance);
        }
        return new SepayConfig(
                env("SEPAY_ENV", "ELDERCARE_SEPAY_ENV"),
                env("SEPAY_MERCHANT_ID", "ELDERCARE_SEPAY_MERCHANT_ID"),
                env("SEPAY_SECRET_KEY", "ELDERCARE_SEPAY_SECRET_KEY"),
                env("FRONTEND_URL", "ELDERCARE_FRONTEND_URL"),
                env("SEPAY_BANK", "ELDERCARE_SEPAY_BANK"),
                env("SEPAY_ACCOUNT", "ELDERCARE_SEPAY_ACCOUNT"),
                env("SEPAY_ACCOUNT_NAME", "ELDERCARE_SEPAY_ACCOUNT_NAME"),
                env("SEPAY_PREFIX", "ELDERCARE_SEPAY_PREFIX"),
                env("SEPAY_TEMPLATE", "ELDERCARE_SEPAY_TEMPLATE"),
                env("SEPAY_QR_BASE", "ELDERCARE_SEPAY_QR_BASE"),
                env("SEPAY_API_BASE", "ELDERCARE_SEPAY_API_BASE"),
                env("SEPAY_API_TOKEN", "ELDERCARE_SEPAY_API_TOKEN"),
                env("SEPAY_WEBHOOK_API_KEY", "ELDERCARE_SEPAY_WEBHOOK_API_KEY"),
                env("SEPAY_WEBHOOK_SECRET", "ELDERCARE_SEPAY_WEBHOOK_SECRET"),
                tolerance
        );
    }

    private static String env(String primary, String fallback) {
        String value = clean(System.getenv(primary));
        return value.isEmpty() ? clean(System.getenv(fallback)) : value;
    }

    public String env() { return env; }
    public boolean isSandbox() { return "sandbox".equals(env); }
    public String merchantId() { return merchantId; }
    public String secretKey() { return secretKey; }
    public String frontendUrl() { return frontendUrl; }
    public String bank() { return bank; }
    public String accountNumber() { return accountNumber; }
    public String accountName() { return accountName; }
    public String prefix() { return prefix; }
    public String template() { return template; }
    public String qrBaseUrl() { return qrBaseUrl; }
    public String apiBaseUrl() { return apiBaseUrl; }
    public String apiToken() { return apiToken; }

    public boolean isGatewayConfigured() {
        return !merchantId.isEmpty() && !secretKey.isEmpty();
    }

    public boolean isQrConfigured() {
        return !bank.isEmpty() && !accountNumber.isEmpty();
    }

    public boolean isApiSyncConfigured() {
        return !apiToken.isEmpty();
    }

    public boolean isWebhookAuthConfigured() {
        return !webhookApiKey.isEmpty() || !webhookSecret.isEmpty();
    }

    public String checkoutInitUrl() {
        return isSandbox() ? SANDBOX_CHECKOUT_URL : PRODUCTION_CHECKOUT_URL;
    }

    public String pgApiBaseUrl() {
        return isSandbox() ? SANDBOX_PG_API_BASE : PRODUCTION_PG_API_BASE;
    }

    public String basicAuthHeader() {
        String raw = merchantId + ":" + secretKey;
        return "Basic " + Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    public String paymentCode(int invoiceId) {
        if (invoiceId <= 0) {
            throw new IllegalArgumentException("Invoice ID must be positive.");
        }
        return prefix + String.format(Locale.ROOT, "%06d", invoiceId);
    }

    public String gatewayOrderInvoiceNumber(int invoiceId) {
        byte[] bytes = new byte[4];
        RANDOM.nextBytes(bytes);
        return paymentCode(invoiceId) + "-" + HexFormat.of().withUpperCase().formatHex(bytes);
    }

    public String resolveAppBaseUrl(HttpServletRequest request) {
        String contextPath = request == null ? "" : Objects.toString(request.getContextPath(), "");
        if (!frontendUrl.isEmpty()) {
            try {
                URI parsed = URI.create(frontendUrl);
                String path = Objects.toString(parsed.getPath(), "");
                if ((path.isEmpty() || "/".equals(path)) && !contextPath.isEmpty()) {
                    return frontendUrl + contextPath;
                }
            } catch (IllegalArgumentException ignored) {
                // Fall back to configured value as-is.
            }
            return frontendUrl;
        }
        if (request == null) {
            return "";
        }
        String scheme = request.getScheme();
        String host = request.getServerName();
        int port = request.getServerPort();
        boolean standardPort = ("http".equalsIgnoreCase(scheme) && port == 80)
                || ("https".equalsIgnoreCase(scheme) && port == 443);
        return scheme + "://" + host + (standardPort ? "" : ":" + port) + contextPath;
    }

    public Map<String, String> buildGatewayCheckoutFields(
            String orderInvoiceNumber,
            BigDecimal amount,
            String description,
            String customerId,
            String paymentMethod,
            String successUrl,
            String errorUrl,
            String cancelUrl
    ) {
        if (!isGatewayConfigured()) {
            throw new IllegalStateException("Chưa cấu hình SEPAY_MERCHANT_ID và SEPAY_SECRET_KEY.");
        }
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Số tiền thanh toán phải lớn hơn 0.");
        }
        var fields = new LinkedHashMap<String, String>();
        fields.put("merchant", merchantId);
        fields.put("currency", "VND");
        fields.put("order_amount", amount.setScale(0, RoundingMode.HALF_UP).toPlainString());
        fields.put("operation", "PURCHASE");
        fields.put("order_description", clean(description).isEmpty() ? "Thanh toan " + orderInvoiceNumber : clean(description));
        String method = clean(paymentMethod).toUpperCase(Locale.ROOT);
        if (Set.of("BANK_TRANSFER", "NAPAS_BANK_TRANSFER", "CARD").contains(method)) {
            fields.put("payment_method", method);
        }
        fields.put("order_invoice_number", clean(orderInvoiceNumber));
        if (!clean(customerId).isEmpty()) {
            fields.put("customer_id", clean(customerId));
        }
        if (!clean(successUrl).isEmpty()) {
            fields.put("success_url", clean(successUrl));
        }
        if (!clean(errorUrl).isEmpty()) {
            fields.put("error_url", clean(errorUrl));
        }
        if (!clean(cancelUrl).isEmpty()) {
            fields.put("cancel_url", clean(cancelUrl));
        }
        fields.put("signature", signGatewayFields(fields, secretKey));
        return Collections.unmodifiableMap(fields);
    }

    public static String signGatewayFields(Map<String, String> fields, String secretKey) {
        var signed = new ArrayList<String>();
        for (var entry : fields.entrySet()) {
            if (GATEWAY_SIGNED_FIELDS.contains(entry.getKey()) && entry.getValue() != null) {
                signed.add(entry.getKey() + "=" + entry.getValue());
            }
        }
        String payload = String.join(",", signed);
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getEncoder().encodeToString(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Could not compute SePay gateway signature", exception);
        }
    }

    public AuthStatus verifyGatewayIpnSecret(String headerSecretKey) {
        if (!isGatewayConfigured()) {
            return AuthStatus.NOT_CONFIGURED;
        }
        if (headerSecretKey == null || headerSecretKey.isBlank()) {
            return AuthStatus.UNAUTHORIZED;
        }
        boolean ok = MessageDigest.isEqual(
                secretKey.getBytes(StandardCharsets.UTF_8),
                headerSecretKey.strip().getBytes(StandardCharsets.UTF_8)
        );
        return ok ? AuthStatus.AUTHORIZED : AuthStatus.UNAUTHORIZED;
    }

    public String qrImageUrl(BigDecimal amount, String paymentCode) {
        if (!isQrConfigured()) {
            return null;
        }
        var url = new StringBuilder(qrBaseUrl)
                .append("?acc=").append(encodeQuery(accountNumber))
                .append("&bank=").append(encodeQuery(bank));
        if (amount != null && amount.signum() > 0) {
            String wholeVnd = amount.setScale(0, RoundingMode.HALF_UP).toPlainString();
            url.append("&amount=").append(encodeQuery(wholeVnd));
        }
        if (paymentCode != null && !paymentCode.isBlank()) {
            url.append("&des=").append(encodeQuery(paymentCode.strip()));
        }
        if (!"standard".equals(template)) {
            url.append("&template=").append(encodeQuery(template));
        }
        url.append("&showinfo=true&fullacc=true");
        if (!accountName.isEmpty()) {
            url.append("&holder=").append(encodeQuery(accountName));
        }
        return url.toString();
    }

    public OptionalInt extractInvoiceId(String code, String content) {
        OptionalInt fromCode = matchInvoiceId(code);
        if (fromCode.isPresent()) {
            return fromCode;
        }
        return matchInvoiceId(content);
    }

    private OptionalInt matchInvoiceId(String text) {
        if (text == null || text.isBlank()) {
            return OptionalInt.empty();
        }
        Matcher strict = strictCodePattern.matcher(text);
        if (strict.find()) {
            return parsePositiveInt(strict.group(1));
        }
        return OptionalInt.empty();
    }

    private static OptionalInt parsePositiveInt(String digits) {
        try {
            int value = Integer.parseInt(digits);
            return value > 0 ? OptionalInt.of(value) : OptionalInt.empty();
        } catch (NumberFormatException ignored) {
            return OptionalInt.empty();
        }
    }

    public boolean matchesAccount(String incomingAccount, String incomingSubAccount) {
        if (accountNumber.isEmpty()) {
            return true;
        }
        String expected = normalizeAlphanumeric(accountNumber);
        return expected.equals(normalizeAlphanumeric(incomingAccount))
                || expected.equals(normalizeAlphanumeric(incomingSubAccount));
    }

    public AuthStatus verifyWebhook(
            String authorizationHeader,
            String signatureHeader,
            String timestampHeader,
            byte[] rawBody,
            Instant now
    ) {
        if (!isWebhookAuthConfigured()) {
            return AuthStatus.NOT_CONFIGURED;
        }
        if (!webhookApiKey.isEmpty() && !matchesApiKey(authorizationHeader)) {
            return AuthStatus.UNAUTHORIZED;
        }
        if (!webhookSecret.isEmpty() && !matchesHmac(signatureHeader, timestampHeader, rawBody, now)) {
            return AuthStatus.UNAUTHORIZED;
        }
        return AuthStatus.AUTHORIZED;
    }

    private boolean matchesApiKey(String authorizationHeader) {
        if (authorizationHeader == null) {
            return false;
        }
        String trimmed = authorizationHeader.strip();
        if (trimmed.length() <= 7 || !trimmed.regionMatches(true, 0, "Apikey ", 0, 7)) {
            return false;
        }
        String provided = trimmed.substring(7).strip();
        return MessageDigest.isEqual(
                webhookApiKey.getBytes(StandardCharsets.UTF_8),
                provided.getBytes(StandardCharsets.UTF_8)
        );
    }

    private boolean matchesHmac(String signatureHeader, String timestampHeader, byte[] rawBody, Instant now) {
        if (signatureHeader == null || signatureHeader.isBlank()
                || timestampHeader == null || timestampHeader.isBlank() || rawBody == null) {
            return false;
        }
        long timestamp;
        try {
            timestamp = Long.parseLong(timestampHeader.strip());
        } catch (NumberFormatException ignored) {
            return false;
        }
        if (Math.abs(now.getEpochSecond() - timestamp) > webhookToleranceSeconds) {
            return false;
        }
        String sig = signatureHeader.strip();
        if (sig.regionMatches(true, 0, "sha256=", 0, 7)) {
            sig = sig.substring(7).strip();
        }
        String expectedHex = computeHmacHex(webhookSecret, timestamp + ".", rawBody);
        return MessageDigest.isEqual(
                expectedHex.getBytes(StandardCharsets.US_ASCII),
                sig.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII)
        );
    }

    public static String computeHmacHex(String secret, String timestampPrefix, byte[] rawBody) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            mac.update(timestampPrefix.getBytes(StandardCharsets.UTF_8));
            mac.update(rawBody);
            return HexFormat.of().formatHex(mac.doFinal());
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Could not compute HMAC-SHA256", exception);
        }
    }

    public static String normalizeAlphanumeric(String value) {
        if (value == null) {
            return "";
        }
        return value.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
    }

    private static String encodeQuery(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String clean(String value) {
        return Objects.toString(value, "").strip();
    }

    private static String trimTrailingSlash(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
