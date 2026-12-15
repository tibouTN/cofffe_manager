package com.coffemanager.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;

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
import com.coffemanager.menu.repository.MenuItemRepository;
import com.coffemanager.orders.domain.CoffeeOrder;
import com.coffemanager.orders.dto.CreateOrderRequest;
import com.coffemanager.orders.dto.OrderLineRequest;
import com.coffemanager.orders.repository.CoffeeOrderRepository;
import com.coffemanager.orders.service.StaffOrderService;
import com.coffemanager.support.PostgresTestConfig;

import jakarta.servlet.http.Cookie;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfig.class)
class OrderCalculationAndSecurityTests {

	private static final String PASSWORD = "correct-horse-battery-staple";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	CoffeeOrderRepository orderRepository;

	@Autowired
	MenuItemRepository menuItemRepository;

	@Autowired
	UserAccountRepository userAccountRepository;

	@Autowired
	AuthTokenRepository authTokenRepository;

	@Autowired
	PasswordEncoder passwordEncoder;

	@Autowired
	StaffOrderService staffOrderService;

	@BeforeEach
	void cleanDatabase() {
		orderRepository.deleteAll();
		menuItemRepository.deleteAll();
		authTokenRepository.deleteAll();
		userAccountRepository.deleteAll();
	}

	@Test
	void staffCreatesOrderWithServerCalculatedTotalsTaxStockDecrementAndPayFlow() throws Exception {
		saveUser("staff@example.com", Role.STAFF);
		UserAccount customer = saveUser("customer@example.com", Role.CUSTOMER);
		MenuItem espresso = menuItemRepository.save(new MenuItem(
				"Espresso", null, MenuCategory.COFFEE, new BigDecimal("2.500"), 10, true));
		MenuItem mintTea = menuItemRepository.save(new MenuItem(
				"Mint Tea", null, MenuCategory.TEA, new BigDecimal("3.250"), 5, true));

		MockHttpSession staffSession = login("staff@example.com");
		String csrf = fetchCsrfToken();

		// Send duplicate line items for Espresso (1 + 1 = 2) and Mint Tea (1).
		// Subtotal = 5.000 + 3.250 = 8.250; Tax (7% HALF_UP) = 0.578; Total = 8.828.
		mockMvc.perform(post("/api/v1/staff/orders")
						.session(staffSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "customerId": %d,
								  "items": [
								    {"menuItemId": %d, "quantity": 1},
								    {"menuItemId": %d, "quantity": 1},
								    {"menuItemId": %d, "quantity": 1}
								  ],
								  "notes": "No sugar"
								}
								""".formatted(customer.getId(), espresso.getId(), mintTea.getId(), espresso.getId())))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("PENDING"))
				.andExpect(jsonPath("$.paid").value(false))
				.andExpect(jsonPath("$.subtotalTnd").value(8.25))
				.andExpect(jsonPath("$.taxTnd").value(0.578))
				.andExpect(jsonPath("$.totalTnd").value(8.828))
				.andExpect(jsonPath("$.items.length()").value(2));

		CoffeeOrder savedOrder = orderRepository.findAll().getFirst();
		assertThat(savedOrder.getSubtotalTnd()).isEqualByComparingTo("8.250");
		assertThat(savedOrder.getTaxTnd()).isEqualByComparingTo("0.578");
		assertThat(savedOrder.getTotalTnd()).isEqualByComparingTo("8.828");

		assertThat(menuItemRepository.findById(espresso.getId()).orElseThrow().getStockQuantity()).isEqualTo(8);
		assertThat(menuItemRepository.findById(mintTea.getId()).orElseThrow().getStockQuantity()).isEqualTo(4);

		// Transition status and mark paid.
		mockMvc.perform(patch("/api/v1/staff/orders/" + savedOrder.getId() + "/status")
						.session(staffSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"status":"PREPARING"}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PREPARING"));

		mockMvc.perform(patch("/api/v1/staff/orders/" + savedOrder.getId() + "/pay")
						.session(staffSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.paid").value(true))
				.andExpect(jsonPath("$.paidAt").isNotEmpty());

		// Double-paying is rejected.
		mockMvc.perform(patch("/api/v1/staff/orders/" + savedOrder.getId() + "/pay")
						.session(staffSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error").value("order_already_paid"));
	}

	@Test
	void tamperedPriceIsRejectedAndInsufficientStockRollsBackEntireOrder() throws Exception {
		saveUser("staff@example.com", Role.STAFF);
		MenuItem espresso = menuItemRepository.save(new MenuItem(
				"Espresso", null, MenuCategory.COFFEE, new BigDecimal("2.500"), 5, true));
		MenuItem cake = menuItemRepository.save(new MenuItem(
				"Cake", null, MenuCategory.PASTRY, new BigDecimal("7.000"), 1, true));
		MenuItem hidden = menuItemRepository.save(new MenuItem(
				"Hidden", null, MenuCategory.OTHER, new BigDecimal("4.000"), 5, false));

		MockHttpSession staffSession = login("staff@example.com");
		String csrf = fetchCsrfToken();

		// Tampered client price field is rejected by Jackson unknown-property check.
		mockMvc.perform(post("/api/v1/staff/orders")
						.session(staffSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"items":[{"menuItemId":%d,"quantity":1,"priceTnd":0.001}]}
								""".formatted(espresso.getId())))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error").value("invalid_request"));

