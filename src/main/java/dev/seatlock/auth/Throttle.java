package dev.seatlock.auth;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.HashMap;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
class Throttle extends OncePerRequestFilter {
  private final HashMap<String, Integer> counts = new HashMap<>();
  private long window;
  private final int writeLimit;

  Throttle(
      @org.springframework.beans.factory.annotation.Value("${WRITE_LIMIT:120}") int writeLimit) {
    this.writeLimit = writeLimit;
  }

  private synchronized boolean allow(String address, boolean auth) {
    long minute = System.currentTimeMillis() / 60000;
    if (window != minute) {
      counts.clear();
      window = minute;
    }
    return counts.merge(address + auth, 1, Integer::sum) <= (auth ? 15 : writeLimit);
  }

  protected void doFilterInternal(
      HttpServletRequest req, HttpServletResponse res, FilterChain chain)
      throws IOException, ServletException {
    if (req.getMethod().equals("POST")
        && !allow(req.getRemoteAddr(), req.getRequestURI().startsWith("/api/auth/"))) {
      res.setStatus(429);
      return;
    }
    chain.doFilter(req, res);
  }
}
