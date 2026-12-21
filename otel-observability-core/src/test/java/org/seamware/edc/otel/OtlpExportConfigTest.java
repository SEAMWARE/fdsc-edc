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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.opentelemetry.api.common.AttributeKey;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.seamware.edc.otel.OtlpExportConfig.Protocol;

public class OtlpExportConfigTest {

  @Test
  void defaultsToHttpCollector() {
    var config = OtlpExportConfig.resolve(null, null, null, null, null, null);

    assertEquals(Protocol.HTTP_PROTOBUF, config.protocol());
    assertEquals("http://otel-collector:4318/v1/logs", config.logsEndpoint());
    assertEquals("http://otel-collector:4318/v1/metrics", config.metricsEndpoint());
  }

  @Test
  void defaultsToGrpcCollectorWhenOnlyProtocolIsSet() {
    var config = OtlpExportConfig.resolve("grpc", null, null, null, null, null);

    assertEquals(Protocol.GRPC, config.protocol());
    assertEquals("http://otel-collector:4317", config.logsEndpoint());
    assertEquals("http://otel-collector:4317", config.metricsEndpoint());
  }

  @Test
  void httpBaseEndpointGetsSignalPaths() {
    var config =
        OtlpExportConfig.resolve(
            "http/protobuf", "http://collector.monitoring:4318/", null, null, null, null);

    assertEquals("http://collector.monitoring:4318/v1/logs", config.logsEndpoint());
    assertEquals("http://collector.monitoring:4318/v1/metrics", config.metricsEndpoint());
  }

  @Test
  void grpcBaseEndpointIsUsedAsIs() {
    var config =
        OtlpExportConfig.resolve(
            "grpc", "http://collector.monitoring:4317", null, null, null, null);

    assertEquals("http://collector.monitoring:4317", config.logsEndpoint());
    assertEquals("http://collector.monitoring:4317", config.metricsEndpoint());
  }

  @Test
  void signalEndpointOverrideTheBaseEndpoint() {
    var config =
        OtlpExportConfig.resolve(
            null,
            "http://collector:4318",
            "http://logs-collector:4318/custom/logs",
            "http://metrics-collector:4318/custom/metrics",
            null,
            null);

    assertEquals("http://logs-collector:4318/custom/logs", config.logsEndpoint());
    assertEquals("http://metrics-collector:4318/custom/metrics", config.metricsEndpoint());
  }

  @Test
  void edcSettingsOverrideTheStandardVariables() {
    var config =
        OtlpExportConfig.resolve(
            null,
            "http://collector:4318",
            "http://logs-collector:4318/v1/logs",
            null,
            "http://edc-logs:4318/v1/logs",
            "http://edc-metrics:4318/v1/metrics");

    assertEquals("http://edc-logs:4318/v1/logs", config.logsEndpoint());
    assertEquals("http://edc-metrics:4318/v1/metrics", config.metricsEndpoint());
  }

  @Test
  void unknownProtocolIsRejected() {
    assertThrows(
        IllegalArgumentException.class,
        () -> OtlpExportConfig.resolve("http/json", null, null, null, null, null));
  }

  @Test
  void serviceNameDefaultsWhenNotConfigured() {
    var resource = OtlpExportConfig.resource(null, null);

    assertEquals(
        OtlpExportConfig.DEFAULT_SERVICE_NAME,
        resource.getAttribute(OtlpExportConfig.SERVICE_NAME));
  }

  @Test
  void serviceNameTakesPrecedenceOverResourceAttributes() {
    var resource =
        OtlpExportConfig.resource(
            "fdsc-edc-controlplane", "service.name=ignored, deployment.environment = prod");

    assertEquals("fdsc-edc-controlplane", resource.getAttribute(OtlpExportConfig.SERVICE_NAME));
    assertEquals("prod", resource.getAttribute(AttributeKey.stringKey("deployment.environment")));
  }

  @Test
  void serviceNameIsTakenFromResourceAttribute() {
    var resource = OtlpExportConfig.resource(" ", "service.name=from-attributes,broken,=empty-key");

    assertEquals("from-attributes", resource.getAttribute(OtlpExportConfig.SERVICE_NAME));
  }

