package dev.seatlock.catalog;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class Catalog {
  private final JdbcTemplate db;

  Catalog(JdbcTemplate db) {
    this.db = db;
  }

  record Event(
      @NotBlank @Size(max = 100) String name,
      @NotBlank @Size(max = 500) String description,
      @NotNull @Pattern(regexp = "MOVIE|EVENT") String kind) {}

  record Venue(@NotBlank @Size(max = 100) String name) {}

  record Screen(
      @Positive long theatre,
      @NotBlank @Size(max = 60) String name,
      @Min(1) @Max(26) int rows,
      @Min(1) @Max(50) int columns) {}

  record Show(
      @Positive long event,
      @Positive long screen,
      @NotNull @Future Instant starts,
      @NotNull @Positive @Digits(integer = 8, fraction = 2) BigDecimal price) {}

  List<Map<String, Object>> shows() {
    return db.queryForList(
        """
select s.id,e.id as event,e.name,e.kind,e.description,t.name as theatre,c.name as screen,s.starts,s.price
from shows s join events e on e.id=s.event_id join screens c on c.id=s.screen_id
join theatres t on t.id=c.theatre_id where not c.generated and starts>clock_timestamp() order by starts limit 300
""");
  }

  List<Map<String, Object>> seats(long id) {
    return db.queryForList(
        """
select s.id,s.label,s.category,h.price+k.extra price,
case when s.blocked or coalesce(s.ordinal,100)<=h.demo_blocks then 'BLOCKED' else coalesce(r.status,'AVAILABLE') end status
from shows h join seats s on h.screen_id=s.screen_id join seat_categories k on k.name=s.category
left join inventory i on i.show_id=h.id and i.seat_id=s.id left join reservations r on r.id=i.reservation_id
where h.id=? order by s.label
""",
        id);
  }

  Map<String, Object> resources() {
    return Map.of(
        "events",
        db.queryForList("select * from events order by id"),
        "theatres",
        db.queryForList("select * from theatres order by id"),
        "screens",
        db.queryForList(
            "select s.id,t.name||' / '||s.name as name,count(a.id) as capacity from screens s join"
                + " theatres t on t.id=s.theatre_id join seats a on a.screen_id=s.id group by"
                + " s.id,t.name order by s.id"));
  }

  void add(Event e) {
    db.update(
        "insert into events(name,description,kind) values(?,?,?)", e.name, e.description, e.kind);
  }

  void add(Venue v) {
    db.update("insert into theatres(name) values(?)", v.name);
  }

  @Transactional
  public void add(Screen s) {
    long id =
        db.queryForObject(
            "insert into screens(theatre_id,name) values(?,?) returning id",
            Long.class,
            s.theatre,
            s.name);
    db.update(
        "insert into seats(screen_id,label) select ?,chr(65+r)||lpad(c::text,2,'0') from"
            + " generate_series(0,?-1) r cross join generate_series(1,?) c",
        id,
        s.rows,
        s.columns);
  }

  @Transactional
  public void add(Show s) {
    long id =
        db.queryForObject(
            "insert into shows(event_id,screen_id,starts,price) values(?,?,?,?) returning id",
            Long.class,
            s.event,
            s.screen,
            java.sql.Timestamp.from(s.starts),
            s.price);
    db.update(
        "insert into inventory(show_id,seat_id,screen_id) select ?,id,screen_id from seats where"
            + " screen_id=?",
        id,
        s.screen);
  }

  @Transactional
  public void remove(String type, long id) {
    switch (type) {
      case "shows" -> {
        db.update("delete from inventory where show_id=?", id);
        db.update("delete from shows where id=?", id);
      }
      case "screens" -> {
        db.update("delete from seats where screen_id=?", id);
        db.update("delete from screens where id=?", id);
      }
      case "events" -> db.update("delete from events where id=?", id);
      case "theatres" -> db.update("delete from theatres where id=?", id);
      default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    }
  }
}
