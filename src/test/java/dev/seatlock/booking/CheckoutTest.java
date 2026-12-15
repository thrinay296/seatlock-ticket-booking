package dev.seatlock.booking;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

class CheckoutTest {
  @Test
  void cancelledReservationCannotBeCharged() {
    var holds = mock(Reservations.class);
    var db = mock(JdbcTemplate.class);
    var id = UUID.randomUUID();
    when(holds.lock(id, 7, false)).thenReturn("CANCELLED");
    assertThrows(
        ResponseStatusException.class,
        () -> new Checkout(holds, db).settle(7, id, UUID.randomUUID(), Checkout.Outcome.SUCCESS));
    verify(holds, never()).active(id);
    verify(db, never()).update(anyString(), any(Object[].class));
  }
}
