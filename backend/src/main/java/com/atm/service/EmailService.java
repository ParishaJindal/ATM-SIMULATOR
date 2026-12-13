package com.atm.service;

import jakarta.mail.Authenticator;
import jakarta.mail.BodyPart;
import jakarta.mail.Message;
import jakarta.mail.PasswordAuthentication;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;

import java.io.InputStream;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Enterprise Email Delivery Service using Jakarta Mail / Angus Mail SMTP.
 * Loads configuration from environment variables and application.properties.
 * Login security notifications strictly require real SMTP delivery with zero mock fallback.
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

    /**
     * Structured delivery outcome ensuring honest status reporting.
     */
    public static class EmailDeliveryResult {
        private final boolean sent;
        private final String status;       // SENT, UNCONFIGURED, FAILED
        private final String userMessage;

        public EmailDeliveryResult(boolean sent, String status, String userMessage) {
            this.sent = sent;
            this.status = status;
            this.userMessage = userMessage;
        }

        public boolean isSent() {
            return sent;
        }

        public String getStatus() {
            return status;
        }

        public String getUserMessage() {
            return userMessage;
        }
    }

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
        if (envUser == null || envUser.isBlank()) envUser = System.getenv("SMTP_USERNAME");
        String envPass = System.getenv("SMTP_PASSWORD");
        if (envPass == null || envPass.isBlank()) envPass = System.getenv("SMTP_PASS");
        String envFrom = System.getenv("SMTP_FROM");

        this.host = (envHost != null && !envHost.trim().isEmpty()) ? envHost.trim() : props.getProperty("mail.smtp.host", "").trim();
        int parsedPort = 587;
        try {
            String pStr = (envPort != null && !envPort.trim().isEmpty()) ? envPort.trim() : props.getProperty("mail.smtp.port", "587").trim();
            parsedPort = Integer.parseInt(pStr);
        } catch (NumberFormatException ignored) {}
        this.port = parsedPort;

        this.username = (envUser != null && !envUser.trim().isEmpty()) ? envUser.trim() : props.getProperty("mail.smtp.user", "").trim();
        this.password = (envPass != null && !envPass.isEmpty()) ? envPass : props.getProperty("mail.smtp.password", "");
        String rawFrom = (envFrom != null && !envFrom.trim().isEmpty()) ? envFrom.trim() : props.getProperty("mail.smtp.from", "").trim();
        this.fromAddress = !rawFrom.isEmpty() ? rawFrom : (!this.username.isEmpty() ? "VaultX Security <" + this.username + ">" : "VaultX Security <no-reply@vaultx.bank>");

        this.auth = Boolean.parseBoolean(System.getenv().getOrDefault("SMTP_AUTH", props.getProperty("mail.smtp.auth", "true")));
        this.starttls = Boolean.parseBoolean(System.getenv().getOrDefault("SMTP_STARTTLS", props.getProperty("mail.smtp.starttls.enable", "true")));
        this.ssl = Boolean.parseBoolean(System.getenv().getOrDefault("SMTP_SSL", props.getProperty("mail.smtp.ssl.enable", "false")));

        boolean hasHost = this.host != null && !this.host.isEmpty();
        boolean hasCreds = !this.auth || (this.username != null && !this.username.isEmpty() && this.password != null && !this.password.isEmpty());
        this.isConfigured = hasHost && hasCreds;

        if (this.isConfigured) {
            LOGGER.info("EmailService initialized with active SMTP provider: " + this.host + ":" + this.port);
        } else {
            LOGGER.warning("EmailService: Real SMTP credentials not fully configured (requires SMTP_HOST, SMTP_PORT, SMTP_USER, SMTP_PASSWORD, SMTP_FROM).");
        }
    }

    /**
     * Explicit constructor for dependency injection and deterministic testing.
     */
    public EmailService(String host, int port, String username, String password, String fromAddress,
                        boolean auth, boolean starttls, boolean ssl) {
        this.host = host != null ? host.trim() : "";
        this.port = port;
        this.username = username != null ? username.trim() : "";
        this.password = password != null ? password : "";
        this.fromAddress = (fromAddress != null && !fromAddress.trim().isEmpty())
                ? fromAddress.trim()
                : (!this.username.isEmpty() ? "VaultX Security <" + this.username + ">" : "VaultX Security <no-reply@vaultx.bank>");
        this.auth = auth;
        this.starttls = starttls;
        this.ssl = ssl;

        boolean hasHost = !this.host.isEmpty();
        boolean hasCreds = !this.auth || (!this.username.isEmpty() && !this.password.isEmpty());
        this.isConfigured = hasHost && hasCreds;
    }

    /**
     * Strictly sends a real login security notification email via SMTP (no mock fallback).
     * Verifies SMTP connection, authentication, and message acceptance by the SMTP server.
     */
    public EmailDeliveryResult sendRealLoginNotification(String toEmail, String subject, String htmlBody, String plainTextBody) {
        if (toEmail == null || toEmail.trim().isEmpty()) {
            return new EmailDeliveryResult(false, "FAILED", "Login successful, but email notification could not be sent.");
        }

        if (!isConfigured) {
            LOGGER.warning("Login email notification skipped: SMTP credentials are missing. Configure SMTP_HOST, SMTP_PORT, SMTP_USER, SMTP_PASSWORD, SMTP_FROM.");
            return new EmailDeliveryResult(false, "UNCONFIGURED", "Login successful, but email notification could not be sent.");
        }

        try {
            sendRealEmailMultipart(toEmail.trim(), subject, htmlBody, plainTextBody);
            LOGGER.info("SMTP server accepted login notification email for: " + maskEmail(toEmail));
            return new EmailDeliveryResult(true, "SENT", "Email notification sent successfully");
        } catch (Exception ex) {
            // Log error class & message safely without exposing credentials
            LOGGER.log(Level.WARNING, "Failed to deliver login notification email via SMTP (" + ex.getClass().getSimpleName() + ")");
            return new EmailDeliveryResult(false, "FAILED", "Login successful, but email notification could not be sent.");
        }
    }

    /**
     * Sends an OTP verification email (used by Password Recovery).
     */
    public void sendOtpEmail(String toEmail, String otp, String purpose) throws Exception {
        if (toEmail == null || toEmail.trim().isEmpty()) {
            throw new IllegalArgumentException("Recipient email address cannot be empty.");
        }

        String subject = "PASSWORD_RESET".equalsIgnoreCase(purpose)
                ? "VaultX — Password Recovery Verification Code"
                : "VaultX — Verify Your Email Address";
        String actionTitle = "PASSWORD_RESET".equalsIgnoreCase(purpose)
                ? "Password Recovery Request"
                : "Email Verification";
        String actionDescription = "PASSWORD_RESET".equalsIgnoreCase(purpose)
                ? "We received a request to reset your VaultX online banking password. Use the verification code below to authorize this password change."
                : "Thank you for opening an account with VaultX Institutional Banking. Please use the 6-digit verification code below to complete your registration.";

        String htmlBody = buildHtmlTemplate(actionTitle, actionDescription, otp, 5);

        if (isConfigured) {
            sendRealEmailMultipart(toEmail.trim(), subject, htmlBody, actionDescription + " Code: " + otp);
            LOGGER.info("Successfully delivered email to: " + maskEmail(toEmail));
        } else {
            LOGGER.warning("OTP email not dispatched via SMTP because SMTP credentials are not configured.");
            throw new IllegalStateException("SMTP email service is not configured.");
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
        String safeName = escapeHtml(recipientName != null ? recipientName : "Valued Customer");
        String htmlBody = """
            <!DOCTYPE html>
            <html>
            <head>
              <meta charset="utf-8">
              <style>
                body { margin: 0; padding: 0; background-color: #1E2329; font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; color: #E5E7EB; }
                .container { max-width: 580px; margin: 30px auto; background-color: #2B3139; border: 1px solid #3A414A; border-radius: 14px; overflow: hidden; }
                .header { background-color: #1E2329; padding: 24px; text-align: center; border-bottom: 2px solid #C18B63; }
                .body { padding: 32px; font-size: 14px; line-height: 1.6; color: #E5E7EB; }
                .alert-box { background: rgba(193, 139, 99, 0.12); border-left: 3px solid #C18B63; padding: 14px 16px; border-radius: 4px; margin: 20px 0; }
                .footer { background-color: #1E2329; padding: 16px; text-align: center; font-size: 11px; color: #8F9BA8; }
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
            """.formatted(safeName);

        String plainText = "Dear " + (recipientName != null ? recipientName : "Valued Customer") + ",\n\n"
                + "Your VaultX ATM PIN was successfully updated.\n"
                + "If you did not make this change, please secure your account immediately.\n";

        if (isConfigured) {
            sendRealEmailMultipart(toEmail.trim(), subject, htmlBody, plainText);
            LOGGER.info("Delivered PIN change alert to: " + maskEmail(toEmail));
        } else {
            LOGGER.info("PIN change email alert skipped (SMTP not configured).");
        }
    }

    /**
     * Connects to the SMTP server using TLS/SSL authentication, builds a multipart/alternative
     * MIME email, verifies SMTP authentication, and dispatches the message.
     */
    protected void sendRealEmailMultipart(String toEmail, String subject, String htmlContent, String plainTextContent) throws Exception {
        Properties mailProps = new Properties();
        mailProps.put("mail.smtp.host", host);
        mailProps.put("mail.smtp.port", String.valueOf(port));
        mailProps.put("mail.smtp.auth", String.valueOf(auth));

        if (ssl) {
            mailProps.put("mail.smtp.ssl.enable", "true");
            mailProps.put("mail.smtp.ssl.protocols", "TLSv1.2 TLSv1.3");
            mailProps.put("mail.smtp.socketFactory.port", String.valueOf(port));
            mailProps.put("mail.smtp.socketFactory.class", "javax.net.ssl.SSLSocketFactory");
        } else if (starttls) {
            mailProps.put("mail.smtp.starttls.enable", "true");
            mailProps.put("mail.smtp.starttls.required", "true");
            mailProps.put("mail.smtp.ssl.protocols", "TLSv1.2 TLSv1.3");
        }

        // Strict timeouts to prevent hanging login requests
        mailProps.put("mail.smtp.connectiontimeout", "8000");
        mailProps.put("mail.smtp.timeout", "8000");
        mailProps.put("mail.smtp.writetimeout", "8000");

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

        MimeMultipart multipart = new MimeMultipart("alternative");

        if (plainTextContent != null && !plainTextContent.isEmpty()) {
            BodyPart textPart = new MimeBodyPart();
            textPart.setContent(plainTextContent, "text/plain; charset=UTF-8");
            multipart.addBodyPart(textPart);
        }

        BodyPart htmlPart = new MimeBodyPart();
        htmlPart.setContent(htmlContent, "text/html; charset=UTF-8");
        multipart.addBodyPart(htmlPart);

        message.setContent(multipart);
        message.saveChanges();

        try (Transport transport = session.getTransport("smtp")) {
            if (auth && !username.isEmpty()) {
                transport.connect(host, port, username, password);
            } else {
                transport.connect(host, port, null, null);
            }
            transport.sendMessage(message, message.getAllRecipients());
        }
    }

    private String buildHtmlTemplate(String title, String description, String otp, int expiryMinutes) {
        return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta charset="utf-8">
              <style>
                body { margin: 0; padding: 0; background-color: #1E2329; font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; color: #E5E7EB; }
                .email-container { max-width: 580px; margin: 30px auto; background-color: #2B3139; border: 1px solid #3A414A; border-radius: 14px; overflow: hidden; }
                .email-header { background-color: #1E2329; padding: 28px 24px; text-align: center; border-bottom: 2px solid #C18B63; }
                .brand-title { font-size: 24px; font-weight: 800; color: #E5E7EB; letter-spacing: -0.5px; margin: 0; }
                .brand-accent { color: #C18B63; }
                .brand-subtitle { font-size: 12px; color: #8F9BA8; margin-top: 4px; text-transform: uppercase; letter-spacing: 1.5px; }
                .email-body { padding: 36px 32px; }
                .action-title { font-size: 18px; font-weight: 700; color: #E5E7EB; margin-top: 0; margin-bottom: 12px; }
                .action-desc { font-size: 14px; color: #8F9BA8; line-height: 1.6; margin-bottom: 28px; }
                .otp-box { background-color: #1E2329; border: 1.5px dashed #C18B63; border-radius: 12px; padding: 20px; text-align: center; margin-bottom: 28px; }
                .otp-label { font-size: 11px; text-transform: uppercase; letter-spacing: 2px; color: #C18B63; font-weight: 700; margin-bottom: 8px; }
                .otp-code { font-family: 'Courier New', Courier, monospace; font-size: 38px; font-weight: 800; letter-spacing: 10px; color: #FFFFFF; margin: 0; }
                .expiry-pill { display: inline-block; background-color: rgba(193, 139, 99, 0.15); color: #D4A17D; font-size: 12px; font-weight: 600; padding: 4px 12px; border-radius: 999px; margin-top: 10px; }
                .security-notice { background-color: #1E2329; border-left: 3px solid #C18B63; padding: 14px 16px; border-radius: 4px; font-size: 12px; color: #8F9BA8; line-height: 1.5; margin-bottom: 24px; }
                .security-notice strong { color: #E5E7EB; }
                .email-footer { background-color: #1E2329; padding: 20px 24px; text-align: center; font-size: 11px; color: #8F9BA8; border-top: 1px solid #3A414A; }
              </style>
            </head>
            <body>
              <div class="email-container">
                <div class="email-header">
                  <h1 class="brand-title">Vault<span class="brand-accent">X</span></h1>
                  <div class="brand-subtitle">ATM Simulation &amp; Digital Banking</div>
                </div>
                <div class="email-body">
                  <h2 class="action-title">%s</h2>
                  <p class="action-desc">%s</p>
                  <div class="otp-box">
                    <div class="otp-label">Your Verification Code</div>
                    <div class="otp-code">%s</div>
                    <div class="expiry-pill">Valid for %d minutes</div>
                  </div>
                  <div class="security-notice">
                    <strong>Security Notice:</strong> VaultX will never call or message you asking for your password, PIN, or verification code. If you did not request this, please disregard this email.
                  </div>
                </div>
                <div class="email-footer">
                  &copy; 2026 VaultX ATM Simulation System
                </div>
              </div>
            </body>
            </html>
            """.formatted(escapeHtml(title), escapeHtml(description), escapeHtml(otp), expiryMinutes);
    }

    public static String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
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
