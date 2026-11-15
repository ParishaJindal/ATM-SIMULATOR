package com.atm.service;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Enterprise Exchange Rate Service.
 * Manages currency conversion between INR (base), USD, EUR, and GBP.
 * Features:
 * - In-memory thread-safe rate caching with 1-hour expiration
 * - Live rate synchronization from reliable open financial APIs
 * - High-precision BigDecimal conversion with HALF_UP rounding
 * - Resilient fallback to verified market rates if network/sandbox restrictions prevent live queries
 * - Full audit metadata (timestamps, live status, provider identification)
 */
public class ExchangeRateService {

    private static final Logger LOGGER = Logger.getLogger(ExchangeRateService.class.getName());
    public static final String BASE_CURRENCY = "INR";
    private static final long CACHE_TTL_SECONDS = 3600; // 1 hour

    // Verified market benchmark baseline rates (1 INR = X Foreign Currency)
    private static final Map<String, BigDecimal> BENCHMARK_RATES = new LinkedHashMap<>();
    static {
        BENCHMARK_RATES.put("INR", BigDecimal.ONE.setScale(6, RoundingMode.HALF_UP));
        BENCHMARK_RATES.put("USD", new BigDecimal("0.010655")); // 1 USD ≈ 93.85 INR
        BENCHMARK_RATES.put("EUR", new BigDecimal("0.009600")); // 1 EUR ≈ 104.16 INR
        BENCHMARK_RATES.put("GBP", new BigDecimal("0.008025")); // 1 GBP ≈ 124.61 INR
    }

    private final Map<String, BigDecimal> cachedRates = new ConcurrentHashMap<>(BENCHMARK_RATES);
    private volatile Instant lastFetched = null;
    private volatile String lastUpdatedUtc = "2026-11-12T00:00:00Z";
    private volatile boolean isLive = false;

    private static final Pattern USD_PATTERN = Pattern.compile("\"USD\"\\s*:\\s*([0-9.]+)");
    private static final Pattern EUR_PATTERN = Pattern.compile("\"EUR\"\\s*:\\s*([0-9.]+)");
    private static final Pattern GBP_PATTERN = Pattern.compile("\"GBP\"\\s*:\\s*([0-9.]+)");

    public ExchangeRateService() {
        // Initial silent attempt to refresh
        tryRefreshRates();
    }

    /**
     * Refreshes rates if the cache has expired or has not been initialized.
     */
    public synchronized void tryRefreshRates() {
        if (lastFetched != null && Instant.now().minusSeconds(CACHE_TTL_SECONDS).isBefore(lastFetched)) {
            return; // Cache still valid
        }

        try {
            URL url = URI.create("https://open.er-api.com/v6/latest/INR").toURL();
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", "VaultX-ATM-Simulation/1.0");
            conn.setRequestProperty("Accept", "application/json");
            conn.setConnectTimeout(2500);
            conn.setReadTimeout(2500);

            int status = conn.getResponseCode();
            if (status == 200) {
                StringBuilder sb = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        sb.append(line);
                    }
                }
                String json = sb.toString();

                BigDecimal usd = extractRate(USD_PATTERN, json);
                BigDecimal eur = extractRate(EUR_PATTERN, json);
                BigDecimal gbp = extractRate(GBP_PATTERN, json);

                if (usd != null) cachedRates.put("USD", usd);
                if (eur != null) cachedRates.put("EUR", eur);
                if (gbp != null) cachedRates.put("GBP", gbp);

                lastFetched = Instant.now();
                lastUpdatedUtc = DateTimeFormatter.ISO_INSTANT.format(lastFetched);
                isLive = true;
                LOGGER.info("Live exchange rates successfully synchronized from Open Exchange Rates API: USD=" + usd + ", EUR=" + eur + ", GBP=" + gbp);
                return;
            }
        } catch (Exception ex) {
            LOGGER.log(Level.INFO, "Live exchange rate fetch unavailable (" + ex.getMessage() + "). Operating using verified benchmark rates.");
        }

        // Fallback
        if (lastFetched == null) {
            lastFetched = Instant.now();
            lastUpdatedUtc = DateTimeFormatter.ISO_INSTANT.format(lastFetched);
            isLive = false;
        }
    }

    private BigDecimal extractRate(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        if (matcher.find()) {
            try {
                return new BigDecimal(matcher.group(1)).setScale(6, RoundingMode.HALF_UP);
            } catch (Exception ignored) {}
        }
        return null;
    }

    /**
     * Converts a base INR amount to the specified target currency.
     */
    public BigDecimal convert(BigDecimal inrAmount, String targetCurrency) {
        if (inrAmount == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        if (targetCurrency == null || "INR".equalsIgnoreCase(targetCurrency.trim())) {
            return inrAmount.setScale(2, RoundingMode.HALF_UP);
        }

        String target = targetCurrency.trim().toUpperCase();
        tryRefreshRates();

        BigDecimal rate = cachedRates.get(target);
        if (rate == null) {
            LOGGER.warning("Unknown target currency: " + target + ". Defaulting to 1:1 INR.");
            return inrAmount.setScale(2, RoundingMode.HALF_UP);
        }

        return inrAmount.multiply(rate).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Returns full metadata payload for REST API consumers.
     */
    public Map<String, Object> getRateMetadata() {
        tryRefreshRates();

        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("base", BASE_CURRENCY);
        meta.put("provider", "Open Exchange Rates API (with local benchmark fallback)");
        meta.put("isLive", isLive);
        meta.put("lastUpdated", lastUpdatedUtc);

        Map<String, Double> ratesMap = new LinkedHashMap<>();
        for (Map.Entry<String, BigDecimal> entry : cachedRates.entrySet()) {
            ratesMap.put(entry.getKey(), entry.getValue().doubleValue());
        }
        meta.put("rates", ratesMap);

        Map<String, String> symbols = new LinkedHashMap<>();
        symbols.put("INR", "₹");
        symbols.put("USD", "$");
        symbols.put("EUR", "€");
        symbols.put("GBP", "£");
        meta.put("symbols", symbols);

        return meta;
    }

    public Map<String, BigDecimal> getRates() {
        tryRefreshRates();
        return Collections.unmodifiableMap(cachedRates);
    }

    public BigDecimal getRate(String currency) {
        if (currency == null) return BigDecimal.ONE;
        tryRefreshRates();
        return cachedRates.getOrDefault(currency.toUpperCase(), BigDecimal.ONE);
    }

    public boolean isLive() {
        return isLive;
    }

    public String getLastUpdatedUtc() {
        return lastUpdatedUtc;
    }
}

