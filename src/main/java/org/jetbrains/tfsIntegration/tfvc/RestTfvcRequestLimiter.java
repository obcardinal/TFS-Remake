package org.jetbrains.tfsIntegration.tfvc;

import java.net.URI;
import java.time.Duration;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

public final class RestTfvcRequestLimiter {
  static final String PROP_MAX_CONCURRENT_REQUESTS =
      "org.jetbrains.tfsIntegration.rest.maxConcurrentRequests";

  private static final int DEFAULT_MAX_CONCURRENT_REQUESTS = 6;
  private static final int HARD_MAX_CONCURRENT_REQUESTS = 6;
  private static final ConcurrentMap<String, RestTfvcRequestLimiter> LIMITERS =
      new ConcurrentHashMap<String, RestTfvcRequestLimiter>();

  private final Semaphore permits;
  private final AtomicLong pauseUntilMillis = new AtomicLong(0L);

  private RestTfvcRequestLimiter(int maxConcurrentRequests) {
    permits = new Semaphore(maxConcurrentRequests, true);
  }

  public static RestTfvcRequestLimiter forServer(URI serverUri) {
    final String key = keyForServer(serverUri);
    return LIMITERS.computeIfAbsent(key, ignored -> new RestTfvcRequestLimiter(configuredMaxConcurrentRequests()));
  }

  public Permit acquire() throws InterruptedException {
    while (true) {
      sleepForSharedPause();
      permits.acquire();
      long remainingPause = remainingPauseMillis();
      if (remainingPause <= 0L) {
        return new Permit(this);
      }
      permits.release();
      sleep(remainingPause);
    }
  }

  public void pauseFor(Duration delay) {
    long delayMillis = delay == null ? 0L : Math.max(0L, delay.toMillis());
    if (delayMillis <= 0L) {
      return;
    }
    long pauseUntil = safeAdd(System.currentTimeMillis(), delayMillis);
    while (true) {
      long current = pauseUntilMillis.get();
      if (current >= pauseUntil || pauseUntilMillis.compareAndSet(current, pauseUntil)) {
        return;
      }
    }
  }

  private void release() {
    permits.release();
  }

  private void sleepForSharedPause() throws InterruptedException {
    while (true) {
      long remaining = remainingPauseMillis();
      if (remaining <= 0L) {
        return;
      }
      sleep(remaining);
    }
  }

  private long remainingPauseMillis() {
    return pauseUntilMillis.get() - System.currentTimeMillis();
  }

  private static void sleep(long millis) throws InterruptedException {
    Thread.sleep(Math.max(1L, millis));
  }

  private static long safeAdd(long left, long right) {
    long result = left + right;
    if (((left ^ result) & (right ^ result)) < 0L) {
      return Long.MAX_VALUE;
    }
    return result;
  }

  static int configuredMaxConcurrentRequests() {
    return Math.max(1, Math.min(HARD_MAX_CONCURRENT_REQUESTS,
        Integer.getInteger(PROP_MAX_CONCURRENT_REQUESTS, DEFAULT_MAX_CONCURRENT_REQUESTS).intValue()));
  }

  static String keyForServer(URI serverUri) {
    Objects.requireNonNull(serverUri, "serverUri");
    String scheme = serverUri.getScheme() == null ? "" : serverUri.getScheme().toLowerCase(Locale.ROOT);
    String host = serverUri.getHost() == null ? "" : serverUri.getHost().toLowerCase(Locale.ROOT);
    String path = serverUri.getRawPath() == null ? "" : serverUri.getRawPath();
    while (path.endsWith("/") && path.length() > 1) {
      path = path.substring(0, path.length() - 1);
    }
    if ("/".equals(path)) {
      path = "";
    }
    return scheme + "://" + host + ":" + normalizedPort(scheme, serverUri.getPort()) + path;
  }

  private static int normalizedPort(String scheme, int port) {
    if (port == 80 && "http".equals(scheme)) {
      return -1;
    }
    if (port == 443 && "https".equals(scheme)) {
      return -1;
    }
    return port;
  }

  static void clearForTests() {
    LIMITERS.clear();
  }

  public static final class Permit implements AutoCloseable {
    private final RestTfvcRequestLimiter limiter;
    private final AtomicBoolean closed = new AtomicBoolean(false);

    private Permit(RestTfvcRequestLimiter limiter) {
      this.limiter = limiter;
    }

    @Override
    public void close() {
      if (closed.compareAndSet(false, true)) {
        limiter.release();
      }
    }
  }
}
