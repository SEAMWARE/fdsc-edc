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
package org.seamware.edc.otel.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.util.Properties;
import java.util.stream.Stream;
import org.eclipse.edc.spi.system.configuration.Config;
import org.eclipse.edc.spi.system.configuration.ConfigFactory;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

public class BusinessMetricsConfigTest {

  @ParameterizedTest(name = "Config from {0}")
  @MethodSource("getInvalidConfig")
  public void testInvalidConfig(String testFile, String expectedMessage) throws IOException {
    Config testConfig = fromFile(testFile);
    var e =
        assertThrows(
            IllegalArgumentException.class, () -> BusinessMetricsConfig.fromConfig(testConfig));
    assertEquals(expectedMessage, e.getMessage());
  }

  private static Stream<Arguments> getInvalidConfig() {
    return Stream.of(
        Arguments.of(
            "invalid/1.properties",
            "edc.otel.metrics.business.state-cache.size must be a positive number, got 0."),
        Arguments.of(
            "invalid/2.properties",
            "edc.otel.metrics.business.reason.max-distinct must be a number, got 'many'."));
  }

  @ParameterizedTest(name = "Config from {0}")
  @MethodSource("getValidConfig")
  public void testValidConfig(String testFile, BusinessMetricsConfig expectedConfig)
      throws IOException {
    assertEquals(
        expectedConfig,
        BusinessMetricsConfig.fromConfig(fromFile(testFile)),
        "The config should have successfully been read.");
  }

  private static Stream<Arguments> getValidConfig() {
    return Stream.of(
        Arguments.of(
            "valid/1.properties",
            BusinessMetricsConfig.Builder.newInstance()
                .enabled(true)
                .stateCacheSize(10_000)
                .maxDistinctReasons(50)
                .build()),
        Arguments.of(
            "valid/2.properties",
            BusinessMetricsConfig.Builder.newInstance()
                .enabled(false)
                .stateCacheSize(500)
                .maxDistinctReasons(10)
                .build()));
  }

  private static Config fromFile(String file) throws IOException {
    Properties properties = new Properties();
    properties.load(BusinessMetricsConfigTest.class.getClassLoader().getResourceAsStream(file));
    return ConfigFactory.fromProperties(properties);
  }
}
