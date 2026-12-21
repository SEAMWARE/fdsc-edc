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

import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.eclipse.edc.spi.system.configuration.Config;
import org.seamware.edc.otel.ConfigValues;

/**
 * Settings of the negotiation/transfer audit and of the catalog audit via the TMForum hub.
 *
 * <p>The {@code tmfExtension.*} keys belong to tmf-extension (TMFConfig) and {@code edc.hostname}
 * to EDC. They are duplicated as constants to keep the OpenTelemetry modules independent of
 * tmf-extension.
 */
@EqualsAndHashCode
@ToString
public class OtelAuditConfig {

  /** Enables the negotiation and transfer audit. */
  public static final String ENABLED_KEY = "edc.otel.audit.enabled";

  /** Max number of finalized agreements kept to complete the transfer records. */
  public static final String AGREEMENT_CACHE_SIZE_KEY = "edc.otel.audit.agreement-cache.size";

  /** Enables the audit of catalog changes notified by TMForum. */
  public static final String CATALOG_ENABLED_KEY = "edc.otel.audit.catalog.enabled";

  /** URL TMForum calls back. Defaults to one built from {@link #HOSTNAME_KEY}. */
  public static final String CATALOG_CALLBACK_URL_KEY = "edc.otel.audit.catalog.callback-url";

  /**
   * Shared secret checked on every TMForum notification. No hyphen, so it can be set from an
   * environment variable (e.g. a Kubernetes Secret).
   */
  public static final String CATALOG_SECRET_KEY = "edc.otel.audit.catalog.secret";

  /** Seconds between attempts when a hub subscription fails. */
  public static final String CATALOG_RETRY_INTERVAL_KEY = "edc.otel.audit.catalog.retry-interval";

  /** Deletes the hub subscriptions created by this process on graceful shutdown. */
  public static final String CATALOG_UNSUBSCRIBE_KEY = "edc.otel.audit.catalog.unsubscribe";

  /** Max number of TMForum events remembered to discard duplicated deliveries. */
  public static final String CATALOG_DEDUP_CACHE_SIZE_KEY =
      "edc.otel.audit.catalog.dedup-cache.size";

  /** Port of the web context receiving the TMForum notifications. */
  public static final String TMF_EVENTS_PORT_KEY = "web.http.tmfevents.port";

  /** Path of the web context receiving the TMForum notifications. */
  public static final String TMF_EVENTS_PATH_KEY = "web.http.tmfevents.path";

  /** Same key as TMFConfig: catalog audit needs the TMForum-backed stores. */
  public static final String TMF_ENABLED_KEY = "tmfExtension.enabled";

  /** Same key as TMFConfig: TMF620 API whose hub is subscribed to. */
  public static final String TMF_PRODUCT_CATALOG_API_KEY = "tmfExtension.productCatalogApi";

  /** EDC hostname, used to build the default callback URL. */
  public static final String HOSTNAME_KEY = "edc.hostname";

  static final boolean DEFAULT_ENABLED = true;
  static final int DEFAULT_CACHE_SIZE = 10_000;
  static final boolean DEFAULT_CATALOG_ENABLED = true;
  static final long DEFAULT_CATALOG_RETRY_INTERVAL = 30;
  static final boolean DEFAULT_CATALOG_UNSUBSCRIBE = true;
  static final int DEFAULT_TMF_EVENTS_PORT = 8688;
  static final String DEFAULT_TMF_EVENTS_PATH = "/tmf-events";

  private static final int MAX_PORT = 65_535;

  private boolean enabled = DEFAULT_ENABLED;
  private int agreementCacheSize = DEFAULT_CACHE_SIZE;
  private boolean catalogEnabled = DEFAULT_CATALOG_ENABLED;
  private String catalogCallbackUrl;
  @ToString.Exclude private String catalogSecret;
  private long catalogRetryInterval = DEFAULT_CATALOG_RETRY_INTERVAL;
  private boolean catalogUnsubscribe = DEFAULT_CATALOG_UNSUBSCRIBE;
  private int catalogDedupCacheSize = DEFAULT_CACHE_SIZE;
  private int tmfEventsPort = DEFAULT_TMF_EVENTS_PORT;
  private String tmfEventsPath = DEFAULT_TMF_EVENTS_PATH;
  private boolean tmfEnabled;
  private String productCatalogApi;
  private String hostname;

  public boolean isEnabled() {
    return enabled;
  }

  public int getAgreementCacheSize() {
    return agreementCacheSize;
  }

  public boolean isCatalogEnabled() {
    return catalogEnabled;
  }

  /**
   * URL TMForum calls back: the explicit one, else {@code
   * http://<edc.hostname>:<tmfevents.port><tmfevents.path>}, else {@code null}. A localhost
   * fallback would subscribe fine, but TMForum could never deliver the events.
   */
  public String getCatalogCallbackUrl() {
    if (catalogCallbackUrl != null) {
      return catalogCallbackUrl;
    }
    if (hostname == null) {
      return null;
    }
    return String.format("http://%s:%d%s", hostname, tmfEventsPort, tmfEventsPath);
  }

  public String getCatalogSecret() {
    return catalogSecret;
  }

  public long getCatalogRetryInterval() {
    return catalogRetryInterval;
  }

  public boolean isCatalogUnsubscribe() {
    return catalogUnsubscribe;
  }

  public int getCatalogDedupCacheSize() {
    return catalogDedupCacheSize;
  }

  public int getTmfEventsPort() {
    return tmfEventsPort;
  }

