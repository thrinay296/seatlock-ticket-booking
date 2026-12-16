package dev.seatlock.booking;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class Reservations {
  private final JdbcTemplate db;
  private final int seconds;

  Reservations(JdbcTemplate db, @Value("${HOLD_SECONDS:300}") int seconds) {
    if (seconds < 1 || seconds > 3600) throw new IllegalArgumentException("Invalid hold duration");
    this.db = db;
    this.seconds = seconds;
  }

  public record Request(
      @Positive long show, @NotEmpty @Size(max = 10) List<@NotNull @Positive Long> seats) {}

  public record Hold(UUID id, Instant expires) {}

  static ResponseStatusException conflict(String message) {
    return new ResponseStatusException(HttpStatus.CONFLICT, message);
  }

  @Transactional
  public Hold reserve(long user, Request request) {
    var seats = new TreeSet<>(request.seats);
    if (seats.size() != request.seats.size()) throw conflict("Duplicate seats");
    UUID id = UUID.randomUUID();
    var deadline =
        db.queryForList(
            """
insert into reservations(id,owner_id,show_id,expires,status)
select ?,?,id,least(starts,clock_timestamp()+?*interval '1 second'),'RESERVED'
from shows where id=? and starts>clock_timestamp() returning expires
""",
            java.sql.Timestamp.class,
            id,
            user,
            seconds,
            request.show);
    if (deadline.isEmpty()) throw conflict("Show unavailable");
    for (long seat : seats) {
      int changed =
          db.update(
              """
insert into inventory(show_id,seat_id,screen_id,reservation_id)
select sh.id,a.id,a.screen_id,? from shows sh join seats a on a.screen_id=sh.screen_id
where sh.id=? and a.id=? and not a.blocked and coalesce(a.ordinal,100)>sh.demo_blocks
on conflict(show_id,seat_id) do update set reservation_id=excluded.reservation_id where inventory.reservation_id is null
""",
              id,
              request.show,
              seat);
      if (changed != 1) throw conflict("Seat unavailable. Refresh and try again.");
    }
    if (!active(id)) throw conflict("Hold expired while waiting");
    return new Hold(id, deadline.getFirst().toInstant());
  }

  boolean active(UUID id) {
    return Boolean.TRUE.equals(
        db.queryForObject(
            "select expires>clock_timestamp() from reservations where id=?", Boolean.class, id));
  }

  String lock(UUID id, long user, boolean admin) {
    return db.queryForObject(
        "select status from reservations where id=? and (owner_id=? or ?) for update",
        String.class,
        id,
        user,
        admin);
  }

  private void release(UUID id, String status) {
    db.update("update reservations set status=? where id=?", status, id);
    db.update("update inventory set reservation_id=null where reservation_id=?", id);
  }

  @Scheduled(fixedDelay = 3000)
  @Transactional
  public void expire() {
    var due =
        db.queryForList(
            """
select id from reservations where status='RESERVED' and expires<=clock_timestamp()
order by expires limit 200 for update skip locked
""",
            UUID.class);
    for (UUID id : due) release(id, "EXPIRED");
  }

  @Transactional
  public void cancel(UUID id, long user, boolean admin) {
    String status = lock(id, user, admin);
    if (status.equals("CANCELLED")) return;
    if (status.equals("BOOKED")) {
      if (db.update(
              """
update bookings b set cancelled=clock_timestamp() from reservations r join shows s on r.show_id=s.id
where b.id=r.id and b.id=? and s.starts>clock_timestamp()+interval '1 hour'
""",
              id)
          != 1) throw conflict("Cancellation closes one hour before showtime");
      db.update(
          "insert into payments(reservation_id,request_key,outcome) values(?,?,'REFUND')",
          id,
          UUID.randomUUID());
    } else if (!status.equals("RESERVED") || !active(id)) throw conflict("Hold expired");
    release(id, "CANCELLED");
  }

  List<Map<String, Object>> history(long user, boolean admin) {
    return db.queryForList(
        """
select r.id,r.status,r.expires,s.starts,s.price,e.name,t.name as theatre,c.name as screen,(select name from cities where id=t.city_id) city,
coalesce(b.total,(select sum(s.price+k.extra) from inventory i join seats a on a.id=i.seat_id join seat_categories k on k.name=a.category where i.reservation_id=r.id)) total,b.cancelled,
coalesce((select string_agg(a.label,', ' order by a.label) from booking_items x join seats a on a.id=x.seat_id where x.booking_id=r.id),
(select string_agg(a.label,', ' order by a.label) from inventory i join seats a on a.id=i.seat_id where i.reservation_id=r.id)) as labels
from reservations r join shows s on r.show_id=s.id join events e on e.id=s.event_id
join screens c on c.id=s.screen_id join theatres t on t.id=c.theatre_id left join bookings b on b.id=r.id
where r.owner_id=? or ? order by r.expires desc limit 200
""",
        user,
        admin);
  }
}
