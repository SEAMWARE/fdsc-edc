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

import static org.seamware.edc.otel.audit.AuditEventSubscriber.ATTR_DOMAIN;
import static org.seamware.edc.otel.audit.AuditEventSubscriber.ATTR_EVENT_ID;
import static org.seamware.edc.otel.audit.AuditEventSubscriber.ATTR_EVENT_TYPE;
import static org.seamware.edc.otel.audit.AuditEventSubscriber.ATTR_PARTICIPANT_ID;
import static org.seamware.edc.otel.audit.AuditEventSubscriber.BODY_PREFIX;

import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.common.AttributesBuilder;
import io.opentelemetry.api.logs.Logger;
import io.opentelemetry.api.logs.Severity;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;
import org.eclipse.edc.spi.monitor.Monitor;
import org.seamware.edc.otel.OwnParticipantId;

/**
 * Translates TMForum product catalog notifications (TMF620 hub) into OpenTelemetry audit log
 * records. With TMForum-backed stores all catalog writes happen directly in TMForum, so EDC never
 * raises asset or contract definition events and the notifications are the only source.
 *
 * <p>Deduplication ({@code seenEvents}) is an in-process, best-effort cache: it does not protect
 * against duplicate audit records if this connector ever runs with more than one replica.
 *
 * <p>Product specifications are audited as assets and product offerings as contract definitions,
 * using the TMForum externalId as entity id. Event types and attribute names follow the catalog
 * audit logs of participant-edc-connector ({@code AssetCreated}, {@code catalog.asset.id}...); the
 * original TMForum event type is kept in {@code tmf.event.type}. Deletions are not covered: the
 * marketplace retires entities through lifecycleStatus instead of deleting them.
 */
public class TmfCatalogEventAuditor {

  static final String SOURCE_TMFORUM = "tmforum";
  static final String DOMAIN_ASSET = "asset";
  static final String DOMAIN_CONTRACT_DEFINITION = "contract_definition";
  static final String ACTION_CREATED = "created";
  static final String ACTION_UPDATED = "updated";
  static final String ACTION_STATE_CHANGED = "state_changed";

  static final String ATTR_ACTION = "audit.action";
  static final String ATTR_SOURCE = "audit.source";
  static final String ATTR_TMF_ID = "tmf.id";
  static final String ATTR_LIFECYCLE_STATUS = "tmf.lifecycle_status";
  static final String ATTR_TMF_SPECIFICATION_ID = "tmf.product_specification.id";
  static final String ATTR_TMF_EVENT_TYPE = "tmf.event.type";

  // shared with participant-edc-connector
  static final String ATTR_ASSET_ID = "catalog.asset.id";
  static final String ATTR_DEFINITION_ID = "catalog.definition.id";
  static final String ATTR_CONTRACT_POLICY_ID = "catalog.policy.id";

  static final String ATTR_ACCESS_POLICY_ID = "catalog.access.policy.id";

  // same keys as TMFEdcMapper, duplicated to keep this module independent of tmf-extension
  static final String TERM_NAME_CONTRACT_DEFINITION = "edc:contractDefinition";
  static final String CONTRACT_POLICY_KEY = "contractPolicy";
  static final String ACCESS_POLICY_KEY = "accessPolicy";
  static final String UID_KEY = "http://www.w3.org/ns/odrl/2/uid";
  // compacted forms of the policy id: the ODRL context maps "uid" to "@id"
  static final String COMPACT_UID_KEY = "uid";
  static final String JSON_LD_ID_KEY = "@id";
  static final String UPSTREAM_ADDRESS_KEY = "upstreamAddress";

  // TMF620 notification and entity fields
  private static final String FIELD_EVENT_TYPE = "eventType";
  private static final String FIELD_EVENT = "event";
  private static final String FIELD_EVENT_ID = "eventId";
  private static final String FIELD_EVENT_TIME = "eventTime";
  private static final String FIELD_ID = "id";
  private static final String FIELD_EXTERNAL_ID = "externalId";
  private static final String FIELD_LAST_UPDATE = "lastUpdate";
  private static final String FIELD_LIFECYCLE_STATUS = "lifecycleStatus";
  private static final String FIELD_PRODUCT_SPECIFICATION = "productSpecification";
  private static final String FIELD_PRODUCT_SPEC_CHARACTERISTIC = "productSpecCharacteristic";
  private static final String FIELD_PRODUCT_OFFERING_TERM = "productOfferingTerm";
  private static final String FIELD_NAME = "name";

  private static final Map<String, String> ENTITY_DOMAINS =
      Map.of("ProductSpecification", DOMAIN_ASSET, "ProductOffering", DOMAIN_CONTRACT_DEFINITION);

