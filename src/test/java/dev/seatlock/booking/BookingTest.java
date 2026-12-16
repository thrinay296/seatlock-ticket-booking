package dev.seatlock.booking;

import static dev.seatlock.booking.Checkout.Outcome.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest(
    properties = {
      "DEMO=true",
      "spring.flyway.placeholders.demo=true",
      "ADMIN_EMAIL=",
      "HOLD_SECONDS=300"
    })
@AutoConfigureMockMvc
class BookingTest {
  @DynamicPropertySource
  static void database(DynamicPropertyRegistry config) {
    config.add("JWT_SECRET", () -> UUID.randomUUID().toString() + UUID.randomUUID());
    String url = System.getenv("TEST_DB_URL");
    if (url == null) {
      var db = new PostgreSQLContainer<>("postgres:17-alpine");
      db.start();
      config.add("spring.datasource.url", db::getJdbcUrl);
      config.add("spring.datasource.username", db::getUsername);
      config.add("spring.datasource.password", db::getPassword);
    } else {
      if (!url.endsWith("/seatlock_test"))
        throw new IllegalArgumentException("Use a dedicated seatlock_test database");
      config.add("spring.datasource.url", () -> url);
    }
  }

  @Autowired Reservations reservations;
  @Autowired Checkout checkout;
  @Autowired JdbcTemplate db;
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper mapper;
  long user;

  @Test
  void cinemaQueries() throws Exception {
    dev.seatlock.catalog.StatisticsTest.verify(db);
    int city = db.queryForObject("select id from cities where name='Hyderabad'", Integer.class);
    mvc.perform(get("/api/catalog/movies").param("city", "" + city).param("language", "Telugu"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].languages").value("Telugu"));
    mvc.perform(get("/api/catalog/venues").param("city", "" + city))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].source").exists());
    mvc.perform(get("/api/catalog/movies").param("city", "-1")).andExpect(jsonPath("$").isEmpty());
  }

  @BeforeEach
  void prepare() {
    db.update(
        "update shows set starts=now()+interval '100 days'+id*interval '1 day' where id in (1,2)");
    db.execute("truncate payments,booking_items,bookings,inventory,reservations");
    db.update(
        "insert into inventory(show_id,seat_id,screen_id) select s.id,t.id,s.screen_id from shows s"
            + " join seats t using(screen_id) where s.screen_id=1");
    user =
        db.queryForObject(
            "insert into accounts(email,hash,role) values(?,'unused','CUSTOMER') returning id",
            Long.class,
            UUID.randomUUID().toString());
  }

  UUID hold(Long... ids) {
    return reservations.reserve(user, new Reservations.Request(1, List.of(ids))).id();
  }

  int count(String table) {
    return db.queryForObject("select count(*) from " + table, Integer.class);
  }

  @Test
  void authenticationAndAdminBoundary() throws Exception {
    String json =
        mapper.writeValueAsString(
            Map.of(
                "email",
                UUID.randomUUID() + "@example.org",
                "password",
                UUID.randomUUID().toString()));
    for (String path : List.of("register", "login")) {
      var result =
          mvc.perform(post("/api/auth/" + path).contentType("application/json").content(json))
              .andExpect(status().isOk())
              .andReturn();
      String token =
          mapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
      mvc.perform(get("/api/admin/resources").header("Authorization", "Bearer " + token))
          .andExpect(status().isForbidden());
      mvc.perform(get("/api/history").header("Authorization", "Bearer " + token))
          .andExpect(status().isOk());
    }
  }

  @Test
  void tenBuyersSparse() throws Exception {
    db.update("delete from inventory where show_id=1");
    assertEquals(1, contend(true, 10));
  }

  int contend(boolean same) throws Exception {
    return contend(same, 12);
  }

