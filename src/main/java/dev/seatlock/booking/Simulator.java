package dev.seatlock.booking;

import org.springframework.stereotype.Component;

@Component
class Simulator {
  Checkout.Outcome charge(Checkout.Outcome scenario) {
    return scenario;
  }
}
