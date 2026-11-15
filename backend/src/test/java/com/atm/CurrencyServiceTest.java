package com.atm;

import com.atm.database.DatabaseConnection;
import com.atm.model.BankAccount;
import com.atm.model.User;
import com.atm.repository.AccountRepository;
import com.atm.repository.UserRepository;
import com.atm.service.ExchangeRateService;
import com.atm.util.PasswordHasher;
import com.atm.util.ReceiptFormatter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

public class CurrencyServiceTest {

    private static ExchangeRateService exchangeRateService;
    private static UserRepository userRepository;
    private static AccountRepository accountRepository;

    @BeforeAll
    public static void setup() {
        DatabaseConnection.initializeDatabase();
        exchangeRateService = new ExchangeRateService();
        userRepository = new UserRepository();
        accountRepository = new AccountRepository();
    }

    @Test
    @DisplayName("1. ExchangeRateService returns positive rates for all supported currencies")
    public void testExchangeRatesAvailable() {
        Map<String, BigDecimal> rates = exchangeRateService.getRates();
        assertNotNull(rates);
        assertEquals(BigDecimal.ONE.setScale(6, RoundingMode.HALF_UP), rates.get("INR"));
        assertTrue(rates.containsKey("USD"));
        assertTrue(rates.containsKey("EUR"));
        assertTrue(rates.containsKey("GBP"));

        assertTrue(rates.get("USD").compareTo(BigDecimal.ZERO) > 0);
        assertTrue(rates.get("EUR").compareTo(BigDecimal.ZERO) > 0);
        assertTrue(rates.get("GBP").compareTo(BigDecimal.ZERO) > 0);
    }

    @Test
    @DisplayName("2. Currency conversion calculation with RoundingMode.HALF_UP")
    public void testConversionCalculations() {
        BigDecimal amountInInr = new BigDecimal("10000.00");

        // INR to INR
        BigDecimal inrConverted = exchangeRateService.convert(amountInInr, "INR");
        assertEquals(new BigDecimal("10000.00"), inrConverted);

        // INR to USD
        BigDecimal usdConverted = exchangeRateService.convert(amountInInr, "USD");
        assertNotNull(usdConverted);
        assertTrue(usdConverted.compareTo(BigDecimal.ZERO) > 0);
        assertEquals(2, usdConverted.scale());

        // Null amount safety
        BigDecimal nullConverted = exchangeRateService.convert(null, "USD");
        assertEquals(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), nullConverted);
    }

    @Test
    @DisplayName("3. Rate metadata payload includes symbols, base, and timestamp")
    public void testRateMetadata() {
        Map<String, Object> meta = exchangeRateService.getRateMetadata();
        assertNotNull(meta);
        assertEquals("INR", meta.get("base"));
        assertNotNull(meta.get("lastUpdated"));
        assertNotNull(meta.get("rates"));
        assertNotNull(meta.get("symbols"));

        @SuppressWarnings("unchecked")
        Map<String, String> symbols = (Map<String, String>) meta.get("symbols");
        assertEquals("₹", symbols.get("INR"));
        assertEquals("$", symbols.get("USD"));
        assertEquals("€", symbols.get("EUR"));
        assertEquals("£", symbols.get("GBP"));
    }

    @Test
    @DisplayName("4. User preferred currency persistence and update")
    public void testUserCurrencyPreferencePersistence() throws Exception {
        String testEmail = "currency_test_" + System.currentTimeMillis() + "@vaultx.bank";
        User user = new User();
        user.setFullName("Currency Test User");
        user.setEmail(testEmail);
        user.setPasswordHash(PasswordHasher.hashPassword("Password@2026"));
        user.setPreferredCurrency("INR");
        user = userRepository.save(user);

        assertNotNull(user.getUserId());
        assertEquals("INR", user.getPreferredCurrency());

        // Update preference to USD
        boolean updated = userRepository.updatePreferredCurrency(user.getUserId(), "USD");
        assertTrue(updated);

        Optional<User> fetched = userRepository.findById(user.getUserId());
        assertTrue(fetched.isPresent());
        assertEquals("USD", fetched.get().getPreferredCurrency());

        // Update preference back to INR
        userRepository.updatePreferredCurrency(user.getUserId(), "INR");
        Optional<User> fetchedInr = userRepository.findById(user.getUserId());
        assertTrue(fetchedInr.isPresent());
        assertEquals("INR", fetchedInr.get().getPreferredCurrency());
    }

    @Test
    @DisplayName("5. BankAccount base currency defaults to INR")
    public void testBankAccountBaseCurrency() throws Exception {
        BankAccount account = new BankAccount();
        assertEquals("INR", account.getBaseCurrency());

        String accNum = accountRepository.generateUniqueAccountNumber();
        account.setAccountNumber(accNum);
        account.setHolderName("INR Account Test");
        account.setPinHash(PasswordHasher.hashPin("1234"));
        account.setBalance(new BigDecimal("25000.00"));
        account.setBaseCurrency("INR");
        account = accountRepository.save(account);

        assertNotNull(account.getAccountId());
        Optional<BankAccount> fetched = accountRepository.findById(account.getAccountId());
        assertTrue(fetched.isPresent());
        assertEquals("INR", fetched.get().getBaseCurrency());
    }

    @Test
    @DisplayName("6. Indian number formatting verifies lakh and crore separators")
    public void testIndianNumberFormatting() {
        assertEquals("5,250.00", ReceiptFormatter.formatAmount(new BigDecimal("5250.00")));
        assertEquals("1,25,000.00", ReceiptFormatter.formatAmount(new BigDecimal("125000.00")));
        assertEquals("10,00,000.00", ReceiptFormatter.formatAmount(new BigDecimal("1000000.00")));
        assertEquals("1,00,00,000.00", ReceiptFormatter.formatAmount(new BigDecimal("10000000.00")));
        assertEquals("-2,500.00", ReceiptFormatter.formatAmount(new BigDecimal("-2500.00")));
    }
}

