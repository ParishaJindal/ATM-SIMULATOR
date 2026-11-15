package com.atm.sms;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Enterprise Twilio SMS Gateway Provider.
 * Communicates directly with Twilio REST API via native Java 21 HttpClient.
 * Securely loads credentials from environment variables:
 * - TWILIO_ACCOUNT_SID
 * - TWILIO_AUTH_TOKEN
 * - TWILIO_FROM_NUMBER (or TWILIO_PHONE_NUMBER)
 */
public class TwilioSmsProvider implements SmsProvider {

    private static final Logger LOGGER = Logger.getLogger(TwilioSmsProvider.class.getName());
    private static final Pattern SID_PATTERN = Pattern.compile("\"sid\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern ERROR_PATTERN = Pattern.compile("\"message\"\\s*:\\s*\"([^\"]+)\"");

    private final String accountSid;
    private final String authToken;
    private final String fromNumber;
    private final HttpClient httpClient;
    private final boolean configured;

    public TwilioSmsProvider() {
        this(
            System.getenv("TWILIO_ACCOUNT_SID"),
            System.getenv("TWILIO_AUTH_TOKEN"),
            System.getenv("TWILIO_FROM_NUMBER") != null ? System.getenv("TWILIO_FROM_NUMBER") : System.getenv("TWILIO_PHONE_NUMBER")
        );
    }

    public TwilioSmsProvider(String accountSid, String authToken, String fromNumber) {
        this.accountSid = (accountSid != null) ? accountSid.trim() : "";
        this.authToken = (authToken != null) ? authToken.trim() : "";
        this.fromNumber = (fromNumber != null) ? fromNumber.trim() : "";
        this.configured = !this.accountSid.isEmpty() && !this.authToken.isEmpty() && !this.fromNumber.isEmpty();

        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();

        if (this.configured) {
            LOGGER.info("Twilio SMS Provider initialized successfully with Account SID: "
                    + maskSid(this.accountSid) + " and Sender: " + this.fromNumber);
        }
    }

    @Override
    public SmsSendResult sendSms(String toPhoneNumber, String message) {
        if (!configured) {
            return SmsSendResult.failure("Twilio", "Twilio credentials are not configured on this server.");
        }

        try {
            String url = "https://api.twilio.com/2010-04-01/Accounts/" + accountSid + "/Messages.json";
            String formBody = "To=" + URLEncoder.encode(toPhoneNumber, StandardCharsets.UTF_8)
                    + "&From=" + URLEncoder.encode(fromNumber, StandardCharsets.UTF_8)
                    + "&Body=" + URLEncoder.encode(message, StandardCharsets.UTF_8);

            String authHeader = "Basic " + Base64.getEncoder().encodeToString(
                    (accountSid + ":" + authToken).getBytes(StandardCharsets.UTF_8));

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("Authorization", authHeader)
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .timeout(Duration.ofSeconds(15))
                    .POST(HttpRequest.BodyPublishers.ofString(formBody, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

            int status = response.statusCode();
            String responseBody = response.body();

            if (status >= 200 && status < 300) {
                String sid = extractSid(responseBody);
                LOGGER.info("Twilio SMS successfully queued/sent to " + toPhoneNumber + " (SID: " + sid + ")");
                return SmsSendResult.success("Twilio", sid != null ? sid : "TWILIO-MSG-" + System.currentTimeMillis());
            } else {
                String errorMsg = extractError(responseBody);
                if (errorMsg == null || errorMsg.isEmpty()) {
                    errorMsg = "Twilio HTTP " + status + ": " + responseBody;
                }
                LOGGER.warning("Twilio SMS dispatch failed for " + toPhoneNumber + ": " + errorMsg);
                return SmsSendResult.failure("Twilio", errorMsg);
            }

        } catch (Exception ex) {
            LOGGER.log(Level.SEVERE, "Exception dispatching SMS via Twilio to " + toPhoneNumber, ex);
            return SmsSendResult.failure("Twilio", "Network or dispatch error: " + ex.getMessage());
        }
    }

    @Override
    public String getProviderName() {
        return "Twilio";
    }

    @Override
    public boolean isConfigured() {
        return configured;
    }

    private String extractSid(String json) {
        if (json == null) return null;
        Matcher m = SID_PATTERN.matcher(json);
        return m.find() ? m.group(1) : null;
    }

    private String extractError(String json) {
        if (json == null) return null;
        Matcher m = ERROR_PATTERN.matcher(json);
        return m.find() ? m.group(1) : null;
    }

    private String maskSid(String sid) {
        if (sid == null || sid.length() <= 8) return "******";
        return sid.substring(0, 4) + "...." + sid.substring(sid.length() - 4);
    }
}

