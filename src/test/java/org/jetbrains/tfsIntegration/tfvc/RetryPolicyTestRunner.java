package org.jetbrains.tfsIntegration.tfvc;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public final class RetryPolicyTestRunner {
  private final List<String> failures = new ArrayList<String>();

  public static void main(String[] args) {
    RetryPolicyTestRunner runner = new RetryPolicyTestRunner();
    runner.run();
  }

  private void run() {
    testExponentialDelayAndTransientStatuses();
    testRetryAfterSecondsAndDateParsing();
    testLimiterKeyNormalizesDefaultPortsAndTrailingSlash();
    testLimiterConfigurationIsHardCappedAtSix();

    if (!failures.isEmpty()) {
      for (String failure : failures) {
        System.err.println(failure);
      }
      throw new AssertionError(failures.size() + " retry policy tests failed");
    }
    System.out.println("All retry policy tests passed");
  }

  private void testExponentialDelayAndTransientStatuses() {
    RetryPolicy policy = new RetryPolicy(5, Duration.ofMillis(100), Duration.ofMillis(250));
    assertEquals(Duration.ZERO, policy.delayForAttempt(1), "first attempt delay");
    assertEquals(Duration.ofMillis(100), policy.delayForAttempt(2), "second attempt delay");
    assertEquals(Duration.ofMillis(200), policy.delayForAttempt(3), "third attempt delay");
    assertEquals(Duration.ofMillis(250), policy.delayForAttempt(4), "capped attempt delay");
    for (int status : new int[] {408, 429, 500, 502, 503, 504}) {
      assertTrue(policy.isTransientStatus(status), "transient status " + status);
    }
    for (int status : new int[] {400, 401, 403, 404, 409}) {
      assertTrue(!policy.isTransientStatus(status), "non-transient status " + status);
    }
  }

  private void testRetryAfterSecondsAndDateParsing() {
    RetryPolicy policy = new RetryPolicy(3, Duration.ofMillis(100), Duration.ofSeconds(5));
    long now = Instant.parse("2026-05-01T10:15:30Z").toEpochMilli();
    assertEquals(Duration.ofSeconds(2),
        RetryPolicy.parseRetryAfter("2", now, Duration.ofSeconds(5)),
        "Retry-After delta seconds");
    assertEquals(Duration.ofSeconds(5),
        RetryPolicy.parseRetryAfter("60", now, Duration.ofSeconds(5)),
        "Retry-After delta seconds cap");
    assertEquals(Duration.ofSeconds(3),
        RetryPolicy.parseRetryAfter(
            DateTimeFormatter.RFC_1123_DATE_TIME.withZone(ZoneOffset.UTC).format(Instant.ofEpochMilli(now + 3000L)),
            now,
            Duration.ofSeconds(5)),
        "Retry-After HTTP date");
    assertEquals(Duration.ZERO,
        RetryPolicy.parseRetryAfter("not a date", now, Duration.ofSeconds(5)),
        "invalid Retry-After");
    assertEquals(Duration.ofSeconds(2), policy.delayForAttempt(2, "2"), "Retry-After overrides backoff");
    assertEquals(Duration.ofMillis(100), policy.delayForAttempt(2, "bad"), "bad Retry-After falls back to backoff");
  }

  private void testLimiterKeyNormalizesDefaultPortsAndTrailingSlash() {
    assertEquals(
        RestTfvcRequestLimiter.keyForServer(URI.create("https://dev.azure.example.invalid/org")),
        RestTfvcRequestLimiter.keyForServer(URI.create("https://dev.azure.example.invalid:443/org/")),
        "https default port and trailing slash should share limiter key");
    assertEquals(
        RestTfvcRequestLimiter.keyForServer(URI.create("http://dev.azure.example.invalid/org")),
        RestTfvcRequestLimiter.keyForServer(URI.create("http://dev.azure.example.invalid:80/org/")),
        "http default port and trailing slash should share limiter key");
  }

  private void testLimiterConfigurationIsHardCappedAtSix() {
    String property = RestTfvcRequestLimiter.PROP_MAX_CONCURRENT_REQUESTS;
    String previous = System.getProperty(property);
    try {
      System.setProperty(property, "99");
      assertEquals(Integer.valueOf(6), Integer.valueOf(RestTfvcRequestLimiter.configuredMaxConcurrentRequests()),
          "REST limiter hard cap");
      System.setProperty(property, "0");
      assertEquals(Integer.valueOf(1), Integer.valueOf(RestTfvcRequestLimiter.configuredMaxConcurrentRequests()),
          "REST limiter lower bound");
    } finally {
      if (previous == null) {
        System.clearProperty(property);
      } else {
        System.setProperty(property, previous);
      }
      RestTfvcRequestLimiter.clearForTests();
    }
  }

  private void assertEquals(Object expected, Object actual, String message) {
    if (expected == null ? actual != null : !expected.equals(actual)) {
      failures.add(message + ": expected=[" + expected + "] actual=[" + actual + "]");
    }
  }

  private void assertTrue(boolean condition, String message) {
    if (!condition) {
      failures.add(message);
    }
  }
}
