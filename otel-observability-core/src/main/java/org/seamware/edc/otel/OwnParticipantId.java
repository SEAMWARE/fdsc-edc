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
package org.seamware.edc.otel;

import java.util.function.Supplier;
import org.eclipse.edc.participantcontext.spi.identity.ParticipantIdentityResolver;
import org.eclipse.edc.spi.system.ServiceExtensionContext;

/**
 * Id of this connector in the participant context a record belongs to.
 *
 * <p>A classic runtime registers no {@link ParticipantIdentityResolver} and has one identity,
 * {@code edc.participant.id}. A multi-dataspace runtime has one identity per participant context,
 * and {@code edc.participant.id} is only the default context's: records whose context is unknown
 * get no id rather than a wrong one.
 */
public class OwnParticipantId {

  /** Same key as TMFConfig, duplicated to keep the OTel modules independent of tmf-extension. */
  static final String DEFAULT_CONTEXT_SETTING = "tmfExtension.defaultParticipantContextId";

  private final Supplier<ParticipantIdentityResolver> resolver;
  private final String fallbackId;
  private final String defaultContextId;

  /**
   * @param resolver looked up on every call: the resolver is only available once the runtime has
   *     booted, and injecting it would close a dependency cycle through the participant-context
   *     core
   * @param fallbackId {@code edc.participant.id}, may be {@code null}
   * @param defaultContextId context whose identity is {@code fallbackId}, may be {@code null}
   */
  public OwnParticipantId(
      Supplier<ParticipantIdentityResolver> resolver, String fallbackId, String defaultContextId) {
    this.resolver = resolver;
    this.fallbackId = fallbackId;
    this.defaultContextId = defaultContextId;
  }

  /** Resolves through the runtime's {@link ParticipantIdentityResolver}, if it registers one. */
  public static OwnParticipantId from(ServiceExtensionContext context) {
    var config = context.getConfig();
    var defaultContextId = config.getString(DEFAULT_CONTEXT_SETTING, null);
    return new OwnParticipantId(
        () -> context.getService(ParticipantIdentityResolver.class, true),
        OtelCoreExtension.participantId(config),
        defaultContextId == null || defaultContextId.isBlank() ? null : defaultContextId.trim());
  }

  /** The same id for every record, as on a classic runtime. */
  public static OwnParticipantId fixed(String participantId) {
    return new OwnParticipantId(() -> null, participantId, null);
  }

  /**
   * @param participantContextId context of the entity the record is about, may be {@code null}
   * @return this connector's id in that context, or {@code null} when it cannot be told
   */
  public String forContext(String participantContextId) {
    var identityResolver = resolver.get();
    if (identityResolver == null) {
      return fallbackId;
    }
    if (participantContextId == null) {
      return null;
    }
    String resolved;
    try {
      resolved = identityResolver.getParticipantId(participantContextId, null);
    } catch (RuntimeException e) {
      // an unknown context must not break auditing
      resolved = null;
    }
    if (resolved != null && !resolved.isBlank()) {
      return resolved;
    }
    return participantContextId.equals(defaultContextId) ? fallbackId : null;
  }
}
