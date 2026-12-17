package com.atm.util;

import com.atm.model.Transaction;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.StringWriter;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * File I/O Utility demonstrating Java File Handling, Generics, and try-with-resources.
 * Demonstrates: BufferedReader, BufferedWriter, FileWriter, FileReader, StringWriter.
 */
public class CsvExporter {

    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /**
     * Converts a collection of Transaction domain objects into formatted CSV text.
     */
    public static String exportTransactionsToCsv(List<Transaction> transactions) throws IOException {
        return exportTransactionsToCsv(transactions, Collections.emptyMap());
    }

    /**
     * Converts transactions plus optional per-transaction descriptions into RFC-4180 CSV text.
     * Demonstrates try-with-resources and BufferedWriter.
     */
    public static String exportTransactionsToCsv(List<Transaction> transactions, Map<Long, String> descriptions) throws IOException {
        StringWriter stringWriter = new StringWriter();
        try (BufferedWriter writer = new BufferedWriter(stringWriter)) {
            writer.write("Transaction ID,Date & Time,Type,Amount (INR),Balance After (INR),Status,Currency,Reference Number,Description");
            writer.newLine();

            if (transactions != null) {
                for (Transaction t : transactions) {
                    if (t == null) continue;
                    String txId = t.getTransactionId() != null ? String.valueOf(t.getTransactionId()) : "";
                    String timestamp = t.getCreatedAt() != null ? t.getCreatedAt().format(DATE_TIME_FORMATTER) : "";
                    String type = t.getTransactionType() != null ? t.getTransactionType().name() : "";
                    String amount = t.getAmount() != null ? t.getAmount().toPlainString() : "0.00";
                    String balanceAfter = t.getBalanceAfter() != null ? t.getBalanceAfter().toPlainString() : "0.00";
                    String status = t.getStatus() != null ? t.getStatus().name() : "";
                    String currency = t.getCurrency() != null ? t.getCurrency() : "INR";
                    String reference = t.getReferenceNumber() != null ? t.getReferenceNumber() : "";
                    String desc = (descriptions != null && t.getTransactionId() != null && descriptions.containsKey(t.getTransactionId()))
                            ? descriptions.get(t.getTransactionId())
                            : buildDefaultDescription(t);

                    StringBuilder line = new StringBuilder();
                    line.append(escapeCsv(txId)).append(",");
                    line.append(escapeCsv(timestamp)).append(",");
                    line.append(escapeCsv(type)).append(",");
                    line.append(escapeCsv(amount)).append(",");
                    line.append(escapeCsv(balanceAfter)).append(",");
                    line.append(escapeCsv(status)).append(",");
                    line.append(escapeCsv(currency)).append(",");
                    line.append(escapeCsv(reference)).append(",");
                    line.append(escapeCsv(desc));

                    writer.write(line.toString());
                    writer.newLine();
                }
            }
            writer.flush();
        }
        return stringWriter.toString();
    }

    private static String buildDefaultDescription(Transaction t) {
        if (t.getTransactionType() == null) return "VaultX Transaction";
        return switch (t.getTransactionType()) {
            case DEPOSIT -> "ATM Cash Deposit";
            case WITHDRAWAL -> "ATM Cash Withdrawal";
            case TRANSFER_SENT -> "Outgoing Account Transfer";
            case TRANSFER_RECEIVED -> "Incoming Account Transfer";
            case TRANSFER -> "Account Transfer";
        };
    }

    private static String escapeCsv(String value) {
        if (value == null) return "";
        if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    /**
     * Saves CSV contents to a temporary physical file on disk and verifies readability.
     * Demonstrates: File, FileWriter, FileReader, BufferedReader, and try-with-resources.
     */
    public static File writeAndVerifyCsvFile(String csvData, String filename) throws IOException {
        File file = new File(System.getProperty("java.io.tmpdir"), filename);
        
        // Write file using BufferedWriter
        try (BufferedWriter bw = new BufferedWriter(new FileWriter(file))) {
            bw.write(csvData);
            bw.flush();
        }

        // Verify file using BufferedReader
        try (BufferedReader br = new BufferedReader(new FileReader(file))) {
            String header = br.readLine();
            if (header == null || !header.contains("Transaction ID")) {
                throw new IOException("CSV verification check failed: invalid file header");
            }
        }

        return file;
    }
}

