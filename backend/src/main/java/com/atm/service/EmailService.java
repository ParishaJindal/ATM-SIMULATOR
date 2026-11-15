package com.atm.service;

import jakarta.mail.Authenticator;
import jakarta.mail.Message;
import jakarta.mail.PasswordAuthentication;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;

import java.io.InputStream;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Enterprise Email Delivery Service using Jakarta Mail / SMTP.
 * Loads configuration from environment variables and application.properties.
 * Automatically falls back to a development-only mock logger when SMTP is unconfigured,
 * ensuring robust testability while delivering real emails in production.
 */
public class EmailService {

    private static final Logger LOGGER = Logger.getLogger(EmailService.class.getName());

    private final String host;
    private final int port;
    private final String username;
    private final String password;
    private final String fromAddress;
    private final boolean auth;
    private final boolean starttls;
    private final boolean ssl;
    private final boolean isConfigured;

    public EmailService() {
        Properties props = new Properties();
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("application.properties")) {
            if (in != null) {
                props.load(in);
            }
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Could not load application.properties for email service", e);
        }

        // Environment variables take precedence over application.properties
        String envHost = System.getenv("SMTP_HOST");
        String envPort = System.getenv("SMTP_PORT");
        String envUser = System.getenv("SMTP_USER");
        if (envUser == null) envUser = System.getenv("SMTP_USERNAME");
        String envPass = System.getenv("SMTP_PASSWORD");
        if (envPass == null) envPass = System.getenv("SMTP_PASS");
        String envFrom = System.getenv("SMTP_FROM");

        this.host = (envHost != null && !envHost.trim().isEmpty()) ? envHost.trim() : props.getProperty("mail.smtp.host", "").trim();
        this.port = (envPort != null && !envPort.trim().isEmpty()) ? Integer.parseInt(envPort.trim()) : Integer.parseInt(props.getProperty("mail.smtp.port", "587"));
        this.username = (envUser != null && !envUser.trim().isEmpty()) ? envUser.trim() : props.getProperty("mail.smtp.user", "").trim();
        this.password = (envPass != null) ? envPass : props.getProperty("mail.smtp.password", "");
        this.fromAddress = (envFrom != null && !envFrom.trim().isEmpty()) ? envFrom.trim() : props.getProperty("mail.smtp.from", "VaultX Security <no-reply@vaultx.bank>");

        this.auth = Boolean.parseBoolean(System.getenv().getOrDefault("SMTP_AUTH", props.getProperty("mail.smtp.auth", "true")));
        this.starttls = Boolean.parseBoolean(System.getenv().getOrDefault("SMTP_STARTTLS", props.getProperty("mail.smtp.starttls.enable", "true")));
        this.ssl = Boolean.parseBoolean(System.getenv().getOrDefault("SMTP_SSL", props.getProperty("mail.smtp.ssl.enable", "false")));

        this.isConfigured = this.host != null && !this.host.isEmpty() && this.username != null && !this.username.isEmpty();

