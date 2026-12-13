package com.atm.service;

import com.atm.model.BankAccount;
import com.atm.model.User;
import com.atm.repository.AccountRepository;
import com.atm.repository.UserRepository;
import com.atm.util.SessionManager;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Decoupled service responsible for sending real login notification emails
 * strictly after successful user authentication.
 * Keeps email delivery cleanly separated from authentication logic.
 */
public class LoginNotificationService {

    public static final String LOGIN_EMAIL_SUBJECT = "New Login to Your VaultX Account";

    private static final Logger LOGGER = Logger.getLogger(LoginNotificationService.class.getName());
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("hh:mm:ss a z");

    private final EmailService emailService;
    private final UserRepository userRepository;
    private final AccountRepository accountRepository;
    private final Set<String> notifiedSessionIds = ConcurrentHashMap.newKeySet();

    public LoginNotificationService() {
        this(new EmailService(), new UserRepository(), new AccountRepository());
    }

    public LoginNotificationService(EmailService emailService,
                                    UserRepository userRepository,
                                    AccountRepository accountRepository) {
        this.emailService = emailService != null ? emailService : new EmailService();
        this.userRepository = userRepository != null ? userRepository : new UserRepository();
        this.accountRepository = accountRepository != null ? accountRepository : new AccountRepository();
    }

    /**
     * Dispatches a single real email notification to the authenticated user's registered email address.
     * Never throws or revokes authentication if email delivery fails.
     */
    public EmailService.EmailDeliveryResult notifySuccessfulLogin(SessionManager.Session session) {
        return notifySuccessfulLogin(session, ZonedDateTime.now(ZoneId.systemDefault()));
    }

    public EmailService.EmailDeliveryResult notifySuccessfulLogin(SessionManager.Session session, ZonedDateTime loginTimestamp) {
        if (session == null || session.getSessionId() == null) {
            return new EmailService.EmailDeliveryResult(false, "FAILED", "Login successful, but email notification could not be sent.");
        }

        // Prevent duplicate email notifications for the same login session
        if (!notifiedSessionIds.add(session.getSessionId())) {
            LOGGER.fine("Duplicate login notification suppressed for session.");
            return new EmailService.EmailDeliveryResult(true, "SENT", "Email notification sent successfully");
        }
        if (notifiedSessionIds.size() > 5000) {
            notifiedSessionIds.clear();
        }

        try {
            // Retrieve authoritative user record & registered email from database
            User dbUser = resolveUserFromDatabase(session);
            String recipientEmail = null;
            String userName = session.getHolderName();

            if (dbUser != null) {
                recipientEmail = dbUser.getEmail();
                if (dbUser.getFullName() != null && !dbUser.getFullName().isBlank()) {
                    userName = dbUser.getFullName().trim();
                }
            } else if (session.getEmail() != null && !session.getEmail().isBlank()) {
                recipientEmail = session.getEmail().trim();
            }

            if (recipientEmail == null || recipientEmail.trim().isEmpty()) {
                LOGGER.info("No registered email address found in database for authenticated session; skipping email notification.");
                return new EmailService.EmailDeliveryResult(false, "NO_EMAIL", "Login successful, but email notification could not be sent.");
            }

            if (userName == null || userName.isBlank()) {
                userName = "Valued Customer";
            }

            String accountIdentifier = formatAccountIdentifier(session, recipientEmail.trim());
            ZonedDateTime ts = (loginTimestamp != null) ? loginTimestamp : ZonedDateTime.now(ZoneId.systemDefault());
            String actualDate = ts.format(DATE_FORMATTER);
            String actualTime = ts.format(TIME_FORMATTER);

            String plainTextBody = buildPlainTextBody(userName, accountIdentifier, actualDate, actualTime);
            String htmlBody = buildHtmlBody(userName, accountIdentifier, actualDate, actualTime);

            return emailService.sendRealLoginNotification(recipientEmail.trim(), LOGIN_EMAIL_SUBJECT, htmlBody, plainTextBody);

        } catch (Exception ex) {
            LOGGER.log(Level.WARNING, "Unexpected error dispatching login notification email", ex);
            return new EmailService.EmailDeliveryResult(false, "FAILED", "Login successful, but email notification could not be sent.");
        }
    }

    private User resolveUserFromDatabase(SessionManager.Session session) {
        try {
            if (session.getUserId() != null) {
                Optional<User> uOpt = userRepository.findById(session.getUserId());
                if (uOpt.isPresent()) {
                    return uOpt.get();
                }
            }
            if (session.getAccountId() != null) {
                Optional<BankAccount> accOpt = accountRepository.findById(session.getAccountId());
                if (accOpt.isPresent() && accOpt.get().getUserId() != null) {
                    Optional<User> uOpt = userRepository.findById(accOpt.get().getUserId());
                    if (uOpt.isPresent()) {
                        return uOpt.get();
                    }
                }
            }
            if (session.getEmail() != null && !session.getEmail().isBlank()) {
                return userRepository.findByEmail(session.getEmail().trim()).orElse(null);
            }
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Failed to resolve user email from database", e);
        }
        return null;
    }

    public static String formatAccountIdentifier(SessionManager.Session session, String email) {
        String accNum = (session != null) ? session.getAccountNumber() : null;
        if (accNum != null && accNum.length() >= 4) {
            String maskedAcc = "•••• •••• " + accNum.substring(accNum.length() - 4);
            return (email != null && !email.isBlank()) ? maskedAcc + " (" + email + ")" : maskedAcc;
        }
        return (email != null && !email.isBlank()) ? email : "VaultX Account";
    }

