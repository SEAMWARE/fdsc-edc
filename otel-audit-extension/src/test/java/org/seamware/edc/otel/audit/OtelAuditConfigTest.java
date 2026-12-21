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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.util.Properties;
import java.util.stream.Stream;
import org.eclipse.edc.spi.system.configuration.Config;
import org.eclipse.edc.spi.system.configuration.ConfigFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

public class OtelAuditConfigTest {

  @ParameterizedTest(name = "Config from {0}")
  @MethodSource("getInvalidConfig")
  public void testInvalidConfig(String testFile, String expectedMessage) throws IOException {
    Config testConfig = fromFile(testFile);
    var e =
        assertThrows(IllegalArgumentException.class, () -> OtelAuditConfig.fromConfig(testConfig));
    assertEquals(expectedMessage, e.getMessage());
  }

  private static Stream<Arguments> getInvalidConfig() {
    return Stream.of(
        Arguments.of(
            "invalid/audit/1.properties",
            "edc.otel.audit.agreement-cache.size must be a positive number, got -1."),
        Arguments.of(
            "invalid/audit/2.properties",
            "edc.otel.audit.catalog.retry-interval must be a positive number, got 0."),
        Arguments.of(
            "invalid/audit/3.properties",
            "web.http.tmfevents.port must be a valid port, got 70000."),
        Arguments.of(
            "invalid/audit/4.properties",
            "edc.otel.audit.catalog.dedup-cache.size must be a number, got 'ten'."));
  }

  @ParameterizedTest(name = "Config from {0}")
  @MethodSource("getValidConfig")
  public void testValidConfig(String testFile, OtelAuditConfig expectedConfig) throws IOException {
    assertEquals(
        expectedConfig,
        OtelAuditConfig.fromConfig(fromFile(testFile)),
        "The config should have successfully been read.");
  }

  private static Stream<Arguments> getValidConfig() {
    return Stream.of(
        Arguments.of(
            "valid/audit/1.properties",
            OtelAuditConfig.Builder.newInstance()
                .enabled(true)
                .agreementCacheSize(10_000)
                .catalogEnabled(true)
                .catalogRetryInterval(30)
                .catalogUnsubscribe(true)
                .catalogDedupCacheSize(10_000)
                .tmfEventsPort(8688)
                .tmfEventsPath("/tmf-events")
                .tmfEnabled(false)
                .build()),
        Arguments.of(
            "valid/audit/2.properties",
            OtelAuditConfig.Builder.newInstance()
                .enabled(false)
                .agreementCacheSize(100)
                .catalogEnabled(true)
                .catalogSecret("s3cr3t")
                .catalogRetryInterval(5)
                .catalogUnsubscribe(false)
                .catalogDedupCacheSize(200)
                .tmfEventsPort(9000)
                .tmfEventsPath("/events")
                .tmfEnabled(true)
                .productCatalogApi("http://tmforum:8080/tmf-api/productCatalogManagement/v4")
                .hostname("fdsc-edc")
                .build()),
        Arguments.of(
            "valid/audit/3.properties",
            OtelAuditConfig.Builder.newInstance()
                .catalogCallbackUrl("https://edc.example/tmf-events")
                .hostname("fdsc-edc")
                .build()));
  }

  @Test
  void callbackUrlIsBuiltFromTheHostname() throws IOException {
    assertEquals(
        "http://fdsc-edc:9000/events",
        OtelAuditConfig.fromConfig(fromFile("valid/audit/2.properties")).getCatalogCallbackUrl());
  }

  @Test
  void explicitCallbackUrlWinsOverTheHostname() throws IOException {
    assertEquals(
        "https://edc.example/tmf-events",
        OtelAuditConfig.fromConfig(fromFile("valid/audit/3.properties")).getCatalogCallbackUrl());
  }

  @Test
  void noCallbackUrlWithoutHostname() throws IOException {
    assertNull(
        OtelAuditConfig.fromConfig(fromFile("valid/audit/1.properties")).getCatalogCallbackUrl());
  }

  @Test
  void secretIsNotPrinted() throws IOException {
    var config = OtelAuditConfig.fromConfig(fromFile("valid/audit/2.properties"));

    assertFalse(config.toString().contains("s3cr3t"));
  }

  private static Config fromFile(String file) throws IOException {
    Properties properties = new Properties();
    properties.load(OtelAuditConfigTest.class.getClassLoader().getResourceAsStream(file));
    return ConfigFactory.fromProperties(properties);
  }
}