  // EDC event names for each domain and action, as emitted by participant-edc-connector. EDC has no
  // state change event, the closest name is used instead
  private static final Map<String, String> DOMAIN_EVENT_PREFIXES =
      Map.of(DOMAIN_ASSET, "Asset", DOMAIN_CONTRACT_DEFINITION, "ContractDefinition");

  private static final Map<String, String> ACTION_EVENT_SUFFIXES =
      Map.of(
          ACTION_CREATED,
          "Created",
          ACTION_UPDATED,
          "Updated",
          ACTION_STATE_CHANGED,
          "StateChanged");

  private static final Map<String, String> DOMAIN_ID_ATTRIBUTES =
      Map.of(DOMAIN_ASSET, ATTR_ASSET_ID, DOMAIN_CONTRACT_DEFINITION, ATTR_DEFINITION_ID);

  private static final List<Map.Entry<String, String>> SUFFIX_ACTIONS =
      List.of(
          Map.entry("AttributeValueChangeEvent", ACTION_UPDATED),
          Map.entry("StateChangeEvent", ACTION_STATE_CHANGED),
          Map.entry("CreateEvent", ACTION_CREATED));

  private final Logger otelLogger;
  private final Monitor monitor;
  private final Clock clock;
  private final Map<String, Boolean> seenEvents;
  private final OwnParticipantId ownParticipantId;

