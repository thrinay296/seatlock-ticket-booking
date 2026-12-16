package dev.seatlock.catalog;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Programme implements ApplicationRunner {
  private final JdbcTemplate db;
  private final int days;
  private final boolean demo;

  Programme(
      JdbcTemplate db, @Value("${ADVANCE_DAYS:5}") int days, @Value("${DEMO:false}") boolean demo) {
    this.db = db;
    this.days = Math.clamp(days, 2, 14);
    this.demo = demo;
  }

  private String resource(String name) throws IOException {
    return new ClassPathResource("data/" + name).getContentAsString(StandardCharsets.UTF_8);
  }

  @Override
  @Transactional(rollbackFor = Exception.class)
  public void run(ApplicationArguments args) throws IOException {
    if (!demo) return;
    db.execute("select pg_advisory_xact_lock(713021)");
    if (!db.queryForObject(
        "select exists(select from sync_log where name='snapshot-20261215')", Boolean.class)) {
      importSnapshot();
    }
    schedule();
  }

  @Transactional(rollbackFor = Exception.class)
  public void importSnapshot() throws IOException {
    db.execute("select pg_advisory_xact_lock(713021)");
    String[] queries = resource("import.sql").trim().split(";");
    String cities = resource("cities.json");
    db.update(queries[0], cities);
    db.update(queries[1], cities);
    db.update(queries[2], resource("venues.json"));
    db.update(queries[3], resource("films.json"));
    db.update(
        "insert into sync_log(name) values('snapshot-20261215') on conflict(name) do update set"
            + " completed=now()");
  }

  @Scheduled(cron = "0 5 0 * * *", zone = "Asia/Kolkata")
  @Transactional
  public void schedule() {
    if (demo) db.execute("select refresh_schedule(" + days + ")");
  }
}
