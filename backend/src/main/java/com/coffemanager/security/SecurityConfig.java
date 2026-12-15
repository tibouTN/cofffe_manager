package com.coffemanager.security;

import java.io.IOException;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.coffemanager.auth.filter.SessionValidationFilter;
import com.coffemanager.auth.repository.UserAccountRepository;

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
	SecurityFilterChain securityFilterChain(
			HttpSecurity http,
			UserAccountRepository userAccountRepository) throws Exception {
		CookieCsrfTokenRepository csrfRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
		csrfRepository.setCookieCustomizer(cookie -> cookie.sameSite("Strict"));

		http
			// Deny by default: every route needs a logged-in user unless listed here.
			.authorizeHttpRequests(auth -> auth
				// Error pages are only reached after the original request was already authorized.
				.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
				.requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
				.requestMatchers(HttpMethod.GET, "/api/v1/auth/csrf", "/api/v1/menu", "/api/v1/menu/*").permitAll()
				.requestMatchers(HttpMethod.POST,
						"/api/v1/auth/login",
						"/api/v1/auth/register",
						"/api/v1/auth/verify-email",
						"/api/v1/auth/resend-verification",
						"/api/v1/auth/forgot-password",
						"/api/v1/auth/reset-password").permitAll()
				.requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
				.requestMatchers("/api/v1/staff/**").hasAnyRole("STAFF", "ADMIN")
				.anyRequest().authenticated())

			.addFilterAfter(
					new SessionValidationFilter(userAccountRepository),
					SecurityContextHolderFilter.class)

			// We expose our own JSON login endpoint under /api/v1/auth/login. Turn off the built-in ones.
			.formLogin(AbstractHttpConfigurer::disable)
			.httpBasic(AbstractHttpConfigurer::disable)
			.logout(AbstractHttpConfigurer::disable)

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

	@Bean
	PasswordEncoder passwordEncoder() {
		return Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
	}

	@Bean
	AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
		return configuration.getAuthenticationManager();
	}

	@Bean
	SecurityContextRepository securityContextRepository() {
		return new HttpSessionSecurityContextRepository();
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
