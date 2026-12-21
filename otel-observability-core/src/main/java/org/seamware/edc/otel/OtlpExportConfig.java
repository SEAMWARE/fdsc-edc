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

import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.sdk.resources.Resource;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Where and how the OTLP exporters send logs and metrics, and which resource identifies them.
 *
 * <p>Explicit EDC settings win over the standard OpenTelemetry variables ({@code
 * OTEL_EXPORTER_OTLP_*}, {@code OTEL_SERVICE_NAME}, {@code OTEL_RESOURCE_ATTRIBUTES}), which win
 * over the defaults. A deployment configured only with the standard variables therefore works
 * without any EDC-specific setting.
 */
public record OtlpExportConfig(
    Protocol protocol,
    String logsEndpoint,
    String metricsEndpoint,
    Map<String, String> logsHeaders,
    Map<String, String> metricsHeaders,
    Tls tls) {

  /**
   * PEM files securing the connection to the collector, each {@code null} when not set.
   *
   * @param certificate certificates trusted to verify the collector; the JVM truststore otherwise
   * @param clientKey private key presented for mTLS, set together with {@code clientCertificate}
   * @param clientCertificate certificate presented for mTLS
   */
  public record Tls(String certificate, String clientKey, String clientCertificate) {
    public static final Tls NONE = new Tls(null, null, null);
  }

  /** OTLP transport, as named by {@code OTEL_EXPORTER_OTLP_PROTOCOL}. */
  public enum Protocol {
    HTTP_PROTOBUF,
    GRPC
  }

  static final String DEFAULT_HTTP_ENDPOINT = "http://otel-collector:4318";
  static final String DEFAULT_GRPC_ENDPOINT = "http://otel-collector:4317";
  static final String DEFAULT_SERVICE_NAME = "fdsc-edc";
  static final AttributeKey<String> SERVICE_NAME = AttributeKey.stringKey("service.name");
  static final AttributeKey<String> SERVICE_NAMESPACE = AttributeKey.stringKey("service.namespace");
  static final AttributeKey<String> SERVICE_INSTANCE_ID =
      AttributeKey.stringKey("service.instance.id");
  static final AttributeKey<String> DATASPACE_PARTICIPANT_ID =
      AttributeKey.stringKey("dataspace.participant.id");

  private static final String PROTOCOL_HTTP_PROTOBUF = "http/protobuf";
  private static final String PROTOCOL_GRPC = "grpc";
  private static final String LOGS_PATH = "/v1/logs";
  private static final String METRICS_PATH = "/v1/metrics";

  /**
   * Resolves the exporter configuration.
   *
   * @param protocol {@code OTEL_EXPORTER_OTLP_PROTOCOL}: {@code http_protobuf} (default) or {@code
   *     grpc}
   * @param endpoint {@code OTEL_EXPORTER_OTLP_ENDPOINT}: base endpoint shared by all signals. With
   *     http/protobuf the signal path ({@code /v1/logs}, {@code /v1/metrics}) is appended
   * @param logsEndpoint {@code OTEL_EXPORTER_OTLP_LOGS_ENDPOINT}, used as is
   * @param metricsEndpoint {@code OTEL_EXPORTER_OTLP_METRICS_ENDPOINT}, used as is
   * @param edcLogsEndpoint {@code edc.otel.logs.endpoint}, used as is
   * @param edcMetricsEndpoint {@code edc.otel.metrics.endpoint}, used as is
   */
  public static OtlpExportConfig resolve(
      String protocol,
      String endpoint,
      String logsEndpoint,
      String metricsEndpoint,
      String edcLogsEndpoint,
      String edcMetricsEndpoint) {
    var resolvedProtocol = parseProtocol(protocol);
    var baseEndpoint =
        isBlank(endpoint)
            ? (resolvedProtocol == Protocol.GRPC ? DEFAULT_GRPC_ENDPOINT : DEFAULT_HTTP_ENDPOINT)
            : endpoint.trim().replaceAll("/+$", "");
    return new OtlpExportConfig(
        resolvedProtocol,
        firstNonBlank(
            edcLogsEndpoint,
            logsEndpoint,
            signalEndpoint(baseEndpoint, resolvedProtocol, LOGS_PATH)),
        firstNonBlank(
            edcMetricsEndpoint,
            metricsEndpoint,
            signalEndpoint(baseEndpoint, resolvedProtocol, METRICS_PATH)),
        Map.of(),
        Map.of(),
        Tls.NONE);
  }

  /**
   * Adds the headers and the TLS files. As in the OpenTelemetry SDK, a signal-specific header
   * setting replaces the general one instead of being merged with it.
   *
   * @param headers {@code OTEL_EXPORTER_OTLP_HEADERS}
   * @param logsHeaders {@code OTEL_EXPORTER_OTLP_LOGS_HEADERS}
   * @param metricsHeaders {@code OTEL_EXPORTER_OTLP_METRICS_HEADERS}
   * @param tls PEM files from {@code OTEL_EXPORTER_OTLP_CERTIFICATE}, {@code
   *     OTEL_EXPORTER_OTLP_CLIENT_KEY} and {@code OTEL_EXPORTER_OTLP_CLIENT_CERTIFICATE}
   * @throws IllegalArgumentException when only one of the client key and certificate is set
   */
  public OtlpExportConfig withSecurity(
      String headers, String logsHeaders, String metricsHeaders, Tls tls) {
    if ((tls.clientKey() == null) != (tls.clientCertificate() == null)) {
      throw new IllegalArgumentException(
          OtelCoreConfig.OTLP_CLIENT_KEY_KEY
              + " and "
              + OtelCoreConfig.OTLP_CLIENT_CERTIFICATE_KEY
              + " must be set together");
    }
    return new OtlpExportConfig(
        protocol,
        logsEndpoint,
        metricsEndpoint,
        parseHeaders(isBlank(logsHeaders) ? headers : logsHeaders),
        parseHeaders(isBlank(metricsHeaders) ? headers : metricsHeaders),
        tls);
  }

  /** Header values usually carry credentials, so only their names are printed. */
  @Override
  public String toString() {
    return String.format(
        "OtlpExportConfig[protocol=%s, logsEndpoint=%s, metricsEndpoint=%s, logsHeaders=%s,"
            + " metricsHeaders=%s, tls=%s]",
        protocol,
        logsEndpoint,
        metricsEndpoint,
        logsHeaders.keySet(),
        metricsHeaders.keySet(),
        tls);
  }

  /**
   * Parses {@code key=value,key=value}. Values are percent-decoded as the OpenTelemetry
   * specification requires; a literal {@code +} is kept, so base64 credentials survive.
   */
  static Map<String, String> parseHeaders(String headers) {
    var parsed = new LinkedHashMap<String, String>();
    if (isBlank(headers)) {
      return Map.of();
    }
    Arrays.stream(headers.split(","))
        .map(pair -> pair.split("=", 2))
        .filter(pair -> pair.length == 2 && !pair[0].isBlank())
        .forEach(
            pair ->
                parsed.put(
                    pair[0].trim(),
                    URLDecoder.decode(pair[1].trim().replace("+", "%2B"), StandardCharsets.UTF_8)));
    return Collections.unmodifiableMap(parsed);
  }

  /**
   * Builds the resource attached to every log record and metric.
   *
   * @param serviceName {@code OTEL_SERVICE_NAME}, takes precedence over a {@code service.name}
   *     entry in {@code resourceAttributes}
   * @param resourceAttributes {@code OTEL_RESOURCE_ATTRIBUTES}: comma separated {@code key=value}
   *     pairs
   */
  public static Resource resource(String serviceName, String resourceAttributes) {
    return resource(serviceName, resourceAttributes, null, null, null);
  }

  /**
   * Builds the resource attached to every log record and metric, with defaults for the attributes
   * that identify the connector. The defaults only fill in what {@code resourceAttributes} does not
   * set, and are omitted when blank.
   *
   * @param serviceNamespace {@code edc.otel.service.namespace}
   * @param serviceInstanceId EDC runtime id
   * @param participantId {@code edc.participant.id}, as {@code dataspace.participant.id}
   */
  public static Resource resource(
      String serviceName,
      String resourceAttributes,
      String serviceNamespace,
      String serviceInstanceId,
      String participantId) {
    var parsed = parseResourceAttributes(resourceAttributes);
    if (!isBlank(serviceName)) {
      parsed.put(SERVICE_NAME.getKey(), serviceName.trim());
    }
    parsed.putIfAbsent(SERVICE_NAME.getKey(), DEFAULT_SERVICE_NAME);
    putDefault(parsed, SERVICE_NAMESPACE, serviceNamespace);
    putDefault(parsed, SERVICE_INSTANCE_ID, serviceInstanceId);
    putDefault(parsed, DATASPACE_PARTICIPANT_ID, participantId);

    var attributes = Attributes.builder();
    parsed.forEach(attributes::put);
    return Resource.getDefault().merge(Resource.create(attributes.build()));
  }

  static Protocol parseProtocol(String protocol) {
    if (isBlank(protocol) || PROTOCOL_HTTP_PROTOBUF.equals(protocol.trim())) {
      return Protocol.HTTP_PROTOBUF;
    }
    if (PROTOCOL_GRPC.equals(protocol.trim())) {
      return Protocol.GRPC;
    }
    throw new IllegalArgumentException(
        "Unsupported OTLP protocol '"
            + protocol
            + "', expected '"
            + PROTOCOL_GRPC
            + "' or '"
            + PROTOCOL_HTTP_PROTOBUF
            + "'");
  }

  static Map<String, String> parseResourceAttributes(String resourceAttributes) {
    var parsed = new LinkedHashMap<String, String>();
    if (isBlank(resourceAttributes)) {
      return parsed;
    }
    Arrays.stream(resourceAttributes.split(","))
        .map(pair -> pair.split("=", 2))
        .filter(pair -> pair.length == 2 && !pair[0].isBlank())
        .forEach(pair -> parsed.put(pair[0].trim(), pair[1].trim()));
    return parsed;
  }

  private static void putDefault(
      Map<String, String> attributes, AttributeKey<String> key, String value) {
    if (!isBlank(value)) {
      attributes.putIfAbsent(key.getKey(), value.trim());
    }
  }

  private static String signalEndpoint(String baseEndpoint, Protocol protocol, String path) {
    // gRPC routes by service name, only OTLP/HTTP uses a path per signal
    return protocol == Protocol.GRPC ? baseEndpoint : baseEndpoint + path;
  }

  private static String firstNonBlank(String... values) {
    return Arrays.stream(values).filter(value -> !isBlank(value)).findFirst().orElseThrow();
  }

  private static boolean isBlank(String value) {
    return value == null || value.isBlank();
  }
}
