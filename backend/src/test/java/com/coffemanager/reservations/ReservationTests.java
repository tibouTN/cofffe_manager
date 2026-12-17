package com.coffemanager.reservations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.coffemanager.auth.domain.Role;
import com.coffemanager.auth.domain.UserAccount;
import com.coffemanager.auth.repository.AuthTokenRepository;
import com.coffemanager.auth.repository.UserAccountRepository;
import com.coffemanager.reservations.domain.Reservation;
import com.coffemanager.reservations.domain.Table;
import com.coffemanager.reservations.repository.ReservationRepository;
import com.coffemanager.reservations.repository.ReservationTableRepository;
import com.coffemanager.reservations.repository.TableRepository;
import com.coffemanager.support.PostgresTestConfig;

import jakarta.servlet.http.Cookie;

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfig.class)
class ReservationTests {

	private static final String PASSWORD = "correct-horse-battery-staple";
	private static final ZoneId SHOP_ZONE = ZoneId.of("Africa/Tunis");

	@Autowired
	MockMvc mockMvc;

	@Autowired
	ReservationRepository reservationRepository;

	@Autowired
	ReservationTableRepository reservationTableRepository;

	@Autowired
	TableRepository tableRepository;

	@Autowired
	UserAccountRepository userAccountRepository;

	@Autowired
	AuthTokenRepository authTokenRepository;

	@Autowired
	PasswordEncoder passwordEncoder;

	@BeforeEach
	void cleanDatabase() {
		reservationTableRepository.deleteAll();
		reservationRepository.deleteAll();
		tableRepository.deleteAll();
		authTokenRepository.deleteAll();
		userAccountRepository.deleteAll();
	}

	@Test
	void customerCreatesSmallReservationAndCannotReadAnotherCustomersReservation() throws Exception {
		saveUser("customer-a@example.com", Role.CUSTOMER);
		saveUser("customer-b@example.com", Role.CUSTOMER);
		Table table = tableRepository.save(new Table(4));

		MockHttpSession sessionA = login("customer-a@example.com");
		MockHttpSession sessionB = login("customer-b@example.com");
		String csrf = fetchCsrfToken();
		LocalDate date = nextOpenDate();

		MvcResult result = mockMvc.perform(post("/api/v1/reservations")
						.session(sessionA)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"partySize":4,"reservationDate":"%s","startTime":"10:00","notes":"Window"}
								""".formatted(date)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("PENDING"))
				.andExpect(jsonPath("$.tables.length()").value(1))
				.andExpect(jsonPath("$.tables[0].tableId").value(table.getId()))
				.andReturn();

		long reservationId = result.getResponse().getContentAsString().contains("\"id\":")
				? reservationRepository.findAll().getFirst().getId()
				: -1;

		mockMvc.perform(get("/api/v1/reservations/" + reservationId).session(sessionA))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/v1/reservations/" + reservationId).session(sessionB))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error").value("reservation_not_found"));
	}

	@Test
	void largePartyWaitsForStaffAssignmentAndConfirmation() throws Exception {
		saveUser("customer@example.com", Role.CUSTOMER);
		saveUser("staff@example.com", Role.STAFF);
		Table table4 = tableRepository.save(new Table(4));
		Table table6 = tableRepository.save(new Table(6));

		MockHttpSession customerSession = login("customer@example.com");
		MockHttpSession staffSession = login("staff@example.com");
		String csrf = fetchCsrfToken();
		LocalDate date = nextOpenDate();

		MvcResult created = mockMvc.perform(post("/api/v1/reservations")
						.session(customerSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"partySize":9,"reservationDate":"%s","startTime":"11:00"}
								""".formatted(date)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("PENDING"))
				.andExpect(jsonPath("$.tables.length()").value(0))
				.andReturn();

