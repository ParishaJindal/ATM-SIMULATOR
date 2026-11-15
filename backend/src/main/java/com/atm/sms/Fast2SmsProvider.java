package com.atm.sms;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fast2SMS Gateway Provider for direct Indian telecommunications dispatch.
 * Loaded from environment variable: FAST2SMS_API_KEY.
 */
public class Fast2SmsProvider implements SmsProvider {

    private static final Logger LOGGER = Logger.getLogger(Fast2SmsProvider.class.getName());
    private static final Pattern REQ_ID_PATTERN = Pattern.compile("\"request_id\"\\s*:\\s*\"?([^\"\\s,}]+)\"?");
    private static final Pattern RETURN_PATTERN = Pattern.compile("\"return\"\\s*:\\s*(true|false)");

    private final String apiKey;
    private final HttpClient httpClient;
    private final boolean configured;

    public Fast2SmsProvider() {
        this(System.getenv("FAST2SMS_API_KEY"));
    }

    public Fast2SmsProvider(String apiKey) {
        this.apiKey = (apiKey != null) ? apiKey.trim() : "";
        this.configured = !this.apiKey.isEmpty();

        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();

        if (this.configured) {
            LOGGER.info("Fast2SMS Provider initialized successfully.");
        }
    }

    @Override
    public SmsSendResult sendSms(String toPhoneNumber, String message) {
        if (!configured) {
            return SmsSendResult.failure("Fast2SMS", "Fast2SMS API Key is not configured.");
        }

        try {
            // Extract pure 10-digit Indian phone number
            String digits = toPhoneNumber.replaceAll("[^0-9]", "");
            if (digits.length() > 10) {
                digits = digits.substring(digits.length() - 10);
            }

            String url = "https://www.fast2sms.com/dev/bulkV2";
            String formBody = "route=q"
                    + "&message=" + URLEncoder.encode(message, StandardCharsets.UTF_8)
                    + "&language=english"
                    + "&flash=0"
                    + "&numbers=" + URLEncoder.encode(digits, StandardCharsets.UTF_8);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("authorization", apiKey)
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .timeout(Duration.ofSeconds(15))
                    .POST(HttpRequest.BodyPublishers.ofString(formBody, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            int status = response.statusCode();
            String responseBody = response.body();

            boolean isReturnTrue = isReturnSuccess(responseBody);

            if (status >= 200 && status < 300 && isReturnTrue) {
                String reqId = extractRequestId(responseBody);
                LOGGER.info("Fast2SMS dispatch successful for " + toPhoneNumber + " (Req: " + reqId + ")");
                return SmsSendResult.success("Fast2SMS", reqId != null ? reqId : "F2S-" + System.currentTimeMillis());
            } else {
                LOGGER.warning("Fast2SMS returned error: " + responseBody);
                return SmsSendResult.failure("Fast2SMS", "Fast2SMS error: " + responseBody);
            }

        } catch (Exception ex) {
            LOGGER.log(Level.SEVERE, "Exception dispatching via Fast2SMS to " + toPhoneNumber, ex);
            return SmsSendResult.failure("Fast2SMS", ex.getMessage());
        }
    }

    @Override
    public String getProviderName() {
        return "Fast2SMS";
    }

    @Override
    public boolean isConfigured() {
        return configured;
    }

    private boolean isReturnSuccess(String body) {
        if (body == null) return false;
        Matcher m = RETURN_PATTERN.matcher(body);
        return m.find() && "true".equalsIgnoreCase(m.group(1));
    }

    private String extractRequestId(String body) {
        if (body == null) return null;
        Matcher m = REQ_ID_PATTERN.matcher(body);
        return m.find() ? m.group(1) : null;
    }
}

