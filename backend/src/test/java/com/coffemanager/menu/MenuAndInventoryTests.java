package com.coffemanager.menu;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.coffemanager.auth.domain.Role;
import com.coffemanager.auth.domain.UserAccount;
import com.coffemanager.auth.repository.AuthTokenRepository;
import com.coffemanager.auth.repository.UserAccountRepository;
import com.coffemanager.menu.domain.MenuCategory;
import com.coffemanager.menu.domain.MenuItem;
import com.coffemanager.menu.dto.UpsertMenuItemRequest;
import com.coffemanager.menu.repository.MenuItemRepository;
import com.coffemanager.menu.service.AdminMenuService;
import com.coffemanager.support.PostgresTestConfig;

import jakarta.servlet.http.Cookie;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfig.class)
class MenuAndInventoryTests {

	private static final String PASSWORD = "correct-horse-battery-staple";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	MenuItemRepository menuItemRepository;

	@Autowired
	UserAccountRepository userAccountRepository;

	@Autowired
	AuthTokenRepository authTokenRepository;

	@Autowired
	PasswordEncoder passwordEncoder;

	@Autowired
	AdminMenuService adminMenuService;

	@BeforeEach
	void cleanDatabase() {
		menuItemRepository.deleteAll();
		authTokenRepository.deleteAll();
		userAccountRepository.deleteAll();
	}