    public static String buildPlainTextBody(String userName, String accountIdentifier, String date, String time) {
        return "Hello " + userName + ",\n\n"
                + "A successful login to your VaultX account was detected.\n\n"
                + "Login Details:\n"
                + "- Account: " + accountIdentifier + "\n"
                + "- Activity: Successful Login\n"
                + "- Date: " + date + "\n"
                + "- Time: " + time + "\n\n"
                + "If you do not recognize this activity, please change your password and contact your account administrator.\n\n"
                + "Your Money. Your Control. Your Vault.\n\n"
                + "This is an automated security notification from VaultX.\n";
    }

    public static String buildHtmlBody(String userName, String accountIdentifier, String date, String time) {
        String safeName = EmailService.escapeHtml(userName);
        String safeAccount = EmailService.escapeHtml(accountIdentifier);
        String safeDate = EmailService.escapeHtml(date);
        String safeTime = EmailService.escapeHtml(time);

        String template = """
            <!DOCTYPE html>
            <html lang="en">
            <head>
              <meta charset="utf-8">
              <meta name="viewport" content="width=device-width, initial-scale=1.0">
              <title>New Login to Your VaultX Account</title>
            </head>
            <body style="margin:0; padding:0; background-color:#1E2329; font-family:-apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; color:#E5E7EB;">
              <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="background-color:#1E2329; padding:32px 16px;">
                <tr>
                  <td align="center">
                    <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="max-width:600px; background-color:#2B3139; border:1px solid #3A414A; border-radius:12px; overflow:hidden;">
                      <tr>
                        <td style="background-color:#1E2329; padding:26px 32px; text-align:center; border-bottom:3px solid #C18B63;">
                          <div style="font-size:26px; font-weight:800; letter-spacing:-0.02em; color:#E5E7EB;">
                            Vault<span style="color:#C18B63;">X</span>
                          </div>
                          <div style="font-size:11px; text-transform:uppercase; letter-spacing:1.8px; color:#8F9BA8; margin-top:4px;">
                            Security Notification
                          </div>
                        </td>
                      </tr>
                      <tr>
                        <td style="padding:32px;">
                          <p style="margin:0 0 16px 0; font-size:16px; font-weight:600; color:#E5E7EB;">
                            Hello {{USER_NAME}},
                          </p>
                          <p style="margin:0 0 24px 0; font-size:14px; line-height:1.6; color:#E5E7EB;">
                            A successful login to your VaultX account was detected.
                          </p>

                          <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="background-color:#1E2329; border:1px solid #3A414A; border-radius:8px; margin-bottom:24px;">
                            <tr>
                              <td style="padding:14px 18px; border-bottom:1px solid #3A414A; font-size:12px; font-weight:700; text-transform:uppercase; letter-spacing:1px; color:#C18B63;">
                                Login Details
                              </td>
                            </tr>
                            <tr>
                              <td style="padding:16px 18px;">
                                <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="font-size:13px; line-height:1.7;">
                                  <tr>
                                    <td style="color:#8F9BA8; width:120px; padding:4px 0;">Account:</td>
                                    <td style="color:#E5E7EB; font-weight:600; padding:4px 0;">{{ACCOUNT_ID}}</td>
                                  </tr>
                                  <tr>
                                    <td style="color:#8F9BA8; width:120px; padding:4px 0;">Activity:</td>
                                    <td style="color:#4E9F76; font-weight:600; padding:4px 0;">Successful Login</td>
                                  </tr>
                                  <tr>
                                    <td style="color:#8F9BA8; width:120px; padding:4px 0;">Date:</td>
                                    <td style="color:#E5E7EB; font-weight:600; padding:4px 0;">{{LOGIN_DATE}}</td>
                                  </tr>
                                  <tr>
                                    <td style="color:#8F9BA8; width:120px; padding:4px 0;">Time:</td>
                                    <td style="color:#E5E7EB; font-weight:600; padding:4px 0;">{{LOGIN_TIME}}</td>
                                  </tr>
                                </table>
                              </td>
                            </tr>
                          </table>

                          <div style="background-color:#1E2329; border-left:3px solid #C18B63; padding:14px 16px; border-radius:4px; margin-bottom:24px; font-size:13px; line-height:1.6; color:#E5E7EB;">
                            If you do not recognize this activity, please change your password and contact your account administrator.
                          </div>

                          <p style="margin:0; font-size:13px; font-weight:600; color:#C18B63; letter-spacing:0.3px;">
                            Your Money. Your Control. Your Vault.
                          </p>
                        </td>
                      </tr>
                      <tr>
                        <td style="background-color:#1E2329; padding:18px 24px; text-align:center; border-top:1px solid #3A414A; font-size:11px; color:#8F9BA8;">
                          This is an automated security notification from VaultX.
                        </td>
                      </tr>
                    </table>
                  </td>
                </tr>
              </table>
            </body>
            </html>
            """;

        return template
                .replace("{{USER_NAME}}", safeName)
                .replace("{{ACCOUNT_ID}}", safeAccount)
                .replace("{{LOGIN_DATE}}", safeDate)
                .replace("{{LOGIN_TIME}}", safeTime);
    }
}
