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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.sun.net.httpserver.HttpServer;
import io.opentelemetry.api.logs.Logger;
import io.opentelemetry.api.metrics.Meter;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.eclipse.edc.spi.monitor.Monitor;
import org.eclipse.edc.spi.system.ServiceExtensionContext;
import org.eclipse.edc.spi.system.configuration.ConfigFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;

public class OtelCoreExtensionTest {

  @Test
  void disabledTelemetryRegistersNoopInstancesAndExportsNothing() {
    var context = mock(ServiceExtensionContext.class);
    var monitor = mock(Monitor.class);
    when(context.getMonitor()).thenReturn(monitor);
    when(context.getConfig())
        .thenReturn(ConfigFactory.fromMap(Map.of(OtelCoreConfig.ENABLED_KEY, "false")));
    var extension = new OtelCoreExtension();

    extension.initialize(context);

    verify(context).registerService(eq(Logger.class), any(Logger.class));
    verify(context).registerService(eq(Meter.class), any(Meter.class));
    verify(monitor).info(contains("disabled via " + OtelCoreExtension.ENABLED_SETTING));
    assertDoesNotThrow(extension::shutdown);
  }

  @ParameterizedTest
  @CsvSource({",false", "false,false", "true,true"})
  void telemetryIsOptIn(String value, boolean expected) {
    var settings = value == null ? Map.<String, String>of() : Map.of("edc.otel.enabled", value);

    assertEquals(expected, OtelCoreExtension.isEnabled(ConfigFactory.fromMap(settings)));
  }

  @Test
  void exportersAcceptHeadersAndATrustedCertificate() throws Exception {
    var context = mock(ServiceExtensionContext.class);
    var monitor = mock(Monitor.class);
    when(context.getMonitor()).thenReturn(monitor);
    when(context.getConfig())
        .thenReturn(
            ConfigFactory.fromMap(
                Map.of(
                    OtelCoreConfig.ENABLED_KEY,
                    "true",
                    OtelCoreConfig.OTLP_ENDPOINT_KEY,
                    "https://otel-collector:4318",
                    OtelCoreConfig.OTLP_HEADERS_KEY,
                    "Authorization=Bearer%20abc",
                    OtelCoreConfig.OTLP_CERTIFICATE_KEY,
                    testCertificate())));
    var extension = new OtelCoreExtension();

    extension.initialize(context);

    verify(monitor).info(contains("Otel Core Extension initialized successfully"));
    verify(monitor, never()).severe(anyString());
    extension.shutdown();
  }

  @Test
  void unreadableCertificateDisablesTelemetryInsteadOfFailing() {
    var context = mock(ServiceExtensionContext.class);
    var monitor = mock(Monitor.class);
    when(context.getMonitor()).thenReturn(monitor);
    when(context.getConfig())
        .thenReturn(
            ConfigFactory.fromMap(
                Map.of(
                    OtelCoreConfig.ENABLED_KEY,
                    "true",
                    OtelCoreConfig.OTLP_CERTIFICATE_KEY,
                    "/does/not/exist.pem")));
    var extension = new OtelCoreExtension();

    assertDoesNotThrow(() -> extension.initialize(context));

    verify(monitor).severe(contains("invalid OTLP exporter configuration"));
    verify(context).registerService(eq(Logger.class), any(Logger.class));
    verify(context).registerService(eq(Meter.class), any(Meter.class));
    assertDoesNotThrow(extension::shutdown);
  }

  @Test
  void headersAreSentToTheCollector() throws Exception {
    var received = new ConcurrentHashMap<String, String>();
    var collector = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    collector.createContext(
        "/",
        exchange -> {
          received.put(
              exchange.getRequestURI().getPath(),
              exchange.getRequestHeaders().getFirst("Authorization"));
          exchange.getRequestBody().readAllBytes();
          exchange.sendResponseHeaders(200, -1);
          exchange.close();
        });
    collector.start();
    try {
      var context = mock(ServiceExtensionContext.class);
      when(context.getMonitor()).thenReturn(mock(Monitor.class));
      when(context.getConfig())
          .thenReturn(
              ConfigFactory.fromMap(
                  Map.of(
                      OtelCoreConfig.ENABLED_KEY,
                      "true",
                      OtelCoreConfig.OTLP_ENDPOINT_KEY,
                      "http://127.0.0.1:" + collector.getAddress().getPort(),
                      OtelCoreConfig.OTLP_HEADERS_KEY,
                      "Authorization=Bearer%20abc")));
      var extension = new OtelCoreExtension();
      extension.initialize(context);
      var logger = ArgumentCaptor.forClass(Logger.class);
      verify(context).registerService(eq(Logger.class), logger.capture());

      logger.getValue().logRecordBuilder().setBody("audit").emit();
      // shutdown exports the last batch and waits for it
      extension.shutdown();

      assertEquals("Bearer abc", received.get("/v1/logs"));
    } finally {
      collector.stop(0);
    }
  }

  private static String testCertificate() throws Exception {
    return Path.of(
            OtelCoreExtensionTest.class.getClassLoader().getResource("tls/test-ca.pem").toURI())
        .toString();
  }
}
