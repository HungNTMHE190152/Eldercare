package com.eldercare.utils;

import com.eldercare.dto.SepayGatewayOrder;
import com.eldercare.dto.SepayWebhookPayload;
import com.eldercare.utils.SepayConfig.AuthStatus;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.*;

class SepayIntegrationTest {
    private static SepayConfig config(String apiKey, String secret) {
        return new SepayConfig(
                "sandbox",
                "SP-TEST-0001",
                "spsk_test_secret_123",
                "http://localhost:8080/eldercare",
                "MB",
                "0123456789",
                "TRUNG TAM ELDERCARE",
                "EC",
                "compact",
                "https://qr.sepay.vn/img",
                "https://my.sepay.vn",
                "token-123",
                apiKey,
                secret,
                300
        );
    }

    @Test
    void buildsPaymentCodeAndQrUrl() {
        var cfg = config("key", "");
        String code = cfg.paymentCode(42);
        assertEquals("EC000042", code);

        String url = cfg.qrImageUrl(new BigDecimal("12500000.00"), code);
        assertNotNull(url);
        assertTrue(url.startsWith("https://qr.sepay.vn/img?"));
        assertTrue(url.contains("acc=0123456789"));
        assertTrue(url.contains("bank=MB"));
        assertTrue(url.contains("amount=12500000"));
        assertTrue(url.contains("des=EC000042"));
        assertTrue(url.contains("template=compact"));
        assertTrue(url.contains("holder=TRUNG%20TAM%20ELDERCARE"));
    }

    @Test
    void extractsInvoiceIdFromCodeAndContent() {
        var cfg = config("key", "");
        assertEquals(OptionalInt.of(42), cfg.extractInvoiceId("EC000042", "ignored"));
        assertEquals(OptionalInt.of(42), cfg.extractInvoiceId("EC000042-9F3A1C", ""));
        assertEquals(OptionalInt.of(42), cfg.extractInvoiceId(null, "NGUYEN VAN A chuyen tien ec42"));
        assertEquals(OptionalInt.of(108), cfg.extractInvoiceId("", "MBVCB.12345.EC000108.CT tu NGUYEN VAN A"));
        assertEquals(OptionalInt.empty(), cfg.extractInvoiceId(null, "VEC000042 invalid prefix"));
        assertEquals(OptionalInt.empty(), cfg.extractInvoiceId(null, "EC000042ABC trailing letter"));
        assertEquals(OptionalInt.empty(), cfg.extractInvoiceId(null, "EC000000 zero id"));
    }

    @Test
    void verifiesAccountMatching() {
        var cfg = config("key", "");
        assertTrue(cfg.matchesAccount("0123456789", ""));
        assertTrue(cfg.matchesAccount("999999", "0123-456-789"));
        assertFalse(cfg.matchesAccount("999999", "888888"));
    }

    @Test
    void verifiesApiKeyAndHmacFailClosed() {
        byte[] body = "{\"id\":92704,\"transferType\":\"in\",\"transferAmount\":500000}".getBytes(StandardCharsets.UTF_8);
        Instant now = Instant.ofEpochSecond(1_700_000_000L);

        assertEquals(AuthStatus.NOT_CONFIGURED, config("", "").verifyWebhook(null, null, null, body, now));

        var apiKeyCfg = config("secret-api-key", "");
        assertEquals(AuthStatus.AUTHORIZED, apiKeyCfg.verifyWebhook("Apikey secret-api-key", null, null, body, now));
        assertEquals(AuthStatus.AUTHORIZED, apiKeyCfg.verifyWebhook("apikey secret-api-key", null, null, body, now));
        assertEquals(AuthStatus.UNAUTHORIZED, apiKeyCfg.verifyWebhook("Bearer secret-api-key", null, null, body, now));
        assertEquals(AuthStatus.UNAUTHORIZED, apiKeyCfg.verifyWebhook("Apikey wrong", null, null, body, now));

        var hmacCfg = config("", "hmac-secret");
        String ts = String.valueOf(now.getEpochSecond());
        String sigHex = SepayConfig.computeHmacHex("hmac-secret", ts + ".", body);
        assertEquals(AuthStatus.AUTHORIZED, hmacCfg.verifyWebhook(null, "sha256=" + sigHex, ts, body, now));
        assertEquals(AuthStatus.AUTHORIZED, hmacCfg.verifyWebhook(null, sigHex, ts, body, now));
        assertEquals(AuthStatus.UNAUTHORIZED, hmacCfg.verifyWebhook(null, "sha256=deadbeef", ts, body, now));
        assertEquals(AuthStatus.UNAUTHORIZED, hmacCfg.verifyWebhook(null, "sha256=" + sigHex, ts, body, now.plusSeconds(301)));
        assertEquals(AuthStatus.UNAUTHORIZED, hmacCfg.verifyWebhook(null, "sha256=" + sigHex, ts, body, now.minusSeconds(301)));

        var bothCfg = config("secret-api-key", "hmac-secret");
        assertEquals(AuthStatus.UNAUTHORIZED, bothCfg.verifyWebhook("Apikey secret-api-key", null, null, body, now));
        assertEquals(AuthStatus.AUTHORIZED, bothCfg.verifyWebhook("Apikey secret-api-key", "sha256=" + sigHex, ts, body, now));
    }

