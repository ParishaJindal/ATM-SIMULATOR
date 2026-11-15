package com.atm.sms;

/**
 * Result object returned after attempting SMS dispatch via an SMS provider.
 */
public class SmsSendResult {

    private final boolean success;
    private final boolean mock;
    private final String providerName;
    private final String messageId;
    private final String errorMessage;
    private final String status; // 'SENT', 'MOCK_DELIVERED', 'FAILED'

    public SmsSendResult(boolean success, boolean mock, String providerName, String messageId, String errorMessage, String status) {
        this.success = success;
        this.mock = mock;
        this.providerName = providerName;
        this.messageId = messageId;
        this.errorMessage = errorMessage;
        this.status = status;
    }

    public static SmsSendResult success(String providerName, String messageId) {
        return new SmsSendResult(true, false, providerName, messageId, null, "SENT");
    }

    public static SmsSendResult mockSuccess(String providerName, String messageId) {
        return new SmsSendResult(true, true, providerName, messageId, null, "MOCK_DELIVERED");
    }

    public static SmsSendResult failure(String providerName, String errorMessage) {
        return new SmsSendResult(false, false, providerName, null, errorMessage, "FAILED");
    }

    public boolean isSuccess() {
        return success;
    }

    public boolean isMock() {
        return mock;
    }

    public String getProviderName() {
        return providerName;
    }

    public String getMessageId() {
        return messageId;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public String getStatus() {
        return status;
    }

    @Override
    public String toString() {
        return "SmsSendResult{" +
                "success=" + success +
                ", mock=" + mock +
                ", providerName='" + providerName + '\'' +
                ", messageId='" + messageId + '\'' +
                ", status='" + status + '\'' +
                (errorMessage != null ? ", error='" + errorMessage + '\'' : "") +
                '}';
    }
}

