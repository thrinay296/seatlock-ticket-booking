package dev.seatlock.booking;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Checkout {
  private final Reservations reservations;
  private final JdbcTemplate db;

  Checkout(Reservations reservations, JdbcTemplate db) {
    this.reservations = reservations;
    this.db = db;
  }

  public enum Outcome {
    SUCCESS,
    FAILURE,
    TIMEOUT
  }

  public record Receipt(UUID id, Outcome outcome) {}

  @Transactional
  public Receipt settle(long user, UUID id, UUID key, Outcome result) {
    return settle(user, id, key, result, Method.UPI);
  }

  public enum Method {
    UPI,
    CARD
  }

  @Transactional
  public Receipt settle(long user, UUID id, UUID key, Outcome result, Method method) {
    String status = reservations.lock(id, user, false);
    var previous =
        db.queryForList(
            "select outcome from payments where reservation_id=? and request_key=?",
            String.class,
            id,
            key);
    if (!previous.isEmpty()) {
      if (!previous.getFirst().equals(result.name()))
        throw Reservations.conflict("Key already used for another outcome");
      return new Receipt(id, result);
    }
    if (status.equals("BOOKED")) return new Receipt(id, Outcome.SUCCESS);
    if (!status.equals("RESERVED") || !reservations.active(id))
      throw Reservations.conflict("Reservation expired or cancelled");
    if (result == Outcome.SUCCESS) {
      if (db.update(
              "update reservations set status='BOOKED' where id=? and expires>clock_timestamp()",
              id)
          != 1) throw Reservations.conflict("Hold expired");
      db.update(
          """
insert into bookings(id,total)
select i.reservation_id,sum(s.price+k.extra) from inventory i join shows s on s.id=i.show_id
join seats a on a.id=i.seat_id join seat_categories k on k.name=a.category where i.reservation_id=? group by i.reservation_id,s.price
""",
          id);
      db.update(
          "insert into booking_items select reservation_id,seat_id from inventory where"
              + " reservation_id=?",
          id);
    }
    db.update(
        "insert into payments(reservation_id,request_key,outcome,method) values(?,?,?,?)",
        id,
        key,
        result.name(),
        method.name());
    return new Receipt(id, result);
  }
}