		Long reservationId = reservationRepository.findAll().getFirst().getId();
		mockMvc.perform(put("/api/v1/staff/reservations/" + reservationId + "/tables")
						.session(staffSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"tableIds":[%d,%d]}
								""".formatted(table4.getId(), table6.getId())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.tables.length()").value(2));

		mockMvc.perform(patch("/api/v1/staff/reservations/" + reservationId + "/confirm")
						.session(staffSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CONFIRMED"));

		assertThat(created.getResponse().getContentAsString()).contains("\"partySize\":9");
	}

	@Test
	void adminCanAddEditAndSoftRemoveTables() throws Exception {
		saveUser("admin@example.com", Role.ADMIN);
		MockHttpSession adminSession = login("admin@example.com");
		String csrf = fetchCsrfToken();

		MvcResult created = mockMvc.perform(post("/api/v1/admin/tables")
						.session(adminSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"seats":4}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.seats").value(4))
				.andReturn();

		Long tableId = tableRepository.findAll().getFirst().getId();
		mockMvc.perform(patch("/api/v1/admin/tables/" + tableId + "/seats")
						.session(adminSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"seats":8}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.seats").value(8));

		mockMvc.perform(delete("/api/v1/admin/tables/" + tableId)
						.session(adminSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf))
				.andExpect(status().isNoContent());

		assertThat(tableRepository.findByIdAndActiveTrue(tableId)).isEmpty();
		assertThat(tableRepository.findById(tableId).orElseThrow().isActive()).isFalse();
		assertThat(created.getResponse().getContentAsString()).contains("\"active\":true");
	}

	@Test
	void changingSeatsAutomaticallyReassignsAffectedReservation() throws Exception {
		saveUser("customer@example.com", Role.CUSTOMER);
		saveUser("admin@example.com", Role.ADMIN);
		Table table8 = tableRepository.save(new Table(8));
		MockHttpSession customerSession = login("customer@example.com");
		MockHttpSession adminSession = login("admin@example.com");
		String csrf = fetchCsrfToken();
		LocalDate date = nextOpenDate();

		mockMvc.perform(post("/api/v1/reservations")
						.session(customerSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"partySize":6,"reservationDate":"%s","startTime":"12:00"}
								""".formatted(date)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.tables[0].tableId").value(table8.getId()));

		Table table6 = tableRepository.save(new Table(6));
		mockMvc.perform(patch("/api/v1/admin/tables/" + table8.getId() + "/seats")
						.session(adminSession)
						.cookie(new Cookie("XSRF-TOKEN", csrf))
						.header("X-XSRF-TOKEN", csrf)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"seats":1}
								"""))
				.andExpect(status().isOk());

		Long reservationId = reservationRepository.findAll().getFirst().getId();
		Reservation reservation = reservationRepository.findWithDetailsById(reservationId)
				.orElseThrow();
		assertThat(reservation.getTables()).hasSize(1);
		assertThat(reservation.getTables().getFirst().getTable().getId()).isEqualTo(table6.getId());
	}

	@Test
	void databaseExclusionConstraintRejectsConcurrentOverlappingTableAssignment() {
		UserAccount customer = saveUser("customer@example.com", Role.CUSTOMER);
		Table table = tableRepository.save(new Table(4));
		LocalDate date = nextOpenDate();

		Reservation first = new Reservation(
				customer, customer, 4, date, LocalTime.of(10, 0), null);
		first.addTable(table);
		reservationRepository.saveAndFlush(first);

		Reservation second = new Reservation(
				customer, customer, 4, date, LocalTime.of(10, 30), null);
		second.addTable(table);

		assertThatThrownBy(() -> reservationRepository.saveAndFlush(second))
				.isInstanceOf(DataIntegrityViolationException.class);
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

	private static LocalDate nextOpenDate() {
		LocalDate date = LocalDate.now(SHOP_ZONE).plusDays(1);
		while (date.getDayOfWeek() == DayOfWeek.MONDAY) {
			date = date.plusDays(1);
		}
		return date;
	}
}
