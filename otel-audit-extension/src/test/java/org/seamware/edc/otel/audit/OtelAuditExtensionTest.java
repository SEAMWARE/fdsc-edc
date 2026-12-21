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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.opentelemetry.api.logs.Logger;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import okhttp3.OkHttpClient;
import org.eclipse.edc.spi.event.EventRouter;
import org.eclipse.edc.spi.monitor.Monitor;
import org.eclipse.edc.spi.system.ServiceExtensionContext;
import org.eclipse.edc.spi.system.configuration.ConfigFactory;
import org.eclipse.edc.spi.types.TypeManager;
import org.eclipse.edc.web.spi.WebService;
import org.eclipse.edc.web.spi.configuration.PortMappingRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/** Checks when the catalog audit registers the TMForum callback endpoint. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
public class OtelAuditExtensionTest {

  private static final String TMF_ENABLED = "tmfExtension.enabled";
  private static final String TMF_CATALOG_API = "tmfExtension.productCatalogApi";
  private static final String HOSTNAME = "edc.hostname";

  private static final String SECRET = "s3cr3t";
  private static final String CATALOG_API =
      "http://tmforum:8080/tmf-api/productCatalogManagement/v4";

  @Mock private EventRouter eventRouter;
  @Mock private Logger otelLogger;
  @Mock private Clock clock;
  @Mock private OkHttpClient okHttpClient;
  @Mock private TypeManager typeManager;
  @Mock private WebService webService;
  @Mock private PortMappingRegistry portMappingRegistry;
  @Mock private ServiceExtensionContext context;
  @Mock private Monitor monitor;

  @InjectMocks private OtelAuditExtension extension;

  @BeforeEach
  void setUp() {
    when(context.getMonitor()).thenReturn(monitor);
  }

  @Test
  void catalogAuditIsSkippedWithoutAReachableCallback() {
    givenConfig(
        Map.of("tmfExtension.enabled", "true", "tmfExtension.productCatalogApi", CATALOG_API));

    extension.initialize(context);

    verify(portMappingRegistry, never()).register(any());
    verify(webService, never()).registerResource(anyString(), any());
    verify(monitor).warning(contains("catalog audit skipped"));
  }

  @Test
  void callbackIsBuiltFromTheHostname() {
    givenConfig(
        Map.of(
            "tmfExtension.enabled",
            "true",
            "tmfExtension.productCatalogApi",
            CATALOG_API,
            "edc.hostname",
            "fdsc-edc"));

    extension.initialize(context);

    verify(webService).registerResource(eq("tmfevents"), any(TmfCatalogEventController.class));
    verify(monitor).info(contains("callback http://fdsc-edc:8688/tmf-events"));
    verify(monitor, never()).info(contains(SECRET));
  }

  @Test
  void explicitCallbackUrlDoesNotNeedTheHostname() {
    givenConfig(
        Map.of(
            "tmfExtension.enabled",
            "true",
            "tmfExtension.productCatalogApi",
            CATALOG_API,
            OtelAuditConfig.CATALOG_CALLBACK_URL_KEY,
            "http://edc.example:8688/tmf-events"));

    extension.initialize(context);

    verify(webService).registerResource(eq("tmfevents"), any(TmfCatalogEventController.class));
    verify(monitor).info(contains("callback http://edc.example:8688/tmf-events"));
  }

  @Test
  void catalogAuditIsSkippedWithoutASecret() {
    var settings =
        new HashMap<>(
            Map.of(TMF_ENABLED, "true", TMF_CATALOG_API, CATALOG_API, HOSTNAME, "fdsc-edc"));
    settings.put("edc.otel.enabled", "true");
    when(context.getConfig()).thenReturn(ConfigFactory.fromMap(settings));

    extension.initialize(context);

    verify(portMappingRegistry, never()).register(any());
    verify(webService, never()).registerResource(anyString(), any());
    verify(monitor).warning(contains("edc.otel.audit.catalog.secret"));
  }

  @Test
  void nothingIsRegisteredWhenTelemetryIsDisabled() {
    when(context.getConfig())
        .thenReturn(
            ConfigFactory.fromMap(
                Map.of(TMF_ENABLED, "true", TMF_CATALOG_API, CATALOG_API, HOSTNAME, "fdsc-edc")));

    extension.initialize(context);

    verify(eventRouter, never()).register(any(), any());
    verify(portMappingRegistry, never()).register(any());
    verify(webService, never()).registerResource(anyString(), any());
  }

  @Test
  void secretIsAppendedAsQueryParameter() {
    assertEquals(
        "http://edc:8688/tmf-events?secret=a%2Bb%26c",
        OtelAuditExtension.withSecret("http://edc:8688/tmf-events", "a+b&c"));
    assertEquals(
        "http://edc:8688/tmf-events?x=1&secret=s",
        OtelAuditExtension.withSecret("http://edc:8688/tmf-events?x=1", "s"));
  }

  /** Telemetry is opt-in, so every catalog test enables it, with a callback secret. */
  private void givenConfig(Map<String, String> settings) {
    var withTelemetry = new HashMap<>(settings);
    withTelemetry.put("edc.otel.enabled", "true");
    withTelemetry.put(OtelAuditConfig.CATALOG_SECRET_KEY, SECRET);
    when(context.getConfig()).thenReturn(ConfigFactory.fromMap(withTelemetry));
  }
}