		// First item has enough stock, second does not -> entire transaction rolls back.
		mockMvc.perform(post("/api/v1/staff/orders")
						.session(staffSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "items": [
								    {"menuItemId": %d, "quantity": 2},
								    {"menuItemId": %d, "quantity": 3}
								  ]
								}
								""".formatted(espresso.getId(), cake.getId())))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error").value("insufficient_stock"));

		assertThat(menuItemRepository.findById(espresso.getId()).orElseThrow().getStockQuantity()).isEqualTo(5);
		assertThat(menuItemRepository.findById(cake.getId()).orElseThrow().getStockQuantity()).isEqualTo(1);
		assertThat(orderRepository.count()).isZero();

		// Unavailable item is rejected.
		mockMvc.perform(post("/api/v1/staff/orders")
						.session(staffSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"items":[{"menuItemId":%d,"quantity":1}]}
								""".formatted(hidden.getId())))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error").value("menu_item_unavailable"));
	}

	@Test
	void cancellingOrderRestoresStockAndBlocksInvalidTransitionsOrPayment() throws Exception {
		saveUser("staff@example.com", Role.STAFF);
		MenuItem espresso = menuItemRepository.save(new MenuItem(
				"Espresso", null, MenuCategory.COFFEE, new BigDecimal("2.500"), 10, true));

		MockHttpSession staffSession = login("staff@example.com");
		String csrf = fetchCsrfToken();

		mockMvc.perform(post("/api/v1/staff/orders")
						.session(staffSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"items":[{"menuItemId":%d,"quantity":3}]}
								""".formatted(espresso.getId())))
				.andExpect(status().isCreated());

		Long orderId = orderRepository.findAll().getFirst().getId();
		assertThat(menuItemRepository.findById(espresso.getId()).orElseThrow().getStockQuantity()).isEqualTo(7);

		// Cancel order -> stock restored to 10.
		mockMvc.perform(patch("/api/v1/staff/orders/" + orderId + "/status")
						.session(staffSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"status":"CANCELLED"}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELLED"));

		assertThat(menuItemRepository.findById(espresso.getId()).orElseThrow().getStockQuantity()).isEqualTo(10);

		// Cannot pay or advance a cancelled order.
		mockMvc.perform(patch("/api/v1/staff/orders/" + orderId + "/pay")
						.session(staffSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error").value("cannot_pay_cancelled_order"));

		mockMvc.perform(patch("/api/v1/staff/orders/" + orderId + "/status")
						.session(staffSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"status":"READY"}
								"""))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error").value("invalid_status_transition"));
	}

	@Test
	void customerSeesOnlyOwnOrdersAndCannotReadAnotherCustomersOrderOrCallStaffApi() throws Exception {
		UserAccount staff = saveUser("staff@example.com", Role.STAFF);
		UserAccount customerA = saveUser("customera@example.com", Role.CUSTOMER);
		saveUser("customerb@example.com", Role.CUSTOMER);
		MenuItem espresso = menuItemRepository.save(new MenuItem(
				"Espresso", null, MenuCategory.COFFEE, new BigDecimal("2.500"), 20, true));

		MockHttpSession staffSession = login("staff@example.com");
		MockHttpSession sessionA = login("customera@example.com");
		MockHttpSession sessionB = login("customerb@example.com");
		String csrf = fetchCsrfToken();

		// Staff creates one order for customerA and one walk-in guest order (no customerId).
		mockMvc.perform(post("/api/v1/staff/orders")
						.session(staffSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"customerId":%d,"items":[{"menuItemId":%d,"quantity":1}]}
								""".formatted(customerA.getId(), espresso.getId())))
				.andExpect(status().isCreated());

		mockMvc.perform(post("/api/v1/staff/orders")
						.session(staffSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"items":[{"menuItemId":%d,"quantity":1}]}
								""".formatted(espresso.getId())))
				.andExpect(status().isCreated());

		Long orderAId = orderRepository.findAll().stream()
				.filter(o -> o.getCustomer() != null && o.getCustomer().getId().equals(customerA.getId()))
				.findFirst().orElseThrow().getId();
		Long guestOrderId = orderRepository.findAll().stream()
				.filter(o -> o.getCustomer() == null)
				.findFirst().orElseThrow().getId();

		// Customer A sees only their own order.
		mockMvc.perform(get("/api/v1/orders/my").session(sessionA))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.items[0].id").value(orderAId));

		mockMvc.perform(get("/api/v1/orders/" + orderAId).session(sessionA))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(orderAId));

		// IDOR: Customer B cannot read Customer A's order or the guest order.
		mockMvc.perform(get("/api/v1/orders/" + orderAId).session(sessionB))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error").value("order_not_found"));

		mockMvc.perform(get("/api/v1/orders/" + guestOrderId).session(sessionB))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error").value("order_not_found"));

		// Customer cannot access /api/v1/staff/orders; anonymous gets 401.
		mockMvc.perform(get("/api/v1/staff/orders").session(sessionA))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/v1/staff/orders"))
				.andExpect(status().isUnauthorized());

		// Staff cannot call customer-only /api/v1/orders/my.
		mockMvc.perform(get("/api/v1/orders/my").session(staffSession))
				.andExpect(status().isForbidden());
		assertThat(staff.getId()).isNotNull();
	}

	@Test
	@WithMockUser(roles = "CUSTOMER")
	void customerCannotCallStaffOrderServiceDirectly() {
		assertThatThrownBy(() -> staffOrderService.createOrder(
				1L, new CreateOrderRequest(null, List.of(new OrderLineRequest(1L, 1)), null)))
				.isInstanceOf(AccessDeniedException.class);
	}

	private UserAccount saveUser(String email, Role role) {
		return userAccountRepository.save(new UserAccount(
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
