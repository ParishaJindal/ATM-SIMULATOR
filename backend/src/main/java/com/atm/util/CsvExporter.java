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
import java.util.ArrayList;
import java.util.List;

/**
 * File I/O Utility demonstrating Java File Handling, Generics, and try-with-resources.
 * Demonstrates: BufferedReader, BufferedWriter, FileWriter, FileReader, StringWriter.
 */
public class CsvExporter {

    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /**
     * Converts a collection of Transaction domain objects into formatted CSV text.
     * Demonstrates try-with-resources and BufferedWriter.
     */
    public static String exportTransactionsToCsv(List<Transaction> transactions) throws IOException {
        StringWriter stringWriter = new StringWriter();
        try (BufferedWriter writer = new BufferedWriter(stringWriter)) {
            // Write CSV Header
            writer.write("Transaction ID,Date & Time,Type,Amount (INR),Balance After (INR),Status,Currency");
            writer.newLine();

            // Write Records
            if (transactions != null) {
                for (Transaction t : transactions) {
                    StringBuilder line = new StringBuilder();
                    line.append(t.getTransactionId() != null ? t.getTransactionId() : "").append(",");
                    line.append(t.getCreatedAt() != null ? t.getCreatedAt().format(DATE_TIME_FORMATTER) : "").append(",");
                    line.append(t.getTransactionType()).append(",");
                    line.append(t.getAmount().toPlainString()).append(",");
                    line.append(t.getBalanceAfter().toPlainString()).append(",");
                    line.append(t.getStatus()).append(",");
                    line.append(t.getCurrency() != null ? t.getCurrency() : "INR");

                    writer.write(line.toString());
                    writer.newLine();
                }
            }
            writer.flush();
        }
        return stringWriter.toString();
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

