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

import io.opentelemetry.api.logs.Logger;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import okhttp3.OkHttpClient;
import org.eclipse.edc.connector.controlplane.contract.spi.event.contractnegotiation.ContractNegotiationEvent;
import org.eclipse.edc.connector.controlplane.transfer.spi.event.TransferProcessEvent;
import org.eclipse.edc.runtime.metamodel.annotation.Extension;
import org.eclipse.edc.runtime.metamodel.annotation.Inject;
import org.eclipse.edc.spi.event.EventRouter;
import org.eclipse.edc.spi.monitor.Monitor;
import org.eclipse.edc.spi.system.ServiceExtension;
import org.eclipse.edc.spi.system.ServiceExtensionContext;
import org.eclipse.edc.spi.types.TypeManager;
import org.eclipse.edc.web.spi.WebService;
import org.eclipse.edc.web.spi.configuration.PortMapping;
import org.eclipse.edc.web.spi.configuration.PortMappingRegistry;
import org.seamware.edc.otel.OtelCoreExtension;
import org.seamware.edc.otel.OwnParticipantId;

/**
 * Registers an {@link AuditEventSubscriber} that emits OpenTelemetry audit logs for every contract
 * negotiation and transfer process state transition and, with TMForum-backed stores, subscribes to
 * the TMForum product catalog events to audit asset and contract definition changes.
 */
@Extension(value = OtelAuditExtension.NAME)
public class OtelAuditExtension implements ServiceExtension {

  public static final String NAME = "OpenTelemetry Audit";

  private static final String TMF_EVENTS_CONTEXT = "tmfevents";

  @Inject private EventRouter eventRouter;

  @Inject private Logger otelLogger;

  @Inject private Clock clock;

  @Inject private OkHttpClient okHttpClient;

  @Inject private TypeManager typeManager;

  @Inject private WebService webService;

  @Inject private PortMappingRegistry portMappingRegistry;

  private TmfHubSubscriber hubSubscriber;

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public void initialize(ServiceExtensionContext context) {
    var monitor = context.getMonitor();
    if (!OtelCoreExtension.isEnabled(context.getConfig())) {
      monitor.info("Otel Audit: disabled via " + OtelCoreExtension.ENABLED_SETTING);
      return;
    }
    var config = OtelAuditConfig.fromConfig(context.getConfig());
    var ownParticipantId = OwnParticipantId.from(context);
    if (config.isEnabled()) {
      var subscriber =
          new AuditEventSubscriber(
              otelLogger,
              monitor,
              clock,
              ownParticipantId,
              new AgreementPartiesCache(config.getAgreementCacheSize()));
      eventRouter.register(ContractNegotiationEvent.class, subscriber);
      eventRouter.register(TransferProcessEvent.class, subscriber);
    } else {
      monitor.info(
          "Otel Audit: negotiation/transfer audit disabled via " + OtelAuditConfig.ENABLED_KEY);
    }

    if (config.isCatalogEnabled()) {
      initializeCatalogAudit(config, monitor, ownParticipantId);
    } else {
      monitor.info("Otel Audit: catalog audit disabled via " + OtelAuditConfig.CATALOG_ENABLED_KEY);
    }

    monitor.info("Otel Audit Extension initialized successfully");
  }

  @Override
  public void start() {
    if (hubSubscriber != null) {
      hubSubscriber.start();
    }
  }

  @Override
  public void shutdown() {
    if (hubSubscriber != null) {
      hubSubscriber.stop();
    }
  }

  private void initializeCatalogAudit(
      OtelAuditConfig config, Monitor monitor, OwnParticipantId ownParticipantId) {
    if (!config.isTmfEnabled()) {
      monitor.info(
          "Otel Audit: catalog audit skipped, it requires "
              + OtelAuditConfig.TMF_ENABLED_KEY
              + "=true");
      return;
    }
    var productCatalogApi = config.getProductCatalogApi();
    if (productCatalogApi == null) {
      monitor.warning(
          "Otel Audit: catalog audit skipped, "
              + OtelAuditConfig.TMF_PRODUCT_CATALOG_API_KEY
              + " not set");
      return;
    }
    var callbackUrl = config.getCatalogCallbackUrl();
    if (callbackUrl == null) {
      monitor.warning(
          "Otel Audit: catalog audit skipped, TMForum needs a reachable callback: set "
              + OtelAuditConfig.HOSTNAME_KEY
              + " or "
              + OtelAuditConfig.CATALOG_CALLBACK_URL_KEY);
      return;
    }
    var secret = config.getCatalogSecret();
    if (secret == null) {
      // without it anyone reaching the port could forge catalog audit records
      monitor.warning(
          "Otel Audit: catalog audit skipped, "
              + OtelAuditConfig.CATALOG_SECRET_KEY
              + " must be set to authenticate the TMForum callbacks");
      return;
    }

    var auditor =
        new TmfCatalogEventAuditor(
            otelLogger, monitor, clock, config.getCatalogDedupCacheSize(), ownParticipantId);
    portMappingRegistry.register(
        new PortMapping(TMF_EVENTS_CONTEXT, config.getTmfEventsPort(), config.getTmfEventsPath()));
    webService.registerResource(
        TMF_EVENTS_CONTEXT,
        new TmfCatalogEventController(auditor, typeManager.getMapper(), monitor, secret));

    var executor =
        new ScheduledThreadPoolExecutor(
            TmfHubSubscriber.EVENT_TYPES.size(),
            runnable -> {
              var thread = new Thread(runnable, "otel-audit-tmf-hub");
              thread.setDaemon(true);
              return thread;
            });
    // pending retries are dropped on shutdown instead of delaying it
    executor.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
    hubSubscriber =
        new TmfHubSubscriber(
            okHttpClient,
            typeManager.getMapper(),
            monitor,
            executor,
            productCatalogApi,
            withSecret(callbackUrl, secret),
            config.getCatalogRetryInterval(),
            config.isCatalogUnsubscribe());
    // the secret is never logged
    monitor.info("Otel Audit: catalog audit via TMForum notifications, callback " + callbackUrl);
  }

  /** Adds the secret as a query parameter, which TMForum sends back on every notification. */
  static String withSecret(String callbackUrl, String secret) {
    var separator = callbackUrl.contains("?") ? "&" : "?";
    return callbackUrl
        + separator
        + TmfCatalogEventController.SECRET_PARAM
        + "="
        + URLEncoder.encode(secret, StandardCharsets.UTF_8);
  }
}