    @Test
    void signsGatewayCheckoutFieldsAndVerifiesIpnSecret() throws Exception {
        var sandboxCfg = config("", "");
        assertTrue(sandboxCfg.isGatewayConfigured());
        assertTrue(sandboxCfg.isSandbox());
        assertEquals(SepayConfig.SANDBOX_CHECKOUT_URL, sandboxCfg.checkoutInitUrl());
        assertEquals(SepayConfig.SANDBOX_PG_API_BASE, sandboxCfg.pgApiBaseUrl());

        var prodCfg = new SepayConfig(
                "production", "SP-LIVE-1", "spsk_live_abc", "",
                "", "", "", "EC", "compact", "", "", "", "", "", 300
        );
        assertFalse(prodCfg.isSandbox());
        assertEquals(SepayConfig.PRODUCTION_CHECKOUT_URL, prodCfg.checkoutInitUrl());
        assertEquals(SepayConfig.PRODUCTION_PG_API_BASE, prodCfg.pgApiBaseUrl());

        var fields = sandboxCfg.buildGatewayCheckoutFields(
                "EC000042-ABCD1234",
                new BigDecimal("1500000.00"),
                "Thanh toan ho so #7 EC000042",
                "FAMILY-3",
                null,
                "http://localhost:8080/eldercare/admissions/7/sepay?pg=success",
                "http://localhost:8080/eldercare/admissions/7/sepay?pg=error",
                "http://localhost:8080/eldercare/admissions/7/sepay?pg=cancel"
        );
        assertInstanceOf(LinkedHashMap.class, new LinkedHashMap<>(fields));
        String expectedSigningString = String.join(",",
                "merchant=SP-TEST-0001",
                "currency=VND",
                "order_amount=1500000",
                "operation=PURCHASE",
                "order_description=Thanh toan ho so #7 EC000042",
                "order_invoice_number=EC000042-ABCD1234",
                "customer_id=FAMILY-3",
                "success_url=http://localhost:8080/eldercare/admissions/7/sepay?pg=success",
                "error_url=http://localhost:8080/eldercare/admissions/7/sepay?pg=error",
                "cancel_url=http://localhost:8080/eldercare/admissions/7/sepay?pg=cancel"
        );
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("spsk_test_secret_123".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String expectedSig = Base64.getEncoder().encodeToString(mac.doFinal(expectedSigningString.getBytes(StandardCharsets.UTF_8)));
        assertEquals(expectedSig, fields.get("signature"));

        assertEquals(AuthStatus.AUTHORIZED, sandboxCfg.verifyGatewayIpnSecret("spsk_test_secret_123"));
        assertEquals(AuthStatus.UNAUTHORIZED, sandboxCfg.verifyGatewayIpnSecret("wrong"));
        assertEquals(AuthStatus.UNAUTHORIZED, sandboxCfg.verifyGatewayIpnSecret(null));
    }

    @Test
    void parsesGatewayOrderDetailAndIpnJson() throws Exception {
        String ipnJson = """
                {
                  "timestamp": 1757058220,
                  "notification_type": "ORDER_PAID",
                  "order": {
                    "id": "e2c195be-c721-47eb-b323-99ab24e52d85",
                    "order_id": "NPSETVI00101000042R",
                    "order_status": "CAPTURED",
                    "order_currency": "VND",
                    "order_amount": "500000.00",
                    "order_invoice_number": "EC000042-AB12CD34",
                    "order_description": "Thanh toan ho so #7 EC000042"
                  },
                  "transaction": {
                    "id": "384c66dd-41e6-4316-a544-b4141682595c",
                    "payment_method": "BANK_TRANSFER",
                    "transaction_id": "68ba94ac80123",
                    "transaction_status": "APPROVED",
                    "transaction_amount": "500000"
                  }
                }
                """;
        Optional<SepayGatewayOrder> ipnOrder = SepayClient.parseGatewayIpnPayload(ipnJson.getBytes(StandardCharsets.UTF_8));
        assertTrue(ipnOrder.isPresent());
        assertTrue(ipnOrder.get().isCaptured());
        assertEquals("NPSETVI00101000042R", ipnOrder.get().effectiveTxKey());
        assertEquals("EC000042-AB12CD34", ipnOrder.get().orderInvoiceNumber());
        assertEquals(0, new BigDecimal("500000").compareTo(ipnOrder.get().effectiveAmount()));

        String detailJson = """
                {
                  "data": {
                    "id": "6f1c2b3a-8d4e-11f0-9a1b-0242ac120002",
                    "order_id": "SEPAY-68B01673A77FF",
                    "order_invoice_number": "EC000042-9F3A1C",
                    "order_status": "CAPTURED",
                    "order_amount": "300000.00",
                    "order_currency": "VND",
                    "order_description": "Thanh toan EC000042",
                    "transactions": [
                      {
                        "id": "tx-1",
                        "payment_method": "CARD",
                        "transaction_status": "APPROVED",
                        "transaction_amount": "300000"
                      }
                    ]
                  }
                }
                """;
        Optional<SepayGatewayOrder> detail = SepayClient.parseGatewayOrderResponse(detailJson);
        assertTrue(detail.isPresent());
        assertEquals("CARD", detail.get().paymentMethod());
        assertEquals("SEPAY-68B01673A77FF", detail.get().orderId());

        String listJson = """
                {
                  "data": [
                    {
                      "id": "1",
                      "order_id": "SEPAY-1",
                      "order_invoice_number": "EC000042-1",
                      "order_status": "CAPTURED",
                      "order_amount": "100000.00",
                      "order_currency": "VND"
                    }
                  ]
                }
                """;
        List<SepayGatewayOrder> list = SepayClient.parseGatewayOrderListResponse(listJson);
        assertEquals(1, list.size());
        assertEquals("EC000042-1", list.getFirst().orderInvoiceNumber());
    }

    @Test
    void parsesSepayWebhookJsonAndApiTransactions() throws Exception {
        String webhookJson = """
                {
                  "id": 92704,
                  "gateway": "Vietcombank",
                  "transactionDate": "2026-12-06 11:08:33",
                  "accountNumber": "0123456789",
                  "subAccount": "",
                  "code": "EC000042",
                  "content": "EC000042 thanh toan vien phi",
                  "transferType": "in",
                  "description": "NGUYEN VAN A chuyen tien",
                  "transferAmount": 5000000,
                  "accumulated": 105000000,
                  "referenceCode": "FT24012345678",
                  "extraUnknownField": true
                }
                """;
        SepayWebhookPayload payload = SepayClient.parseWebhookPayload(webhookJson.getBytes(StandardCharsets.UTF_8));
        assertEquals(92704L, payload.id());
        assertEquals("Vietcombank", payload.gateway());
        assertTrue(payload.isIncoming());
        assertEquals(0, new BigDecimal("5000000").compareTo(payload.transferAmount()));
        assertEquals("FT24012345678", payload.effectiveReference());

        String apiJson = """
                {
                  "status": 200,
                  "error": null,
                  "messages": {"success": true},
                  "transactions": [
                    {
                      "id": "49051",
                      "transaction_date": "2026-12-06 14:30:00",
                      "account_number": "0123456789",
                      "sub_account": null,
                      "amount_in": "16848000.00",
                      "amount_out": "0.00",
                      "accumulated": "1145048335.00",
                      "code": "EC000042",
                      "transaction_content": "NGUYEN VAN A EC000042",
                      "reference_number": "171158.050523.060001",
                      "bank_brand_name": "Vietcombank"
                    },
                    {
                      "id": "49052",
                      "transaction_date": "2026-12-06 14:35:00",
                      "account_number": "0123456789",
                      "sub_account": null,
                      "amount_in": "0.00",
                      "amount_out": "500000.00",
                      "accumulated": "1144548335.00",
                      "code": null,
                      "transaction_content": "Chi phi",
                      "reference_number": "OUT-1",
                      "bank_brand_name": "Vietcombank"
                    }
                  ]
                }
                """;
        List<SepayWebhookPayload> txs = SepayClient.parseTransactionsResponse(apiJson);
        assertEquals(1, txs.size());
        assertEquals(49051L, txs.getFirst().id());
        assertEquals("EC000042", txs.getFirst().code());
        assertEquals(0, new BigDecimal("16848000.00").compareTo(txs.getFirst().transferAmount()));
        assertEquals("171158.050523.060001", txs.getFirst().effectiveReference());
    }
}