  int contend(boolean same, int buyers) throws Exception {
    try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
      var gate = new CyclicBarrier(buyers);
      var tasks = new ArrayList<Future<Integer>>();
      for (long i = 1; i <= buyers; i++) {
        long buyer =
            db.queryForObject(
                "insert into accounts(email,hash,role) values(?,'unused','CUSTOMER') returning id",
                Long.class,
                UUID.randomUUID().toString());
        long seat = same ? 1 : i;
        tasks.add(
            pool.submit(
                () -> {
                  gate.await(10, TimeUnit.SECONDS);
                  try {
                    reservations.reserve(buyer, new Reservations.Request(1, List.of(seat)));
                    return 1;
                  } catch (ResponseStatusException e) {
                    assertEquals(409, e.getStatusCode().value());
                    return 0;
                  }
                }));
      }
      int wins = 0;
      for (var f : tasks) wins += f.get(15, TimeUnit.SECONDS);
      assertEquals(wins, count("reservations"));
      return wins;
    }
  }

  @Test
  void singleWinner() throws Exception {
    assertEquals(1, contend(true));
  }

  @Test
  void independentSeats() throws Exception {
    assertEquals(12, contend(false));
  }

  @Test
  void atomicRollback() {
    hold(2L);
    assertThrows(ResponseStatusException.class, () -> hold(2L, 1L));
    assertEquals(1, count("reservations"));
    hold(1L);
  }

  @Test
  void cancelAndReuse() {
    var id = hold(1L, 2L);
    reservations.cancel(id, user, false);
    hold(2L, 1L);
  }

  @Test
  void anotherShow() {
    hold(1L);
    reservations.reserve(user, new Reservations.Request(2, List.of(1L)));
  }

  @Test
  void owner() {
    var id = hold(1L);
    assertThrows(
        EmptyResultDataAccessException.class,
        () -> checkout.settle(user + 1, id, UUID.randomUUID(), SUCCESS));
    assertThrows(
        EmptyResultDataAccessException.class, () -> reservations.cancel(id, user + 1, false));
  }

  @Test
  void retriesAndRefund() {
    var id = hold(1L, 2L);
    var key = UUID.randomUUID();
    for (var outcome : List.of(FAILURE, TIMEOUT)) {
      assertEquals(outcome, checkout.settle(user, id, UUID.randomUUID(), outcome).outcome());
      assertEquals(0, count("bookings"));
    }
    var receipt = checkout.settle(user, id, key, SUCCESS);
    assertEquals(receipt, checkout.settle(user, id, key, SUCCESS));
    assertEquals(receipt, checkout.settle(user, id, UUID.randomUUID(), SUCCESS));
    assertEquals(1, count("bookings"));
    assertEquals(2, count("booking_items"));
    assertEquals(3, count("payments"));
    reservations.cancel(id, user, false);
    reservations.cancel(id, user, false);
    assertEquals(4, count("payments"));
    hold(1L, 2L);
  }

  @Test
  void expired() {
    var id = hold(1L);
    db.update("update reservations set expires=now()-interval '1 second'");
    assertThrows(
        ResponseStatusException.class, () -> checkout.settle(user, id, UUID.randomUUID(), SUCCESS));
    reservations.expire();
    hold(1L);
  }

  @Test
  void expiryAndConfirmation() throws Exception {
    var id = hold(1L);
    db.update("update reservations set expires=clock_timestamp()+interval '2 milliseconds'");
    try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
      var gate = new CyclicBarrier(2);
      var cleaner =
          pool.submit(
              () -> {
                gate.await();
                reservations.expire();
                return true;
              });
      var buyer =
          pool.submit(
              () -> {
                gate.await();
                try {
                  checkout.settle(user, id, UUID.randomUUID(), SUCCESS);
                  return 1;
                } catch (ResponseStatusException e) {
                  return 0;
                }
              });
      cleaner.get();
      int wins = buyer.get();
      Thread.sleep(15);
      reservations.expire();
      assertEquals(wins, count("bookings"));
      assertEquals(
          wins,
          db.queryForObject(
              "select count(*) from inventory where reservation_id is not null", Integer.class));
      assertEquals(
          wins == 1 ? "BOOKED" : "EXPIRED",
          db.queryForObject("select status from reservations", String.class));
    }
  }
}
