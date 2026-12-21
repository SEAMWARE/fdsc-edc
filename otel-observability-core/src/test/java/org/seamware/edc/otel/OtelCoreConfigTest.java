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

import java.io.IOException;
import java.util.Properties;
import java.util.stream.Stream;
import org.eclipse.edc.spi.system.configuration.Config;
import org.eclipse.edc.spi.system.configuration.ConfigFactory;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

public class OtelCoreConfigTest {

  @ParameterizedTest(name = "Config from {0}")
  @MethodSource("getValidConfig")
  public void testValidConfig(String testFile, OtelCoreConfig expectedConfig) throws IOException {
    assertEquals(
        expectedConfig,
        OtelCoreConfig.fromConfig(fromFile(testFile)),
        "The config should have successfully been read.");
  }

  private static Stream<Arguments> getValidConfig() {
    return Stream.of(
        Arguments.of(
            "valid/1.properties",
            OtelCoreConfig.Builder.newInstance()
                .enabled(false)
                .otlpProtocol("http/protobuf")
                .build()),
        Arguments.of(
            "valid/2.properties",
            OtelCoreConfig.Builder.newInstance()
                .enabled(true)
                .serviceNamespace("dataspace-a")
                .edcLogsEndpoint("http://logs:4318/v1/logs")
                .edcMetricsEndpoint("http://metrics:4318/v1/metrics")
                .otlpEndpoint("http://otel-collector:4317")
                .otlpLogsEndpoint("http://otlp-logs:4318/v1/logs")
                .otlpMetricsEndpoint("http://otlp-metrics:4318/v1/metrics")
                .otlpProtocol("grpc")
                .otlpHeaders("Authorization=Bearer%20abc")
                .otlpLogsHeaders("X-Logs=1")
                .otlpMetricsHeaders("X-Metrics=1")
                .otlpCertificate("/tls/ca.pem")
                .otlpClientKey("/tls/client.key")
                .otlpClientCertificate("/tls/client.pem")
                .serviceName("fdsc-edc-provider")
                .resourceAttributes("deployment.environment=prod")
                .participantId("did:web:provider.example")
                .build()),
        Arguments.of(
            "valid/3.properties",
            OtelCoreConfig.Builder.newInstance()
                .enabled(true)
                .otlpEndpoint("http://otel-collector:4318")
                .otlpProtocol("http/protobuf")
                .participantId("did:web:provider.example")
                .build()));
  }

  static Config fromFile(String file) throws IOException {
    Properties properties = new Properties();
    properties.load(OtelCoreConfigTest.class.getClassLoader().getResourceAsStream(file));
    return ConfigFactory.fromProperties(properties);
  }
}