  /**
   * @param ownParticipantId id of this connector. The TMForum catalog is shared by every
   *     participant context, so it only resolves on a single-context runtime
   */
  public TmfCatalogEventAuditor(
      Logger otelLogger,
      Monitor monitor,
      Clock clock,
      int dedupCacheSize,
      OwnParticipantId ownParticipantId) {
    this.otelLogger = otelLogger;
    this.monitor = monitor;
    this.clock = clock;
    this.ownParticipantId = ownParticipantId;
    this.seenEvents =
        Collections.synchronizedMap(
            new LinkedHashMap<String, Boolean>(16, 0.75f, true) {
              @Override
              protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
                return size() > dedupCacheSize;
              }
            });
  }

  public void audit(Map<String, Object> notification) {
    var eventType = asString(notification.get(FIELD_EVENT_TYPE));
    var kind = EventKind.of(eventType);
    if (kind == null) {
      monitor.debug("Otel Audit: ignoring TMForum event " + eventType);
      return;
    }

    var entity = asMap(asMap(notification.get(FIELD_EVENT)).get(kind.payloadName()));
    var tmfId = asString(entity.get(FIELD_ID));
    if (tmfId == null) {
      monitor.warning("Otel Audit: TMForum event " + eventType + " without entity id");
      return;
    }
    if (!reachableViaDsp(kind.domain(), entity)) {
      monitor.debug(
          "Otel Audit: ignoring TMForum event "
              + eventType
              + " for "
              + tmfId
              + ", the entity is not usable through DSP");
      return;
    }

    // TMForum may deliver the same event more than once (retries, duplicated subscription).
    // Prefer the notification-level eventId (TMF620 Common notification schema); fall back to
    // entity lastUpdate, which TMF620 does not mandate, so a notification missing both is never
    // deduped (better a rare double-audit than silently dropping a real change).
    var eventId = asString(notification.get(FIELD_EVENT_ID));
    var lastUpdate = asString(entity.get(FIELD_LAST_UPDATE));
    var dedupKey =
        eventId != null
            ? "id:" + eventId
            : lastUpdate != null ? eventType + "|" + tmfId + "|" + lastUpdate : null;
    if (dedupKey != null && seenEvents.put(dedupKey, Boolean.TRUE) != null) {
      return;
    }

    var externalId = asString(entity.get(FIELD_EXTERNAL_ID));
    var edcEventType =
        DOMAIN_EVENT_PREFIXES.get(kind.domain()) + ACTION_EVENT_SUFFIXES.get(kind.action());
    var attributes =
        Attributes.builder()
            .put(ATTR_EVENT_TYPE, edcEventType)
            .put(ATTR_TMF_EVENT_TYPE, eventType)
            .put(ATTR_DOMAIN, kind.domain())
            .put(ATTR_ACTION, kind.action())
            .put(ATTR_SOURCE, SOURCE_TMFORUM)
            .put(ATTR_TMF_ID, tmfId);
    putIfPresent(attributes, DOMAIN_ID_ATTRIBUTES.get(kind.domain()), externalId);
    putIfPresent(attributes, ATTR_EVENT_ID, asString(notification.get(FIELD_EVENT_ID)));
    putIfPresent(attributes, ATTR_PARTICIPANT_ID, ownParticipantId.forContext(null));
    putIfPresent(attributes, ATTR_LIFECYCLE_STATUS, asString(entity.get(FIELD_LIFECYCLE_STATUS)));
    if (DOMAIN_CONTRACT_DEFINITION.equals(kind.domain())) {
      putIfPresent(
          attributes,
          ATTR_TMF_SPECIFICATION_ID,
          asString(asMap(entity.get(FIELD_PRODUCT_SPECIFICATION)).get(FIELD_ID)));
      contractDefinitionTerm(entity)
          .ifPresent(
              term -> {
                putIfPresent(
                    attributes, ATTR_CONTRACT_POLICY_ID, policyUid(term, CONTRACT_POLICY_KEY));
                putIfPresent(attributes, ATTR_ACCESS_POLICY_ID, policyUid(term, ACCESS_POLICY_KEY));
              });
    }

    otelLogger
        .logRecordBuilder()
        .setTimestamp(eventTime(notification))
        .setObservedTimestamp(clock.instant())
        .setSeverity(Severity.INFO)
        .setSeverityText(Severity.INFO.name())
        .setBody(BODY_PREFIX + edcEventType)
        .setAllAttributes(attributes.build())
        .emit();
  }

  private Instant eventTime(Map<String, Object> notification) {
    var value = asString(notification.get(FIELD_EVENT_TIME));
    if (value != null) {
      try {
        return Instant.parse(value);
      } catch (DateTimeParseException e) {
        monitor.debug("Otel Audit: unparseable TMForum eventTime " + value);
      }
    }
    return clock.instant();
  }

  /**
   * Whether TMFEdcMapper would expose the entity through DSP: a product specification needs an
   * {@code upstreamAddress} characteristic, a product offering a contract definition term with both
   * the contract and the access policy. Entities that never reach DSP are not audited.
   *
   * <p>As in TMFEdcMapper, only the presence of the policies is checked: the mapper JSON-LD expands
   * them, so the policy may arrive expanded or compacted.
   */
  private static boolean reachableViaDsp(String domain, Map<String, Object> entity) {
    if (DOMAIN_ASSET.equals(domain)) {
      return entity.get(FIELD_PRODUCT_SPEC_CHARACTERISTIC) instanceof List<?> characteristics
          && characteristics.stream()
              .map(TmfCatalogEventAuditor::asMap)
              .anyMatch(
                  characteristic -> UPSTREAM_ADDRESS_KEY.equals(characteristic.get(FIELD_ID)));
    }
    if (DOMAIN_CONTRACT_DEFINITION.equals(domain)) {
      return contractDefinitionTerm(entity)
          .filter(
              term -> term.get(CONTRACT_POLICY_KEY) != null && term.get(ACCESS_POLICY_KEY) != null)
          .isPresent();
    }
    return true;
  }

  private static Optional<Map<String, Object>> contractDefinitionTerm(
      Map<String, Object> offering) {
    if (!(offering.get(FIELD_PRODUCT_OFFERING_TERM) instanceof List<?> terms)) {
      return Optional.empty();
    }
    return terms.stream()
        .map(TmfCatalogEventAuditor::asMap)
        .filter(term -> TERM_NAME_CONTRACT_DEFINITION.equals(term.get(FIELD_NAME)))
        .findFirst();
  }

  /** Policy id, whether the policy is expanded or compacted; {@code null} when it has none. */
  private static String policyUid(Map<String, Object> term, String policyKey) {
    var policy = asMap(term.get(policyKey));
    return Stream.of(UID_KEY, COMPACT_UID_KEY, JSON_LD_ID_KEY)
        .map(key -> asString(policy.get(key)))
        .filter(Objects::nonNull)
        .findFirst()
        .orElse(null);
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> asMap(Object value) {
    return value instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
  }

  private static String asString(Object value) {
    return value instanceof String string ? string : null;
  }

  private static void putIfPresent(AttributesBuilder attributes, String key, String value) {
    if (value != null) {
      attributes.put(key, value);
    }
  }

  private record EventKind(String domain, String action, String payloadName) {

    static EventKind of(String eventType) {
      if (eventType == null) {
        return null;
      }
      for (var suffixAction : SUFFIX_ACTIONS) {
        if (eventType.endsWith(suffixAction.getKey())) {
          var entityType =
              eventType.substring(0, eventType.length() - suffixAction.getKey().length());
          var domain = ENTITY_DOMAINS.get(entityType);
          if (domain == null) {
            return null;
          }
          var payloadName = Character.toLowerCase(entityType.charAt(0)) + entityType.substring(1);
          return new EventKind(domain, suffixAction.getValue(), payloadName);
        }
      }
      return null;
    }
  }
}