        if (this.isConfigured) {
            LOGGER.info("EmailService initialized with active SMTP provider: " + this.host + ":" + this.port + " (From: " + this.fromAddress + ")");
        } else {
            LOGGER.info("EmailService running in Development/Mock mode. Real SMTP credentials not detected. OTPs will be securely logged to server console.");
        }
    }

    /**
     * Sends an OTP verification email to the user.
     *
     * @param toEmail The recipient's email address.
     * @param otp     The 6-digit one-time password.
     * @param purpose Purpose string ("REGISTRATION" or "PASSWORD_RESET").
     * @throws Exception If real delivery is configured but fails.
     */
    public void sendOtpEmail(String toEmail, String otp, String purpose) throws Exception {
        if (toEmail == null || toEmail.trim().isEmpty()) {
            throw new IllegalArgumentException("Recipient email address cannot be empty.");
        }

        String subject;
        String actionTitle;
        String actionDescription;

        if ("PASSWORD_RESET".equalsIgnoreCase(purpose)) {
            subject = "VaultX — Password Recovery Verification Code";
            actionTitle = "Password Recovery Request";
            actionDescription = "We received a request to reset your VaultX online banking password. Use the verification code below to authorize this password change.";
        } else {
            subject = "VaultX — Verify Your Email Address";
            actionTitle = "Email Verification";
            actionDescription = "Thank you for opening an account with VaultX Institutional Banking. Please use the 6-digit verification code below to complete your registration.";
        }

        String htmlBody = buildHtmlTemplate(actionTitle, actionDescription, otp, 5);

        if (isConfigured) {
            sendRealEmail(toEmail.trim(), subject, htmlBody);
            LOGGER.info("Successfully delivered OTP email to: " + maskEmail(toEmail));
        } else {
            logDevMockEmail(toEmail.trim(), subject, otp, purpose);
        }
    }

    /**
     * Sends an account security alert email when the ATM PIN is successfully updated.
     */
    public void sendPinChangeNotification(String toEmail, String recipientName) throws Exception {
        if (toEmail == null || toEmail.trim().isEmpty()) {
            return;
        }

        String subject = "VaultX — ATM PIN Updated";
        String htmlBody = """
            <!DOCTYPE html>
            <html>
            <head>
              <meta charset="utf-8">
              <style>
                body { margin: 0; padding: 0; background-color: #141B24; font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; color: #E5E7EB; }
                .container { max-width: 580px; margin: 30px auto; background-color: #1E2329; border: 1.5px solid #3A414A; border-radius: 14px; overflow: hidden; }
                .header { background-color: #141B24; padding: 24px; text-align: center; border-bottom: 2px solid #C18B63; }
                .body { padding: 32px; font-size: 14px; line-height: 1.6; color: #E5E7EB; }
                .alert-box { background: rgba(193, 139, 99, 0.12); border-left: 3px solid #C18B63; padding: 14px 16px; border-radius: 4px; margin: 20px 0; }
                .footer { background-color: #141B24; padding: 16px; text-align: center; font-size: 11px; color: #626B75; }
              </style>
            </head>
            <body>
              <div class="container">
                <div class="header">
                  <h1 style="color: #E5E7EB; margin: 0; font-size: 22px;">Vault<span style="color: #C18B63;">X</span></h1>
                </div>
                <div class="body">
                  <p>Dear %s,</p>
                  <p>Your VaultX ATM PIN was successfully updated.</p>
                  <div class="alert-box">
                    <strong>Important Security Notice:</strong><br>
                    If you did not make this change, please secure your account immediately or contact VaultX support.
                  </div>
                  <p style="color: #8F9BA8; font-size: 13px;">For your protection, neither your previous nor your new PIN is ever included in emails.</p>
                </div>
                <div class="footer">
                  &copy; 2026 VaultX ATM Simulation System &bull; Automated Security Alert
                </div>
              </div>
            </body>
            </html>
            """.formatted(recipientName != null ? recipientName : "Valued Customer");

        if (isConfigured) {
            sendRealEmail(toEmail.trim(), subject, htmlBody);
            LOGGER.info("Delivered PIN change alert to: " + maskEmail(toEmail));
        } else {
            System.out.println("\n================================================================================");
            System.out.println("  [VAULTX SECURITY ALERT] — ATM PIN UPDATED");
            System.out.println("================================================================================");
            System.out.println("  To       : " + toEmail.trim());
            System.out.println("  Subject  : " + subject);
            System.out.println("  Message  : Your VaultX ATM PIN was successfully updated.");
            System.out.println("             If you did not make this change, please secure your account immediately.");
            System.out.println("================================================================================\n");
        }
    }

    private void sendRealEmail(String toEmail, String subject, String htmlContent) throws Exception {
        Properties mailProps = new Properties();
        mailProps.put("mail.smtp.host", host);
        mailProps.put("mail.smtp.port", String.valueOf(port));
        mailProps.put("mail.smtp.auth", String.valueOf(auth));

        if (ssl) {
            mailProps.put("mail.smtp.ssl.enable", "true");
            mailProps.put("mail.smtp.socketFactory.port", String.valueOf(port));
            mailProps.put("mail.smtp.socketFactory.class", "javax.net.ssl.SSLSocketFactory");
        } else if (starttls) {
            mailProps.put("mail.smtp.starttls.enable", "true");
            mailProps.put("mail.smtp.starttls.required", "true");
        }

        // Connection timeouts to prevent hanging
        mailProps.put("mail.smtp.connectiontimeout", "8000");
        mailProps.put("mail.smtp.timeout", "8000");

        Session session;
        if (auth && username != null && !username.isEmpty()) {
            session = Session.getInstance(mailProps, new Authenticator() {
                @Override
                protected PasswordAuthentication getPasswordAuthentication() {
                    return new PasswordAuthentication(username, password);
                }
            });
        } else {
            session = Session.getInstance(mailProps);
        }

        MimeMessage message = new MimeMessage(session);
        message.setFrom(new InternetAddress(fromAddress));
        message.setRecipient(Message.RecipientType.TO, new InternetAddress(toEmail));
        message.setSubject(subject, "UTF-8");
        message.setContent(htmlContent, "text/html; charset=UTF-8");

        Transport.send(message);
    }

    private void logDevMockEmail(String toEmail, String subject, String otp, String purpose) {
        String border = "================================================================================";
        System.out.println("\n" + border);
        System.out.println("  [VAULTX DEV-MOCK EMAIL SENDER] — REAL SMTP UNCONFIGURED");
        System.out.println(border);
        System.out.println("  To       : " + toEmail);
        System.out.println("  Subject  : " + subject);
        System.out.println("  Purpose  : " + purpose);
        System.out.println("  OTP CODE : [ " + otp + " ]  (Valid for 5 minutes)");
        System.out.println("  Note     : Configure SMTP_HOST/SMTP_USER/SMTP_PASSWORD in env for live SMTP.");
        System.out.println(border + "\n");
    }

    private String buildHtmlTemplate(String title, String description, String otp, int expiryMinutes) {
        return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta charset="utf-8">
              <style>
                body { margin: 0; padding: 0; background-color: #141B24; font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; color: #E5E7EB; }
                .email-container { max-width: 580px; margin: 30px auto; background-color: #1E2329; border: 1.5px solid #3A414A; border-radius: 14px; overflow: hidden; box-shadow: 0 10px 30px rgba(0,0,0,0.5); }
                .email-header { background-color: #141B24; padding: 28px 24px; text-align: center; border-bottom: 2px solid #C18B63; }
                .brand-title { font-size: 24px; font-weight: 800; color: #E5E7EB; letter-spacing: -0.5px; margin: 0; }
                .brand-accent { color: #C18B63; }
                .brand-subtitle { font-size: 12px; color: #8F9BA8; margin-top: 4px; text-transform: uppercase; letter-spacing: 1.5px; }
                .email-body { padding: 36px 32px; }
                .action-title { font-size: 18px; font-weight: 700; color: #E5E7EB; margin-top: 0; margin-bottom: 12px; }
                .action-desc { font-size: 14px; color: #8F9BA8; line-height: 1.6; margin-bottom: 28px; }
                .otp-box { background-color: #252B32; border: 1.5px dashed #C18B63; border-radius: 12px; padding: 20px; text-align: center; margin-bottom: 28px; }
                .otp-label { font-size: 11px; text-transform: uppercase; letter-spacing: 2px; color: #C18B63; font-weight: 700; margin-bottom: 8px; }
                .otp-code { font-family: 'Courier New', Courier, monospace; font-size: 38px; font-weight: 800; letter-spacing: 10px; color: #FFFFFF; margin: 0; }
                .expiry-pill { display: inline-block; background-color: rgba(193, 139, 99, 0.15); color: #D4A17D; font-size: 12px; font-weight: 600; padding: 4px 12px; border-radius: 999px; margin-top: 10px; }
                .security-notice { background-color: #252B32; border-left: 3px solid #C18B63; padding: 14px 16px; border-radius: 4px; font-size: 12px; color: #8F9BA8; line-height: 1.5; margin-bottom: 24px; }
                .security-notice strong { color: #E5E7EB; }
                .email-footer { background-color: #141B24; padding: 20px 24px; text-align: center; font-size: 11px; color: #626B75; border-top: 1px solid #3A414A; }
                .email-footer a { color: #C18B63; text-decoration: none; }
              </style>
            </head>
            <body>
              <div class="email-container">
                <div class="email-header">
                  <h1 class="brand-title">Vault<span class="brand-accent">X</span></h1>
                  <div class="brand-subtitle">ATM Simulation & Institutional Banking</div>
                </div>
                <div class="email-body">
                  <h2 class="action-title">%s</h2>
                  <p class="action-desc">%s</p>
                  
                  <div class="otp-box">
                    <div class="otp-label">Your Verification Code</div>
                    <div class="otp-code">%s</div>
                    <div class="expiry-pill">&#9200; Valid for %d minutes</div>
                  </div>
                  
                  <div class="security-notice">
                    <strong>Security Notice:</strong> VaultX personnel will never call or message you asking for your password, PIN, or verification code. If you did not request this, please disregard this email.
                  </div>
                </div>
                <div class="email-footer">
                  &copy; 2026 VaultX ATM Simulation System &bull; Programming in Java (25CSE0202)<br>
                  This is an automated institutional message. Please do not reply directly to this email.
                </div>
              </div>
            </body>
            </html>
            """.formatted(title, description, otp, expiryMinutes);
    }

    private String maskEmail(String email) {
        if (email == null || !email.contains("@")) return "***";
        String[] parts = email.split("@", 2);
        String name = parts[0];
        if (name.length() <= 2) return name.charAt(0) + "***@" + parts[1];
        return name.charAt(0) + "***" + name.charAt(name.length() - 1) + "@" + parts[1];
    }

    public boolean isConfigured() {
        return isConfigured;
    }
}

