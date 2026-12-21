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

import java.util.Optional;
import org.eclipse.edc.spi.system.configuration.Config;

/** Reading helpers shared by the OpenTelemetry config classes. */
public final class ConfigValues {

  private ConfigValues() {}

  /** Trimmed value of {@code key}, empty when it is not set or blank. */
  public static Optional<String> string(Config config, String key) {
    return Optional.ofNullable(config.getString(key, null))
        .map(String::trim)
        .filter(value -> !value.isEmpty());
  }

  /**
   * Value of {@code key} as a number, or {@code defaultValue} when it is not set.
   *
   * @throws IllegalArgumentException when it is not a number
   */
  public static long number(Config config, String key, long defaultValue) {
    var value = string(config, key);
    if (value.isEmpty()) {
      return defaultValue;
    }
    try {
      return Long.parseLong(value.get());
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException(
          String.format("%s must be a number, got '%s'.", key, value.get()));
    }
  }

  /**
   * @throws IllegalArgumentException when {@code value} is not positive
   */
  public static void requirePositive(String key, long value) {
    if (value <= 0) {
      throw new IllegalArgumentException(
          String.format("%s must be a positive number, got %d.", key, value));
    }
  }
}
