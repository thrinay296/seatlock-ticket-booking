package dev.seatlock.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
class AuthController {
  private final Identity identity;

  AuthController(Identity identity) {
    this.identity = identity;
  }

  record Credentials(
      @NotBlank @Email @Size(max = 254) String email,
      @NotBlank @Size(min = 10, max = 72) String password) {}

  @PostMapping("/register")
  Identity.Session register(@Valid @RequestBody Credentials c) {
    return identity.authenticate(c.email, c.password, true);
  }

  @PostMapping("/login")
  Identity.Session login(@Valid @RequestBody Credentials c) {
    return identity.authenticate(c.email, c.password, false);
  }
}
