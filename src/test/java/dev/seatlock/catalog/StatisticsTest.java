package dev.seatlock.catalog;

import static org.junit.jupiter.api.Assertions.*;

import org.springframework.jdbc.core.JdbcTemplate;

public class StatisticsTest {
  public static void verify(JdbcTemplate db) {
    assertTrue((long) new Discovery(db).stats().get("movies") > 100);
  }
}
