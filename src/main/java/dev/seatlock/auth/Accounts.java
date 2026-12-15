package dev.seatlock.auth;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface Accounts extends JpaRepository<Account, Long> {
  Optional<Account> findByEmail(String email);
}
