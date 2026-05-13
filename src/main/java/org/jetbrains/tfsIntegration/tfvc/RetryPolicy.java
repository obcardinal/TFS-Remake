package org.jetbrains.tfsIntegration.tfvc;

import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

public final class RetryPolicy {
  private final int maxAttempts;
  private final Duration initialDelay;
  private final Duration maxDelay;
  private final Duration maxRetryAfterDelay;
  private final Duration maxJitter;

  public RetryPolicy(int maxAttempts, Duration initialDelay, Duration maxDelay) {
    this(maxAttempts, initialDelay, maxDelay, maxDelay, Duration.ZERO);
  }

  private RetryPolicy(int maxAttempts,
                      Duration initialDelay,
                      Duration maxDelay,
                      Duration maxRetryAfterDelay,
                      Duration maxJitter) {
    if (maxAttempts < 1) {
      throw new IllegalArgumentException("maxAttempts must be >= 1");
    }
    this.maxAttempts = maxAttempts;
    this.initialDelay = Objects.requireNonNull(initialDelay, "initialDelay");
    this.maxDelay = Objects.requireNonNull(maxDelay, "maxDelay");
    this.maxRetryAfterDelay = Objects.requireNonNull(maxRetryAfterDelay, "maxRetryAfterDelay");
    this.maxJitter = Objects.requireNonNull(maxJitter, "maxJitter");
  }

  public static RetryPolicy standard() {
    return new RetryPolicy(3, Duration.ofMillis(200), Duration.ofSeconds(2),
        Duration.ofSeconds(30), Duration.ofMillis(250));
  }

  public static RetryPolicy none() {
    return new RetryPolicy(1, Duration.ZERO, Duration.ZERO);
  }

  public int getMaxAttempts() {
    return maxAttempts;
  }

  public Duration delayForAttempt(int attemptNumber) {
    if (attemptNumber <= 1) {
      return Duration.ZERO;
    }
    long millis = initialDelay.toMillis();
    for (int i = 2; i < attemptNumber; i++) {
      millis = Math.min(maxDelay.toMillis(), millis * 2);
    }
    return Duration.ofMillis(Math.min(maxDelay.toMillis(), millis));
  }

  public Duration delayForAttempt(int attemptNumber, String retryAfterHeader) {
    Duration retryDelay = delayForAttempt(attemptNumber);
    Duration retryAfterDelay = parseRetryAfter(retryAfterHeader, System.currentTimeMillis(), maxRetryAfterDelay);
    if (retryAfterDelay.compareTo(retryDelay) > 0) {
      return withJitter(retryAfterDelay, maxRetryAfterDelay);
    }
    return withJitter(retryDelay, maxDelay);
  }

  public boolean isTransientStatus(int statusCode) {
    return statusCode == 408 || statusCode == 429 || statusCode == 500 ||
        statusCode == 502 || statusCode == 503 || statusCode == 504;
  }

  static Duration parseRetryAfter(String retryAfterHeader, long nowMillis, Duration maxDelay) {
    if (retryAfterHeader == null || retryAfterHeader.trim().isEmpty()) {
      return Duration.ZERO;
    }
    long maxMillis = Math.max(0L, maxDelay.toMillis());
    if (maxMillis == 0L) {
      return Duration.ZERO;
    }
    String value = retryAfterHeader.trim();
    try {
      long seconds = Long.parseLong(value);
      if (seconds <= 0L) {
        return Duration.ZERO;
      }
      long millis = seconds > maxMillis / 1000L ? maxMillis : seconds * 1000L;
      return Duration.ofMillis(Math.min(maxMillis, millis));
    } catch (NumberFormatException ignored) {
    }

    try {
      Instant retryAt = DateTimeFormatter.RFC_1123_DATE_TIME.parse(value, Instant::from);
      long delayMillis = retryAt.toEpochMilli() - nowMillis;
      if (delayMillis <= 0L) {
        return Duration.ZERO;
      }
      return Duration.ofMillis(Math.min(maxMillis, delayMillis));
    } catch (DateTimeParseException ignored) {
      return Duration.ZERO;
    }
  }

  private Duration withJitter(Duration delay, Duration cap) {
    long delayMillis = Math.max(0L, delay.toMillis());
    long capMillis = Math.max(0L, cap.toMillis());
    long jitterCap = Math.max(0L, maxJitter.toMillis());
    if (delayMillis == 0L || jitterCap == 0L || capMillis <= delayMillis) {
      return Duration.ofMillis(delayMillis);
    }
    long proportionalCap = Math.max(1L, delayMillis / 4L);
    long boundedJitter = Math.min(jitterCap, Math.min(proportionalCap, capMillis - delayMillis));
    if (boundedJitter <= 0L) {
      return Duration.ofMillis(delayMillis);
    }
    return Duration.ofMillis(delayMillis + ThreadLocalRandom.current().nextLong(boundedJitter + 1L));
  }
}
