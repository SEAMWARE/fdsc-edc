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

import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.eclipse.edc.spi.system.configuration.Config;

/**
 * Settings of the OpenTelemetry core: whether telemetry is on, where the OTLP exporters send logs
 * and metrics, and which resource identifies them.
 *
 * <p>The {@code otel.*} keys are the standard OpenTelemetry variables as EDC exposes them, e.g.
 * {@code OTEL_EXPORTER_OTLP_ENDPOINT} is read as {@code otel.exporter.otlp.endpoint}. Blank values
 * are treated as not set.
 */
@EqualsAndHashCode
@ToString
public class OtelCoreConfig {

  /** Turns all OpenTelemetry extensions on. Telemetry is opt-in. */
  public static final String ENABLED_KEY = "edc.otel.enabled";

  /** {@code service.namespace} resource attribute. */
  public static final String SERVICE_NAMESPACE_KEY = "edc.otel.service.namespace";

  /** OTLP endpoint for logs, overrides the standard variables. */
  public static final String EDC_LOGS_ENDPOINT_KEY = "edc.otel.logs.endpoint";

  /** OTLP endpoint for metrics, overrides the standard variables. */
  public static final String EDC_METRICS_ENDPOINT_KEY = "edc.otel.metrics.endpoint";

  /** {@code OTEL_EXPORTER_OTLP_ENDPOINT}: base endpoint for all signals. */
  public static final String OTLP_ENDPOINT_KEY = "otel.exporter.otlp.endpoint";

  /** {@code OTEL_EXPORTER_OTLP_LOGS_ENDPOINT}. */
  public static final String OTLP_LOGS_ENDPOINT_KEY = "otel.exporter.otlp.logs.endpoint";

  /** {@code OTEL_EXPORTER_OTLP_METRICS_ENDPOINT}. */
  public static final String OTLP_METRICS_ENDPOINT_KEY = "otel.exporter.otlp.metrics.endpoint";

  /** {@code OTEL_EXPORTER_OTLP_PROTOCOL}: {@code http/protobuf} or {@code grpc}. */
  public static final String OTLP_PROTOCOL_KEY = "otel.exporter.otlp.protocol";

  /**
   * {@code OTEL_EXPORTER_OTLP_HEADERS}: {@code key=value,key=value} sent with every export, e.g. an
   * {@code Authorization} header. Values may be percent-encoded.
   */
  public static final String OTLP_HEADERS_KEY = "otel.exporter.otlp.headers";

  /** {@code OTEL_EXPORTER_OTLP_LOGS_HEADERS}: replaces the general headers for logs. */
  public static final String OTLP_LOGS_HEADERS_KEY = "otel.exporter.otlp.logs.headers";

  /** {@code OTEL_EXPORTER_OTLP_METRICS_HEADERS}: replaces the general headers for metrics. */
  public static final String OTLP_METRICS_HEADERS_KEY = "otel.exporter.otlp.metrics.headers";

  /**
   * {@code OTEL_EXPORTER_OTLP_CERTIFICATE}: path to the PEM certificates trusted to verify the
   * collector. Without it, the JVM truststore is used.
   */
  public static final String OTLP_CERTIFICATE_KEY = "otel.exporter.otlp.certificate";

  /** {@code OTEL_EXPORTER_OTLP_CLIENT_KEY}: path to the PEM private key for mTLS. */
  public static final String OTLP_CLIENT_KEY_KEY = "otel.exporter.otlp.client.key";

  /** {@code OTEL_EXPORTER_OTLP_CLIENT_CERTIFICATE}: path to the PEM client certificate for mTLS. */
  public static final String OTLP_CLIENT_CERTIFICATE_KEY = "otel.exporter.otlp.client.certificate";

  /** {@code OTEL_SERVICE_NAME}. */
  public static final String SERVICE_NAME_KEY = "otel.service.name";

  /** {@code OTEL_RESOURCE_ATTRIBUTES}: {@code key=value,key=value}. */
  public static final String RESOURCE_ATTRIBUTES_KEY = "otel.resource.attributes";

