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

import static jakarta.ws.rs.core.MediaType.APPLICATION_JSON;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Response;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import org.eclipse.edc.spi.monitor.Monitor;

/**
 * Receives TMForum product catalog notifications. Always answer 204: a failure to audit must not
 * make TMForum retry the delivery. The body is parsed manually (instead of letting JAX-RS
 * deserialize the {@code Map} parameter) so a malformed payload is also swallowed here instead of
 * failing before this method runs
 */
@Consumes(APPLICATION_JSON)
@Path("/")
public class TmfCatalogEventController {

  /** Query parameter carrying the shared secret, added to the callback URL on subscription. */
  static final String SECRET_PARAM = "secret";

  private final TmfCatalogEventAuditor auditor;
  private final ObjectMapper objectMapper;
  private final Monitor monitor;
  private final byte[] secret;

  public TmfCatalogEventController(
      TmfCatalogEventAuditor auditor, ObjectMapper objectMapper, Monitor monitor, String secret) {
    this.auditor = auditor;
    this.objectMapper = objectMapper;
    this.monitor = monitor;
    this.secret = secret.getBytes(StandardCharsets.UTF_8);
  }

  /**
   * Audits a TMForum notification. Requests without the shared secret are rejected, so nobody
   * reaching the port can forge audit records or pre-claim event ids to have real ones dropped.
   */
  @POST
  public Response onEvent(@QueryParam(SECRET_PARAM) String providedSecret, String rawBody) {
    if (!authorized(providedSecret)) {
      monitor.warning("Otel Audit: rejected a TMForum catalog event without a valid secret");
      return Response.status(Response.Status.UNAUTHORIZED).build();
    }
    try {
      auditor.audit(parse(rawBody));
    } catch (RuntimeException e) {
      monitor.warning("Otel Audit: failed to audit TMForum catalog event", e);
    }
    return Response.noContent().build();
  }

  private boolean authorized(String providedSecret) {
    // constant-time comparison, so the secret cannot be guessed from response times
    return providedSecret != null
        && MessageDigest.isEqual(secret, providedSecret.getBytes(StandardCharsets.UTF_8));
  }

  @SuppressWarnings("unchecked")
  private Map<String, Object> parse(String rawBody) {
    if (rawBody == null || rawBody.isBlank()) {
      return Map.of();
    }
    try {
      return objectMapper.readValue(rawBody, Map.class);
    } catch (JsonProcessingException e) {
      throw new IllegalArgumentException("invalid TMForum notification payload", e);
    }
  }
}
