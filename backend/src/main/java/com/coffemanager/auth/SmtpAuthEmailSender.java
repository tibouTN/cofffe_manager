package com.coffemanager.auth;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class SmtpAuthEmailSender implements AuthEmailSender {

	private final ObjectProvider<JavaMailSender> mailSenderProvider;
	private final String fromAddress;
	private final String frontendUrl;

	public SmtpAuthEmailSender(
			ObjectProvider<JavaMailSender> mailSenderProvider,
			@Value("${app.mail.from:no-reply@coffeeshop.local}") String fromAddress,
			@Value("${app.frontend-url:http://localhost:4200}") String frontendUrl) {
		this.mailSenderProvider = mailSenderProvider;
		this.fromAddress = fromAddress;
		this.frontendUrl = frontendUrl.replaceAll("/+$", "");
	}

	@Override
	public void sendVerificationEmail(String recipientEmail, String rawToken) {
		String encodedToken = URLEncoder.encode(rawToken, StandardCharsets.UTF_8);
		String verifyLink = frontendUrl + "/verify-email?token=" + encodedToken;
		String body = """
				Welcome to Coffee Manager!

				Verify your email address by opening this link (valid for 24 hours):
				%s

				If you are testing with Postman, use this token:
				%s
				""".formatted(verifyLink, rawToken);
		send(recipientEmail, "Verify your Coffee Manager email", body);
	}

	@Override
	public void sendPasswordResetEmail(String recipientEmail, String rawToken) {
		String encodedToken = URLEncoder.encode(rawToken, StandardCharsets.UTF_8);
		String resetLink = frontendUrl + "/reset-password?token=" + encodedToken;
		String body = """
				We received a request to reset your Coffee Manager password.

				Reset your password by opening this link (valid for 30 minutes):
				%s

				If you are testing with Postman, use this token:
				%s

				If you did not request this, you can safely ignore this email.
				""".formatted(resetLink, rawToken);
		send(recipientEmail, "Reset your Coffee Manager password", body);
	}

	private void send(String recipientEmail, String subject, String body) {
		JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
		if (mailSender == null) {
			throw new IllegalStateException("SMTP mail sender is not configured (set spring.mail.host)");
		}
		SimpleMailMessage message = new SimpleMailMessage();
		message.setFrom(fromAddress);
		message.setTo(recipientEmail);
		message.setSubject(subject);
		message.setText(body);
		mailSender.send(message);
	}
}
