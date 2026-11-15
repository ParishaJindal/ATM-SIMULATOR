package com.atm.sms;

/**
 * Interface abstracting mobile SMS gateways.
 * Decouples Core Java banking logic from specific external SMS telecom vendors.
 */
public interface SmsProvider {

    /**
     * Dispatches an SMS message to the specified destination mobile number.
     *
     * @param toPhoneNumber Canonical E.164 phone number (e.g. +919876543210)
     * @param message       SMS text content
     * @return SmsSendResult describing the outcome
     */
    SmsSendResult sendSms(String toPhoneNumber, String message);

    /**
     * @return Human-readable name of the SMS provider (e.g. 'Twilio', 'Fast2SMS', 'Mock')
     */
    String getProviderName();

    /**
     * @return true if provider credentials are fully configured and verified
     */
    boolean isConfigured();
}