	@Test
	void publicCanReadOnlyAvailableMenuItemsAndFilterByCategory() throws Exception {
		MenuItem espresso = menuItemRepository.save(new MenuItem(
				"Espresso", "Single shot", MenuCategory.COFFEE, new BigDecimal("2.500"), 20, true));
		menuItemRepository.save(new MenuItem(
				"Iced Latte", "Chilled", MenuCategory.COLD_DRINK, new BigDecimal("5.750"), 0, true));
		MenuItem secretDraft = menuItemRepository.save(new MenuItem(
				"Secret Cake", "Hidden", MenuCategory.PASTRY, new BigDecimal("9.000"), 5, false));

		// Anonymous GET lists only available items and hides exact stockQuantity.
		mockMvc.perform(get("/api/v1/menu"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(2))
				.andExpect(jsonPath("$.items[0].name").value("Espresso"))
				.andExpect(jsonPath("$.items[0].priceTnd").value(2.5))
				.andExpect(jsonPath("$.items[0].inStock").value(true))
				.andExpect(jsonPath("$.items[0].stockQuantity").doesNotExist())
				.andExpect(jsonPath("$.items[1].name").value("Iced Latte"))
				.andExpect(jsonPath("$.items[1].inStock").value(false));

		// Filter by category.
		mockMvc.perform(get("/api/v1/menu?category=COFFEE"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.items[0].name").value("Espresso"));

		// Get single available item works; unavailable item returns 404.
		mockMvc.perform(get("/api/v1/menu/" + espresso.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Espresso"));

		mockMvc.perform(get("/api/v1/menu/" + secretDraft.getId()))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error").value("menu_item_not_found"));

		// Invalid category and oversized page are rejected.
		mockMvc.perform(get("/api/v1/menu?category=INVALID"))
				.andExpect(status().isBadRequest());
		mockMvc.perform(get("/api/v1/menu?size=51"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void anonymousCustomerAndStaffAreBlockedFromAdminMenuEndpoints() throws Exception {
		MenuItem espresso = menuItemRepository.save(new MenuItem(
				"Espresso", null, MenuCategory.COFFEE, new BigDecimal("2.500"), 10, true));
		saveUser("customer@example.com", Role.CUSTOMER);
		saveUser("staff@example.com", Role.STAFF);

		String csrf = fetchCsrfToken();

		// Anonymous -> 401
		mockMvc.perform(get("/api/v1/admin/menu"))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(post("/api/v1/admin/menu")
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"Tea","category":"TEA","priceTnd":2.000,"stockQuantity":5,"available":true}
								"""))
				.andExpect(status().isUnauthorized());

		// CUSTOMER and STAFF -> 403
		for (MockHttpSession session : new MockHttpSession[] {
				login("customer@example.com"), login("staff@example.com")}) {
			mockMvc.perform(get("/api/v1/admin/menu").session(session))
					.andExpect(status().isForbidden());

			mockMvc.perform(post("/api/v1/admin/menu")
							.session(session)
							.cookie(new Cookie("XSRF-TOKEN", csrf))
							.header("X-XSRF-TOKEN", csrf)
							.contentType(MediaType.APPLICATION_JSON)
							.content("""
									{"name":"Tea","category":"TEA","priceTnd":2.000,"stockQuantity":5,"available":true}
									"""))
					.andExpect(status().isForbidden());

			mockMvc.perform(put("/api/v1/admin/menu/" + espresso.getId())
							.session(session)
							.cookie(new Cookie("XSRF-TOKEN", csrf))
							.header("X-XSRF-TOKEN", csrf)
							.contentType(MediaType.APPLICATION_JSON)
							.content("""
									{"name":"Espresso","category":"COFFEE","priceTnd":9.999,"stockQuantity":0,"available":false}
									"""))
					.andExpect(status().isForbidden());

			mockMvc.perform(patch("/api/v1/admin/menu/" + espresso.getId() + "/stock")
							.session(session)
							.cookie(new Cookie("XSRF-TOKEN", csrf))
							.header("X-XSRF-TOKEN", csrf)
							.contentType(MediaType.APPLICATION_JSON)
							.content("""
									{"stockQuantity":99}
									"""))
					.andExpect(status().isForbidden());

			mockMvc.perform(delete("/api/v1/admin/menu/" + espresso.getId())
							.session(session)
							.cookie(new Cookie("XSRF-TOKEN", csrf))
							.header("X-XSRF-TOKEN", csrf))
					.andExpect(status().isForbidden());
		}
	}

	@Test
	void adminCanCreateUpdateAdjustStockAndDisableMenuItemsWithStrictValidation() throws Exception {
		saveUser("admin@example.com", Role.ADMIN);
		MockHttpSession adminSession = login("admin@example.com");
		String csrf = fetchCsrfToken();

		// Create item with TND millimes (3 decimal places).
		MvcResult createdResult = mockMvc.perform(post("/api/v1/admin/menu")
						.session(adminSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "name":"  Mint Tea  ",
								  "description":"Fresh Tunisian mint",
								  "category":"TEA",
								  "priceTnd":3.250,
								  "stockQuantity":15,
								  "available":true
								}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.name").value("Mint Tea"))
				.andExpect(jsonPath("$.stockQuantity").value(15))
				.andExpect(jsonPath("$.available").value(true))
				.andReturn();

		MenuItem saved = menuItemRepository.findByNormalizedName("mint tea").orElseThrow();
		assertThat(saved.getPriceTnd()).isEqualByComparingTo("3.250");
		assertThat(createdResult.getResponse().getContentAsString()).contains("Mint Tea");

		// Duplicate name (case-insensitive) -> 409 Conflict.
		mockMvc.perform(post("/api/v1/admin/menu")
						.session(adminSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"mint tea","category":"TEA","priceTnd":3.250,"stockQuantity":10,"available":true}
								"""))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error").value("menu_item_already_exists"));

		// Invalid price (<= 0 or > 3 decimals), negative stock, and unknown JSON fields -> 400.
		mockMvc.perform(post("/api/v1/admin/menu")
						.session(adminSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"Bad Price","category":"TEA","priceTnd":1.2345,"stockQuantity":10,"available":true}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error").value("validation_failed"));

		mockMvc.perform(post("/api/v1/admin/menu")
						.session(adminSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"Bad Stock","category":"TEA","priceTnd":1.500,"stockQuantity":-1,"available":true}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error").value("validation_failed"));

		// Update item.
		mockMvc.perform(put("/api/v1/admin/menu/" + saved.getId())
						.session(adminSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "name":"Pine Nut Mint Tea",
								  "description":"With roasted pine nuts",
								  "category":"TEA",
								  "priceTnd":4.500,
								  "stockQuantity":12,
								  "available":true
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Pine Nut Mint Tea"))
				.andExpect(jsonPath("$.stockQuantity").value(12));

		// Adjust stock via PATCH /stock.
		mockMvc.perform(patch("/api/v1/admin/menu/" + saved.getId() + "/stock")
						.session(adminSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"stockQuantity":0}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.stockQuantity").value(0));

		// Public menu shows item as out of stock (inStock=false).
		mockMvc.perform(get("/api/v1/menu/" + saved.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.inStock").value(false));

		// Soft-disable via DELETE -> hidden from public, still visible to admin.
		mockMvc.perform(delete("/api/v1/admin/menu/" + saved.getId())
						.session(adminSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/api/v1/menu/" + saved.getId()))
				.andExpect(status().isNotFound());

		mockMvc.perform(get("/api/v1/admin/menu/" + saved.getId()).session(adminSession))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.available").value(false));
	}

	@Test
	@WithMockUser(roles = "STAFF")
	void nonAdminCannotCallAdminMenuServiceDirectly() {
		assertThatThrownBy(() -> adminMenuService.create(new UpsertMenuItemRequest(
				"Direct Bypass", null, MenuCategory.COFFEE, new BigDecimal("2.000"), 5, true)))
				.isInstanceOf(AccessDeniedException.class);
	}

	private void saveUser(String email, Role role) {
		userAccountRepository.save(new UserAccount(
				email,
				passwordEncoder.encode(PASSWORD),
				role,
				"Test User",
				null,
				true));
	}

	private MockHttpSession login(String email) throws Exception {
		String csrf = fetchCsrfToken();
		MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"%s","password":"%s"}
								""".formatted(email, PASSWORD)))
				.andExpect(status().isOk())
				.andReturn();
		MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
		assertThat(session).isNotNull();
		return session;
	}

	private String fetchCsrfToken() throws Exception {
		Cookie cookie = mockMvc.perform(get("/api/v1/auth/csrf"))
				.andExpect(status().isNoContent())
				.andReturn()
				.getResponse()
				.getCookie("XSRF-TOKEN");
		assertThat(cookie).isNotNull();
		return cookie.getValue();
	}
}
