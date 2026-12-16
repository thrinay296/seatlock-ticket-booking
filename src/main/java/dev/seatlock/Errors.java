package dev.seatlock;

import java.util.Map;
import org.springframework.dao.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
class Errors {
  private final org.springframework.jdbc.core.JdbcTemplate db;

  Errors(org.springframework.jdbc.core.JdbcTemplate db) {
    this.db = db;
  }

  @ExceptionHandler(ResponseStatusException.class)
  ResponseEntity<?> expected(ResponseStatusException e) {
    if (e.getReason() != null && e.getReason().startsWith("Seat unavailable"))
      db.update("insert into booking_conflicts default values");
    return ResponseEntity.status(e.getStatusCode())
        .body(Map.of("message", e.getReason() == null ? "Invalid input" : e.getReason()));
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  Map<String, String> duplicate() {
    return Map.of("message", "Duplicate or linked record. Check your selection.");
  }

  @ExceptionHandler(EmptyResultDataAccessException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  Map<String, String> missing() {
    return Map.of("message", "Record unavailable");
  }
}
