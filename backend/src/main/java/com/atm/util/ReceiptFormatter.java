package com.atm.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Utility class for sanitizing and formatting receipt display values:
 * - Masking account numbers ("•••• 6789")
 * - Masking customer names ("A**** J******")
 * - Formatting dates ("05 November 2026")
 * - Formatting times ("06:30 PM")
 * - Formatting currency values
 */
public final class ReceiptFormatter {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH);
    private static final DecimalFormat AMOUNT_FORMAT = new DecimalFormat("#,##0.00");

    private ReceiptFormatter() {}

    /**
     * Masks an account number showing only the last 4 digits: e.g. "•••• 6789".
     */
    public static String maskAccountNumber(String accountNum) {
        if (accountNum == null || accountNum.trim().isEmpty()) {
            return "•••• ••••";
        }
        String clean = accountNum.replaceAll("\\s+", "");
        if (clean.length() <= 4) {
            return "•••• " + clean;
        }
        return "•••• " + clean.substring(clean.length() - 4);
    }

    /**
     * Masks an account holder name preserving initial letters: e.g. "Alice Johnson" -> "A**** J******".
     */
    public static String maskName(String fullName) {
        if (fullName == null || fullName.trim().isEmpty()) {
            return "A**** U***";
        }
        String[] tokens = fullName.trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < tokens.length; i++) {
            String token = tokens[i];
            if (token.length() <= 1) {
                sb.append(token);
            } else {
                sb.append(token.charAt(0));
                for (int j = 1; j < token.length(); j++) {
                    sb.append('*');
                }
            }
            if (i < tokens.length - 1) {
                sb.append(" ");
            }
        }
        return sb.toString();
    }

    /**
     * Formats date as "dd MMMM yyyy", e.g. "05 November 2026".
     */
    public static String formatDate(LocalDateTime dateTime) {
        if (dateTime == null) {
            dateTime = LocalDateTime.now();
        }
        return dateTime.format(DATE_FORMATTER);
    }

    /**
     * Formats time as "hh:mm a", e.g. "06:30 PM".
     */
    public static String formatTime(LocalDateTime dateTime) {
        if (dateTime == null) {
            dateTime = LocalDateTime.now();
        }
        return dateTime.format(TIME_FORMATTER);
    }

    /**
     * Formats currency with Indian numbering system (#,##,##0.00): e.g. "1,25,000.00", "5,000.00".
     */
    public static String formatAmount(BigDecimal amount) {
        if (amount == null) {
            return "0.00";
        }
        BigDecimal scaled = amount.setScale(2, RoundingMode.HALF_EVEN);
        String str = scaled.toPlainString();
        String[] parts = str.split("\\.");
        String intPart = parts[0];
        String decPart = parts.length > 1 ? parts[1] : "00";

        boolean isNegative = intPart.startsWith("-");
        if (isNegative) {
            intPart = intPart.substring(1);
        }

        if (intPart.length() <= 3) {
            return (isNegative ? "-" : "") + intPart + "." + decPart;
        }

        String lastThree = intPart.substring(intPart.length() - 3);
        String rest = intPart.substring(0, intPart.length() - 3);

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < rest.length(); i++) {
            if (i > 0 && (rest.length() - i) % 2 == 0) {
                sb.append(",");
            }
            sb.append(rest.charAt(i));
        }
        sb.append(",").append(lastThree).append(".").append(decPart);
        return (isNegative ? "-" : "") + sb.toString();
    }
}

