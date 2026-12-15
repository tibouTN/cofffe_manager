package com.coffemanager.auth;

public interface AuthEmailSender {

	void sendVerificationEmail(String recipientEmail, String rawToken);

	void sendPasswordResetEmail(String recipientEmail, String rawToken);
}