  /** Id of this connector, emitted as is (DID or not). */
  public static final String PARTICIPANT_ID_KEY = "edc.participant.id";

  static final boolean DEFAULT_ENABLED = false;
  static final String DEFAULT_OTLP_PROTOCOL = "http/protobuf";

  private boolean enabled = DEFAULT_ENABLED;
  private String serviceNamespace;
  private String edcLogsEndpoint;
  private String edcMetricsEndpoint;
  private String otlpEndpoint;
  private String otlpLogsEndpoint;
  private String otlpMetricsEndpoint;
  private String otlpProtocol = DEFAULT_OTLP_PROTOCOL;
  // headers usually carry credentials
  @ToString.Exclude private String otlpHeaders;
  @ToString.Exclude private String otlpLogsHeaders;
  @ToString.Exclude private String otlpMetricsHeaders;
  private String otlpCertificate;
  private String otlpClientKey;
  private String otlpClientCertificate;
  private String serviceName;
  private String resourceAttributes;
  private String participantId;

  public boolean isEnabled() {
    return enabled;
  }

  public String getServiceNamespace() {
    return serviceNamespace;
  }

  public String getEdcLogsEndpoint() {
    return edcLogsEndpoint;
  }

  public String getEdcMetricsEndpoint() {
    return edcMetricsEndpoint;
  }

  public String getOtlpEndpoint() {
    return otlpEndpoint;
  }

  public String getOtlpLogsEndpoint() {
    return otlpLogsEndpoint;
  }

  public String getOtlpMetricsEndpoint() {
    return otlpMetricsEndpoint;
  }

  public String getOtlpProtocol() {
    return otlpProtocol;
  }

  public String getOtlpHeaders() {
    return otlpHeaders;
  }

  public String getOtlpLogsHeaders() {
    return otlpLogsHeaders;
  }

  public String getOtlpMetricsHeaders() {
    return otlpMetricsHeaders;
  }

  public String getOtlpCertificate() {
    return otlpCertificate;
  }

  public String getOtlpClientKey() {
    return otlpClientKey;
  }

  public String getOtlpClientCertificate() {
    return otlpClientCertificate;
  }

  public String getServiceName() {
    return serviceName;
  }

  public String getResourceAttributes() {
    return resourceAttributes;
  }

  public String getParticipantId() {
    return participantId;
  }

  public static OtelCoreConfig fromConfig(Config config) {
    var builder = Builder.newInstance().enabled(config.getBoolean(ENABLED_KEY, DEFAULT_ENABLED));
    ConfigValues.string(config, SERVICE_NAMESPACE_KEY).ifPresent(builder::serviceNamespace);
    ConfigValues.string(config, EDC_LOGS_ENDPOINT_KEY).ifPresent(builder::edcLogsEndpoint);
    ConfigValues.string(config, EDC_METRICS_ENDPOINT_KEY).ifPresent(builder::edcMetricsEndpoint);
    ConfigValues.string(config, OTLP_ENDPOINT_KEY).ifPresent(builder::otlpEndpoint);
    ConfigValues.string(config, OTLP_LOGS_ENDPOINT_KEY).ifPresent(builder::otlpLogsEndpoint);
    ConfigValues.string(config, OTLP_METRICS_ENDPOINT_KEY).ifPresent(builder::otlpMetricsEndpoint);
    ConfigValues.string(config, OTLP_PROTOCOL_KEY).ifPresent(builder::otlpProtocol);
    ConfigValues.string(config, OTLP_HEADERS_KEY).ifPresent(builder::otlpHeaders);
    ConfigValues.string(config, OTLP_LOGS_HEADERS_KEY).ifPresent(builder::otlpLogsHeaders);
    ConfigValues.string(config, OTLP_METRICS_HEADERS_KEY).ifPresent(builder::otlpMetricsHeaders);
    ConfigValues.string(config, OTLP_CERTIFICATE_KEY).ifPresent(builder::otlpCertificate);
    ConfigValues.string(config, OTLP_CLIENT_KEY_KEY).ifPresent(builder::otlpClientKey);
    ConfigValues.string(config, OTLP_CLIENT_CERTIFICATE_KEY)
        .ifPresent(builder::otlpClientCertificate);
    ConfigValues.string(config, SERVICE_NAME_KEY).ifPresent(builder::serviceName);
    ConfigValues.string(config, RESOURCE_ATTRIBUTES_KEY).ifPresent(builder::resourceAttributes);
    ConfigValues.string(config, PARTICIPANT_ID_KEY).ifPresent(builder::participantId);
    return builder.build();
  }

