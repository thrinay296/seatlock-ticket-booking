package dev.seatlock.auth;

import java.time.Instant;
import java.util.Locale;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
class Identity implements ApplicationRunner {
  private final Accounts accounts;
  private final BCryptPasswordEncoder bcrypt;
  private final JwtEncoder signer;
  private final Environment env;

  Identity(Accounts accounts, BCryptPasswordEncoder bcrypt, JwtEncoder signer, Environment env) {
    this.accounts = accounts;
    this.bcrypt = bcrypt;
    this.signer = signer;
    this.env = env;
  }

  public void run(ApplicationArguments args) {
    String email = env.getProperty("ADMIN_EMAIL", "");
    if (!email.isBlank()) {
      var login = email.toLowerCase(Locale.ROOT);
      var existing = accounts.findByEmail(login);
      if (existing.isPresent()) {
        if (!existing.get().role.equals("ADMIN"))
          throw new IllegalStateException("Admin identity already taken");
        return;
      }
      String password = env.getRequiredProperty("ADMIN_PASSWORD");
      if (password.length() < 16
          || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
        throw new IllegalStateException("Invalid admin password length");
      accounts.save(new Account(login, bcrypt.encode(password), "ADMIN"));
    }
  }

  record Session(String token, String role) {}

  Session authenticate(String email, String password, boolean create) {
    if (password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    String login = email.toLowerCase(Locale.ROOT);
    Account account;
    if (create) account = accounts.save(new Account(login, bcrypt.encode(password), "CUSTOMER"));
    else {
      account = accounts.findByEmail(login).orElseThrow(Identity::invalid);
      if (!bcrypt.matches(password, account.hash)) throw invalid();
    }
    var now = Instant.now();
    var claims =
        JwtClaimsSet.builder()
            .subject(account.id.toString())
            .claim("role", account.role)
            .issuedAt(now)
            .expiresAt(now.plusSeconds(1800))
            .build();
    return new Session(
        signer
            .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
            .getTokenValue(),
        account.role);
  }

  private static ResponseStatusException invalid() {
    return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
  }
}
