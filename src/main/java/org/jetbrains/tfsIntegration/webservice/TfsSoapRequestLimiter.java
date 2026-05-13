package org.jetbrains.tfsIntegration.webservice;

import java.net.URI;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.Semaphore;

public final class TfsSoapRequestLimiter {
   public static final String PROP_MAX_CONCURRENT_REQUESTS = "org.jetbrains.tfsIntegration.soap.maxConcurrentRequests";

   private static final int DEFAULT_MAX_CONCURRENT_REQUESTS = 3;
   private static final int HARD_MAX_CONCURRENT_REQUESTS = 6;
   private static final ConcurrentMap<String, TfsSoapRequestLimiter> LIMITERS = new ConcurrentHashMap<String, TfsSoapRequestLimiter>();

   private final Semaphore myPermits;

   private TfsSoapRequestLimiter(int maxConcurrentRequests) {
      this.myPermits = new Semaphore(maxConcurrentRequests, true);
   }

   public static TfsSoapRequestLimiter forServer(URI serverUri) {
      String key = keyForServer(serverUri);
      return LIMITERS.computeIfAbsent(key, ignored -> new TfsSoapRequestLimiter(configuredMaxConcurrentRequests()));
   }

   public Permit acquire() throws InterruptedException {
      this.myPermits.acquire();
      return new Permit(this);
   }

   private void release() {
      this.myPermits.release();
   }

   private static int configuredMaxConcurrentRequests() {
      int configured = Integer.getInteger(PROP_MAX_CONCURRENT_REQUESTS, DEFAULT_MAX_CONCURRENT_REQUESTS);
      return Math.max(1, Math.min(HARD_MAX_CONCURRENT_REQUESTS, configured));
   }

   private static String keyForServer(URI serverUri) {
      if (serverUri == null) {
         return "";
      }
      return Objects.toString(serverUri.normalize(), "").toLowerCase(Locale.ROOT);
   }

   public static final class Permit {
      private TfsSoapRequestLimiter myLimiter;

      private Permit(TfsSoapRequestLimiter limiter) {
         this.myLimiter = limiter;
      }

      public void close() {
         TfsSoapRequestLimiter limiter = this.myLimiter;
         if (limiter == null) {
            return;
         }
         this.myLimiter = null;
         limiter.release();
      }
   }
}
