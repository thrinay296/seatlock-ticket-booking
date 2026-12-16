package dev.seatlock.booking;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import java.util.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class BookingController {
  private final Reservations reservations;
  private final Checkout checkout;
  private final Simulator simulator;

  BookingController(Reservations reservations, Checkout checkout, Simulator simulator) {
    this.reservations = reservations;
    this.checkout = checkout;
    this.simulator = simulator;
  }

  private long user(Principal p) {
    return Long.parseLong(p.getName());
  }

  @PostMapping("/reservations")
  Reservations.Hold reserve(Principal p, @Valid @RequestBody Reservations.Request request) {
    return reservations.reserve(user(p), request);
  }

  record Payment(@NotNull Checkout.Outcome scenario, Checkout.Method method) {}

  @PostMapping("/reservations/{id}/confirm")
  Checkout.Receipt confirm(
      Principal p,
      @PathVariable UUID id,
      @RequestHeader("Idempotency-Key") UUID key,
      @Valid @RequestBody Payment payment) {
    var result = simulator.charge(payment.scenario);
    return checkout.settle(
        user(p), id, key, result, payment.method == null ? Checkout.Method.UPI : payment.method);
  }

  @GetMapping("/history")
  List<Map<String, Object>> history(Principal p) {
    return reservations.history(user(p), false);
  }

  @GetMapping("/admin/bookings")
  List<Map<String, Object>> bookings(Principal p) {
    return reservations.history(user(p), true);
  }

  @PostMapping("/reservations/{id}/cancel")
  void cancel(Principal p, @PathVariable UUID id) {
    reservations.cancel(id, user(p), false);
  }

  @PostMapping("/admin/bookings/{id}/cancel")
  void cancelAdmin(Principal p, @PathVariable UUID id) {
    reservations.cancel(id, user(p), true);
  }
}
