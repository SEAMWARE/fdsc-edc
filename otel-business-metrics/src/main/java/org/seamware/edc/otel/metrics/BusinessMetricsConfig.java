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

import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.eclipse.edc.spi.system.configuration.Config;
import org.seamware.edc.otel.ConfigValues;

/** Settings of the business metrics recorded for negotiation and transfer events. */
@EqualsAndHashCode
@ToString
public class BusinessMetricsConfig {

  /** Enables the business metrics. */
  public static final String ENABLED_KEY = "edc.otel.metrics.business.enabled";

  /** Max number of in-flight entities per domain whose lifecycle is tracked for durations. */
  public static final String STATE_CACHE_SIZE_KEY = "edc.otel.metrics.business.state-cache.size";

  /** Max distinct transfer termination/suspension reasons before reporting {@code other}. */
  public static final String MAX_DISTINCT_REASONS_KEY =
      "edc.otel.metrics.business.reason.max-distinct";

  static final boolean DEFAULT_ENABLED = true;
  static final int DEFAULT_STATE_CACHE_SIZE = 10_000;
  static final int DEFAULT_MAX_DISTINCT_REASONS = 50;

  private boolean enabled = DEFAULT_ENABLED;
  private int stateCacheSize = DEFAULT_STATE_CACHE_SIZE;
  private int maxDistinctReasons = DEFAULT_MAX_DISTINCT_REASONS;

  public boolean isEnabled() {
    return enabled;
  }

  public int getStateCacheSize() {
    return stateCacheSize;
  }

  public int getMaxDistinctReasons() {
    return maxDistinctReasons;
  }

  public static BusinessMetricsConfig fromConfig(Config config) {
    return Builder.newInstance()
        .enabled(config.getBoolean(ENABLED_KEY, DEFAULT_ENABLED))
        .stateCacheSize(
            (int) ConfigValues.number(config, STATE_CACHE_SIZE_KEY, DEFAULT_STATE_CACHE_SIZE))
        .maxDistinctReasons(
            (int)
                ConfigValues.number(config, MAX_DISTINCT_REASONS_KEY, DEFAULT_MAX_DISTINCT_REASONS))
        .build();
  }

  public static class Builder {
    private final BusinessMetricsConfig businessMetricsConfig;

    private Builder(BusinessMetricsConfig businessMetricsConfig) {
      this.businessMetricsConfig = businessMetricsConfig;
    }

    public static Builder newInstance() {
      return new Builder(new BusinessMetricsConfig());
    }

    public Builder enabled(boolean enabled) {
      businessMetricsConfig.enabled = enabled;
      return this;
    }

    public Builder stateCacheSize(int stateCacheSize) {
      businessMetricsConfig.stateCacheSize = stateCacheSize;
      return this;
    }

    public Builder maxDistinctReasons(int maxDistinctReasons) {
      businessMetricsConfig.maxDistinctReasons = maxDistinctReasons;
      return this;
    }

    public BusinessMetricsConfig build() {
      ConfigValues.requirePositive(STATE_CACHE_SIZE_KEY, businessMetricsConfig.stateCacheSize);
      ConfigValues.requirePositive(
          MAX_DISTINCT_REASONS_KEY, businessMetricsConfig.maxDistinctReasons);
      return businessMetricsConfig;
    }
  }
}
