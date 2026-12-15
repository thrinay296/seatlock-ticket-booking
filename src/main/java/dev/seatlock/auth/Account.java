package dev.seatlock.auth;

import jakarta.persistence.*;

@Entity
@Table(name = "accounts")
class Account {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  Long id;

  String email, hash, role;

  protected Account() {}

  Account(String email, String hash, String role) {
    this.email = email;
    this.hash = hash;
    this.role = role;
  }
}