  public static class Builder {
    private final OtelCoreConfig otelCoreConfig;

    private Builder(OtelCoreConfig otelCoreConfig) {
      this.otelCoreConfig = otelCoreConfig;
    }

    public static Builder newInstance() {
      return new Builder(new OtelCoreConfig());
    }

    public Builder enabled(boolean enabled) {
      otelCoreConfig.enabled = enabled;
      return this;
    }

    public Builder serviceNamespace(String serviceNamespace) {
      otelCoreConfig.serviceNamespace = serviceNamespace;
      return this;
    }

    public Builder edcLogsEndpoint(String edcLogsEndpoint) {
      otelCoreConfig.edcLogsEndpoint = edcLogsEndpoint;
      return this;
    }

    public Builder edcMetricsEndpoint(String edcMetricsEndpoint) {
      otelCoreConfig.edcMetricsEndpoint = edcMetricsEndpoint;
      return this;
    }

    public Builder otlpEndpoint(String otlpEndpoint) {
      otelCoreConfig.otlpEndpoint = otlpEndpoint;
      return this;
    }

    public Builder otlpLogsEndpoint(String otlpLogsEndpoint) {
      otelCoreConfig.otlpLogsEndpoint = otlpLogsEndpoint;
      return this;
    }

    public Builder otlpMetricsEndpoint(String otlpMetricsEndpoint) {
      otelCoreConfig.otlpMetricsEndpoint = otlpMetricsEndpoint;
      return this;
    }

    public Builder otlpProtocol(String otlpProtocol) {
      otelCoreConfig.otlpProtocol = otlpProtocol;
      return this;
    }

    public Builder otlpHeaders(String otlpHeaders) {
      otelCoreConfig.otlpHeaders = otlpHeaders;
      return this;
    }

    public Builder otlpLogsHeaders(String otlpLogsHeaders) {
      otelCoreConfig.otlpLogsHeaders = otlpLogsHeaders;
      return this;
    }

    public Builder otlpMetricsHeaders(String otlpMetricsHeaders) {
      otelCoreConfig.otlpMetricsHeaders = otlpMetricsHeaders;
      return this;
    }

    public Builder otlpCertificate(String otlpCertificate) {
      otelCoreConfig.otlpCertificate = otlpCertificate;
      return this;
    }

    public Builder otlpClientKey(String otlpClientKey) {
      otelCoreConfig.otlpClientKey = otlpClientKey;
      return this;
    }

    public Builder otlpClientCertificate(String otlpClientCertificate) {
      otelCoreConfig.otlpClientCertificate = otlpClientCertificate;
      return this;
    }

    public Builder serviceName(String serviceName) {
      otelCoreConfig.serviceName = serviceName;
      return this;
    }

    public Builder resourceAttributes(String resourceAttributes) {
      otelCoreConfig.resourceAttributes = resourceAttributes;
      return this;
    }

    public Builder participantId(String participantId) {
      otelCoreConfig.participantId = participantId;
      return this;
    }

    /**
     * An unsupported protocol is not rejected here: {@link OtlpExportConfig} falls back to the
     * default one, so a wrong value never stops the connector.
     */
    public OtelCoreConfig build() {
      return otelCoreConfig;
    }
  }
}