  @Test
  void connectorIdentityIsAddedAsDefaults() {
    var resource =
        OtlpExportConfig.resource(null, null, "deploytour", "runtime-1", "urn:connector:fdsc-edc");

    assertEquals(
        OtlpExportConfig.DEFAULT_SERVICE_NAME,
        resource.getAttribute(OtlpExportConfig.SERVICE_NAME));
    assertEquals("deploytour", resource.getAttribute(OtlpExportConfig.SERVICE_NAMESPACE));
    assertEquals("runtime-1", resource.getAttribute(OtlpExportConfig.SERVICE_INSTANCE_ID));
    assertEquals(
        "urn:connector:fdsc-edc", resource.getAttribute(OtlpExportConfig.DATASPACE_PARTICIPANT_ID));
  }

  @Test
  void resourceAttributesTakePrecedenceOverIdentityDefaults() {
    var resource =
        OtlpExportConfig.resource(
            null,
            "service.namespace=from-env,service.instance.id=pod-7,dataspace.participant.id=did:web:x",
            "deploytour",
            "runtime-1",
            "urn:connector:fdsc-edc");

    assertEquals("from-env", resource.getAttribute(OtlpExportConfig.SERVICE_NAMESPACE));
    assertEquals("pod-7", resource.getAttribute(OtlpExportConfig.SERVICE_INSTANCE_ID));
    assertEquals("did:web:x", resource.getAttribute(OtlpExportConfig.DATASPACE_PARTICIPANT_ID));
  }

  @Test
  void blankIdentityDefaultsAreOmitted() {
    var resource = OtlpExportConfig.resource(null, null, " ", null, "");

    assertNull(resource.getAttribute(OtlpExportConfig.SERVICE_NAMESPACE));
    assertNull(resource.getAttribute(OtlpExportConfig.SERVICE_INSTANCE_ID));
    assertNull(resource.getAttribute(OtlpExportConfig.DATASPACE_PARTICIPANT_ID));
  }

  @Test
  void noHeadersOrTlsByDefault() {
    var config = OtlpExportConfig.resolve(null, null, null, null, null, null);

    assertEquals(Map.of(), config.logsHeaders());
    assertEquals(Map.of(), config.metricsHeaders());
    assertEquals(OtlpExportConfig.Tls.NONE, config.tls());
  }

  @Test
  void generalHeadersApplyToBothSignals() {
    var config =
        OtlpExportConfig.resolve(null, null, null, null, null, null)
            .withSecurity(
                "Authorization=Bearer%20abc, X-Tenant=dataspace-a",
                null, null, OtlpExportConfig.Tls.NONE);

    var expected = Map.of("Authorization", "Bearer abc", "X-Tenant", "dataspace-a");
    assertEquals(expected, config.logsHeaders());
    assertEquals(expected, config.metricsHeaders());
  }

  @Test
  void signalHeadersReplaceTheGeneralOnes() {
    var config =
        OtlpExportConfig.resolve(null, null, null, null, null, null)
            .withSecurity("X-General=1", "X-Logs=2", null, OtlpExportConfig.Tls.NONE);

    assertEquals(Map.of("X-Logs", "2"), config.logsHeaders());
    assertEquals(Map.of("X-General", "1"), config.metricsHeaders());
  }

  @Test
  void base64HeaderValuesKeepTheirPlusAndEquals() {
    assertEquals(
        Map.of("Authorization", "Basic dXNlcjpw+YXNz=="),
        OtlpExportConfig.parseHeaders("Authorization=Basic%20dXNlcjpw+YXNz=="));
  }

  @Test
  void malformedHeaderEntriesAreIgnored() {
    assertEquals(Map.of("a", "1"), OtlpExportConfig.parseHeaders("a=1,novalue,=orphan,"));
  }

  @Test
  void clientKeyNeedsTheClientCertificate() {
    var config = OtlpExportConfig.resolve(null, null, null, null, null, null);

    assertThrows(
        IllegalArgumentException.class,
        () ->
            config.withSecurity(
                null, null, null, new OtlpExportConfig.Tls(null, "/tls/client.key", null)));
  }

  @Test
  void headerValuesAreNotPrinted() {
    var config =
        OtlpExportConfig.resolve(null, null, null, null, null, null)
            .withSecurity("Authorization=secret-token", null, null, OtlpExportConfig.Tls.NONE);

    assertFalse(config.toString().contains("secret-token"));
  }
}
