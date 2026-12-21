/*
 * Copyright 2025 Seamless Middleware Technologies S.L and/or its affiliates
 * and other contributors as indicated by the @author tags.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.seamware.edc.otel.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import org.eclipse.edc.spi.monitor.Monitor;

/**
 * Registers this connector as listener of the TMForum product catalog events (TMF620 hub). TMForum
 * answers 409 when the same callback and query are already registered, so registering on every
 * start is idempotent and several replicas can share the callback without erroring. Note this only
 * covers the subscription itself: event deduplication in {@link TmfCatalogEventAuditor} is a
 * per-process cache and does not dedupe deliveries across replicas.
 *
 * <p>On a graceful shutdown it can delete the subscriptions it created. TMForum does not return the
 * id of an existing subscription with the 409, so subscriptions left by an earlier process (e.g.
 * after a crash) are kept and cannot be deleted from here.
 */
public class TmfHubSubscriber {

  static final List<String> EVENT_TYPES =
      List.of(
          "ProductSpecificationCreateEvent",
          "ProductSpecificationAttributeValueChangeEvent",
          "ProductSpecificationStateChangeEvent",
          "ProductOfferingCreateEvent",
          "ProductOfferingAttributeValueChangeEvent",
          "ProductOfferingStateChangeEvent");

  private static final MediaType JSON = MediaType.get("application/json");
  private static final String FIELD_ID = "id";
  // bounds how long a shutdown can wait for in-flight subscriptions and for each deletion
  private static final Duration SHUTDOWN_TIMEOUT = Duration.ofSeconds(5);

  private final OkHttpClient httpClient;
  private final ObjectMapper objectMapper;
  private final Monitor monitor;
  private final ScheduledExecutorService executor;
  private final String hubUrl;
  private final String callbackUrl;
  private final long retryIntervalSeconds;
  private final boolean unsubscribeOnStop;
  // event type -> id of the subscription this process created
  private final Map<String, String> createdSubscriptions = new ConcurrentHashMap<>();

  /**
   * @param unsubscribeOnStop deletes the subscriptions created by this process on {@link #stop()}
   */
  public TmfHubSubscriber(
      OkHttpClient httpClient,
      ObjectMapper objectMapper,
      Monitor monitor,
      ScheduledExecutorService executor,
      String productCatalogApi,
      String callbackUrl,
      long retryIntervalSeconds,
      boolean unsubscribeOnStop) {
    this.httpClient = httpClient;
    this.objectMapper = objectMapper;
    this.monitor = monitor;
    this.executor = executor;
    this.hubUrl = productCatalogApi.replaceAll("/+$", "") + "/hub";
    this.callbackUrl = callbackUrl;
    this.retryIntervalSeconds = retryIntervalSeconds;
    this.unsubscribeOnStop = unsubscribeOnStop;
  }

  public void start() {
    EVENT_TYPES.forEach(eventType -> executor.execute(() -> subscribe(eventType)));
  }

  /**
   * Lets an in-flight subscription finish, so that its id is known and it can be deleted, and drops
   * the pending retries. Only interrupts the subscriptions still running after the timeout.
   */
  public void stop() {
    executor.shutdown();
    try {
      if (!executor.awaitTermination(SHUTDOWN_TIMEOUT.toSeconds(), TimeUnit.SECONDS)) {
        executor.shutdownNow();
      }
    } catch (InterruptedException e) {
      executor.shutdownNow();
      Thread.currentThread().interrupt();
    }
    if (!unsubscribeOnStop) {
      return;
    }
    createdSubscriptions.forEach(this::unsubscribe);
    createdSubscriptions.clear();
  }

  private void unsubscribe(String eventType, String id) {
    var request = new Request.Builder().url(hubUrl + "/" + id).delete().build();
    var call = httpClient.newCall(request);
    call.timeout().timeout(SHUTDOWN_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
    try (var response = call.execute()) {
      // 404: already deleted, e.g. by hand
      if (response.isSuccessful() || response.code() == 404) {
        monitor.info("Otel Audit: removed TMForum subscription " + id + " for " + eventType);
      } else {
        monitor.warning(
            String.format(
                "Otel Audit: could not remove TMForum subscription %s for %s, TMForum answered %s",
                id, eventType, response.code()));
      }
    } catch (IOException | RuntimeException e) {
      monitor.warning(
          "Otel Audit: could not remove TMForum subscription " + id + " for " + eventType, e);
    }
  }

  void subscribe(String eventType) {
    try {
      var body =
          objectMapper.writeValueAsString(
              Map.of("callback", callbackUrl, "query", "eventType=" + eventType));
      var request = new Request.Builder().url(hubUrl).post(RequestBody.create(body, JSON)).build();
      try (var response = httpClient.newCall(request).execute()) {
        switch (response.code()) {
          case 201 -> {
            remember(eventType, response.body() != null ? response.body().string() : null);
            monitor.info("Otel Audit: subscribed to TMForum " + eventType);
          }
          case 409 ->
              monitor.info("Otel Audit: TMForum subscription already exists for " + eventType);
          default -> retry(eventType, "TMForum answered " + response.code(), null);
        }
      }
    } catch (IOException | RuntimeException e) {
      retry(eventType, e.getMessage(), e);
    }
  }

  private void remember(String eventType, String body) {
    String id = null;
    try {
      var node = body == null || body.isBlank() ? null : objectMapper.readTree(body).get(FIELD_ID);
      id = node != null && node.isTextual() ? node.asText() : null;
    } catch (IOException e) {
      // handled below: the subscription works, it just cannot be removed on shutdown
    }
    if (id == null) {
      if (unsubscribeOnStop) {
        monitor.warning(
            "Otel Audit: TMForum returned no subscription id for "
                + eventType
                + ", it will not be removed on shutdown");
      }
      return;
    }
    createdSubscriptions.put(eventType, id);
  }

  private void retry(String eventType, String reason, Throwable cause) {
    var message =
        String.format(
            "Otel Audit: could not subscribe to TMForum %s (%s), retrying in %ss",
            eventType, reason, retryIntervalSeconds);
    if (cause == null) {
      monitor.warning(message);
    } else {
      monitor.warning(message, cause);
    }
    if (!executor.isShutdown()) {
      executor.schedule(() -> subscribe(eventType), retryIntervalSeconds, TimeUnit.SECONDS);
    }
  }
}
