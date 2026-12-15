package com.coffemanager.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import com.coffemanager.auth.mail.SmtpAuthEmailSender;

class SmtpAuthEmailSenderTests {

	@Test
	@SuppressWarnings("unchecked")
	void buildsVerificationAndResetEmailsWithEncodedLinksOnly() {
		JavaMailSender mailSender = mock(JavaMailSender.class);
		ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
		when(provider.getIfAvailable()).thenReturn(mailSender);

		SmtpAuthEmailSender sender = new SmtpAuthEmailSender(
				provider,
				"no-reply@coffeeshop.local",
				"http://localhost:4200/");

		sender.sendVerificationEmail("alice@example.com", "verify-token+1");
		sender.sendPasswordResetEmail("alice@example.com", "reset-token+2");

		ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
		verify(mailSender, org.mockito.Mockito.times(2)).send(captor.capture());

		SimpleMailMessage verifyMsg = captor.getAllValues().get(0);
		assertThat(verifyMsg.getFrom()).isEqualTo("no-reply@coffeeshop.local");
		assertThat(verifyMsg.getTo()).containsExactly("alice@example.com");
		assertThat(verifyMsg.getText()).contains("http://localhost:4200/verify-email?token=verify-token%2B1");
		assertThat(verifyMsg.getText()).doesNotContain("verify-token+1");
		assertThat(verifyMsg.getText()).doesNotContain("Postman");

		SimpleMailMessage resetMsg = captor.getAllValues().get(1);
		assertThat(resetMsg.getText()).contains("http://localhost:4200/reset-password?token=reset-token%2B2");
		assertThat(resetMsg.getText()).doesNotContain("reset-token+2");
		assertThat(resetMsg.getText()).doesNotContain("Postman");
	}

	@Test
	@SuppressWarnings("unchecked")
	void failsClosedWhenSmtpIsNotConfigured() {
		ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
		when(provider.getIfAvailable()).thenReturn(null);

		SmtpAuthEmailSender sender = new SmtpAuthEmailSender(
				provider,
				"no-reply@coffeeshop.local",
				"http://localhost:4200");

		assertThatThrownBy(() -> sender.sendVerificationEmail("alice@example.com", "tok"))
				.isInstanceOf(IllegalStateException.class);
	}
}
