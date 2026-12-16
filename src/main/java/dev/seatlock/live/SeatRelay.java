package dev.seatlock.live;

import jakarta.annotation.PreDestroy;
import java.sql.*;
import org.postgresql.PGConnection;
import org.slf4j.*;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

@Component
class SeatRelay {
  private static final Logger log = LoggerFactory.getLogger(SeatRelay.class);
  private final DataSourceProperties properties;
  private final SimpMessagingTemplate broker;
  private Thread worker;

  SeatRelay(DataSourceProperties properties, SimpMessagingTemplate broker) {
    this.properties = properties;
    this.broker = broker;
  }

  @EventListener(ApplicationReadyEvent.class)
  void start() {
    worker = Thread.ofPlatform().daemon().name("seat-relay").start(this::listen);
  }

  @PreDestroy
  void stop() {
    if (worker != null) worker.interrupt();
  }

  private void listen() {
    while (!Thread.currentThread().isInterrupted()) {
      try (Connection connection =
              DriverManager.getConnection(
                  properties.determineUrl(),
                  properties.determineUsername(),
                  properties.determinePassword());
          Statement statement = connection.createStatement()) {
        statement.execute("listen seat_changes");
        var postgres = connection.unwrap(PGConnection.class);
        while (!Thread.currentThread().isInterrupted()) {
          for (var event : postgres.getNotifications(3000)) {
            String id = event.getParameter();
            if (id.matches("[1-9][0-9]{0,18}"))
              broker.convertAndSend("/topic/shows/" + id, "refresh");
          }
        }
      } catch (SQLException | RuntimeException ex) {
        log.warn(
            "Seat relay unavailable, retrying in five seconds ({})", ex.getClass().getSimpleName());
        try {
          Thread.sleep(5000);
        } catch (InterruptedException shutdown) {
          Thread.currentThread().interrupt();
        }
      }
    }
  }
}