  public String getTmfEventsPath() {
    return tmfEventsPath;
  }

  public boolean isTmfEnabled() {
    return tmfEnabled;
  }

  public String getProductCatalogApi() {
    return productCatalogApi;
  }

  public String getHostname() {
    return hostname;
  }

  public static OtelAuditConfig fromConfig(Config config) {
    var builder =
        Builder.newInstance()
            .enabled(config.getBoolean(ENABLED_KEY, DEFAULT_ENABLED))
            .agreementCacheSize(
                (int) ConfigValues.number(config, AGREEMENT_CACHE_SIZE_KEY, DEFAULT_CACHE_SIZE))
            .catalogEnabled(config.getBoolean(CATALOG_ENABLED_KEY, DEFAULT_CATALOG_ENABLED))
            .catalogRetryInterval(
                ConfigValues.number(
                    config, CATALOG_RETRY_INTERVAL_KEY, DEFAULT_CATALOG_RETRY_INTERVAL))
            .catalogUnsubscribe(
                config.getBoolean(CATALOG_UNSUBSCRIBE_KEY, DEFAULT_CATALOG_UNSUBSCRIBE))
            .catalogDedupCacheSize(
                (int) ConfigValues.number(config, CATALOG_DEDUP_CACHE_SIZE_KEY, DEFAULT_CACHE_SIZE))
            .tmfEventsPort(
                (int) ConfigValues.number(config, TMF_EVENTS_PORT_KEY, DEFAULT_TMF_EVENTS_PORT))
            .tmfEnabled(config.getBoolean(TMF_ENABLED_KEY, false));
    ConfigValues.string(config, CATALOG_CALLBACK_URL_KEY).ifPresent(builder::catalogCallbackUrl);
    ConfigValues.string(config, CATALOG_SECRET_KEY).ifPresent(builder::catalogSecret);
    ConfigValues.string(config, TMF_EVENTS_PATH_KEY).ifPresent(builder::tmfEventsPath);
    ConfigValues.string(config, TMF_PRODUCT_CATALOG_API_KEY).ifPresent(builder::productCatalogApi);
    ConfigValues.string(config, HOSTNAME_KEY).ifPresent(builder::hostname);
    return builder.build();
  }

  public static class Builder {
    private final OtelAuditConfig otelAuditConfig;

    private Builder(OtelAuditConfig otelAuditConfig) {
      this.otelAuditConfig = otelAuditConfig;
    }

    public static Builder newInstance() {
      return new Builder(new OtelAuditConfig());
    }

    public Builder enabled(boolean enabled) {
      otelAuditConfig.enabled = enabled;
      return this;
    }

    public Builder agreementCacheSize(int agreementCacheSize) {
      otelAuditConfig.agreementCacheSize = agreementCacheSize;
      return this;
    }

    public Builder catalogEnabled(boolean catalogEnabled) {
      otelAuditConfig.catalogEnabled = catalogEnabled;
      return this;
    }

    public Builder catalogCallbackUrl(String catalogCallbackUrl) {
      otelAuditConfig.catalogCallbackUrl = catalogCallbackUrl;
      return this;
    }

    public Builder catalogSecret(String catalogSecret) {
      otelAuditConfig.catalogSecret = catalogSecret;
      return this;
    }

    public Builder catalogRetryInterval(long catalogRetryInterval) {
      otelAuditConfig.catalogRetryInterval = catalogRetryInterval;
      return this;
    }

    public Builder catalogUnsubscribe(boolean catalogUnsubscribe) {
      otelAuditConfig.catalogUnsubscribe = catalogUnsubscribe;
      return this;
    }

    public Builder catalogDedupCacheSize(int catalogDedupCacheSize) {
      otelAuditConfig.catalogDedupCacheSize = catalogDedupCacheSize;
      return this;
    }

    public Builder tmfEventsPort(int tmfEventsPort) {
      otelAuditConfig.tmfEventsPort = tmfEventsPort;
      return this;
    }

    public Builder tmfEventsPath(String tmfEventsPath) {
      otelAuditConfig.tmfEventsPath = tmfEventsPath;
      return this;
    }

    public Builder tmfEnabled(boolean tmfEnabled) {
      otelAuditConfig.tmfEnabled = tmfEnabled;
      return this;
    }

    public Builder productCatalogApi(String productCatalogApi) {
      otelAuditConfig.productCatalogApi = productCatalogApi;
      return this;
    }

    public Builder hostname(String hostname) {
      otelAuditConfig.hostname = hostname;
      return this;
    }

    public OtelAuditConfig build() {
      ConfigValues.requirePositive(AGREEMENT_CACHE_SIZE_KEY, otelAuditConfig.agreementCacheSize);
      ConfigValues.requirePositive(
          CATALOG_RETRY_INTERVAL_KEY, otelAuditConfig.catalogRetryInterval);
      ConfigValues.requirePositive(
          CATALOG_DEDUP_CACHE_SIZE_KEY, otelAuditConfig.catalogDedupCacheSize);
      ConfigValues.requirePositive(TMF_EVENTS_PORT_KEY, otelAuditConfig.tmfEventsPort);
      if (otelAuditConfig.tmfEventsPort > MAX_PORT) {
        throw new IllegalArgumentException(
            String.format(
                "%s must be a valid port, got %d.",
                TMF_EVENTS_PORT_KEY, otelAuditConfig.tmfEventsPort));
      }
      return otelAuditConfig;
    }
  }
}
