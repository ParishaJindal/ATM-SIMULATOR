package com.atm.sms;

import com.atm.util.PhoneValidator;

import java.util.UUID;
import java.util.logging.Logger;

/**
 * Mock SMS Provider for local development, automated testing, and offline lab environments.
 * Logs simulated SMS alerts to the application console with distinct [MOCK DELIVERY] headers,
 * guaranteeing zero external API cost and full operational testability.
 */
public class MockSmsProvider implements SmsProvider {

    private static final Logger LOGGER = Logger.getLogger(MockSmsProvider.class.getName());

    @Override
    public SmsSendResult sendSms(String toPhoneNumber, String message) {
        String mockId = "MOCK-SMS-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String masked = PhoneValidator.maskMobile(toPhoneNumber);

        // Pretty-printed console box
        System.out.println("\n================================================================================");
        System.out.println("  [VAULTX SMS ALERT] — MOCK DELIVERY (Simulated Mode - No Live SMS Gateway)");
        System.out.println("================================================================================");
        System.out.println("  To Number   : " + masked + " (" + toPhoneNumber + ")");
        System.out.println("  Message ID  : " + mockId);
        System.out.println("  Status      : MOCK_DELIVERED (Not delivered to actual telecom carrier)");
        System.out.println("  Message Body:\n  " + message.replace("\n", "\n  "));
        System.out.println("================================================================================\n");

        return SmsSendResult.mockSuccess("MockSmsProvider", mockId);
    }

    @Override
    public String getProviderName() {
        return "MockSmsProvider";
    }

    @Override
    public boolean isConfigured() {
        return true;
    }
}

