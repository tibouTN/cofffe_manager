package com.coffemanager.security;

import java.io.IOException;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

	/** This API only returns JSON, so the browser should never run or embed anything from it. */
	static final String API_CONTENT_SECURITY_POLICY =
			"default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'";

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
		CookieCsrfTokenRepository csrfRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
		csrfRepository.setCookieCustomizer(cookie -> cookie.sameSite("Strict"));

		http
			// Deny by default: every route needs a logged-in user unless listed here.
			.authorizeHttpRequests(auth -> auth
				// Error pages are only reached after the original request was already authorized.
				.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
				.requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
				.anyRequest().authenticated())

			// We will add our own JSON login endpoint in step 2b. Turn off the built-in ones.
			.formLogin(AbstractHttpConfigurer::disable)
			.httpBasic(AbstractHttpConfigurer::disable)

			// CSRF on, in "single-page app" mode: the token is stored in a cookie that Angular
			// can read and echo back in the X-XSRF-TOKEN header. spa() also makes Spring create the
			// token on every request, so the cookie is always there when Angular needs it.
			.csrf(csrf -> csrf
				.spa()
				.csrfTokenRepository(csrfRepository))

			.cors(Customizer.withDefaults())

			.headers(headers -> headers
				.contentSecurityPolicy(csp -> csp.policyDirectives(API_CONTENT_SECURITY_POLICY))
				.httpStrictTransportSecurity(hsts -> hsts
					.includeSubDomains(true)
					.maxAgeInSeconds(31_536_000))
				.referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.NO_REFERRER))
				.frameOptions(frame -> frame.deny()))

			.exceptionHandling(errors -> errors
				.authenticationEntryPoint(this::writeUnauthorized)
				.accessDeniedHandler((request, response, ex) ->
					writeJsonError(response, HttpStatus.FORBIDDEN, "forbidden")));

		return http.build();
	}

	/**
	 * Without any UserDetailsService, Spring Boot invents a user called "user" with a random
	 * password and prints it in the log. We refuse that: until step 2b there are no accounts.
	 */
	@Bean
	UserDetailsService noUsersYet() {
		return username -> {
			throw new UsernameNotFoundException("User accounts are not implemented yet");
		};
	}

	@Bean
	CorsConfigurationSource corsConfigurationSource(
			@Value("${app.cors.allowed-origins:}") String allowedOrigins) {
		List<String> origins = Arrays.stream(allowedOrigins.split(","))
				.map(String::trim)
				.filter(origin -> !origin.isEmpty())
				.toList();
		if (origins.contains("*")) {
			throw new IllegalStateException(
					"app.cors.allowed-origins must list exact origins. '*' is not allowed because cookies are used.");
		}

		CorsConfiguration config = new CorsConfiguration();
		config.setAllowedOrigins(origins); // empty list means no other website may call the API
		config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
		config.setAllowedHeaders(List.of("Content-Type", "Accept", "X-XSRF-TOKEN"));
		config.setAllowCredentials(true);
		config.setMaxAge(Duration.ofHours(1));

		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/api/**", config);
		return source;
	}

	private void writeUnauthorized(HttpServletRequest request, HttpServletResponse response,
			AuthenticationException ex) throws IOException {
		writeJsonError(response, HttpStatus.UNAUTHORIZED, "unauthorized");
	}

	private static void writeJsonError(HttpServletResponse response, HttpStatus status, String code)
			throws IOException {
		response.setStatus(status.value());
		response.setCharacterEncoding("UTF-8");
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		response.getWriter().write("{\"error\":\"" + code + "\"}");
	}
}
