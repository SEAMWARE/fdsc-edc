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

import io.opentelemetry.api.metrics.Meter;
import org.eclipse.edc.connector.controlplane.contract.spi.event.contractnegotiation.ContractNegotiationEvent;
import org.eclipse.edc.connector.controlplane.transfer.spi.event.TransferProcessEvent;
import org.eclipse.edc.runtime.metamodel.annotation.Extension;
import org.eclipse.edc.runtime.metamodel.annotation.Inject;
import org.eclipse.edc.spi.event.EventRouter;
import org.eclipse.edc.spi.system.ServiceExtension;
import org.eclipse.edc.spi.system.ServiceExtensionContext;
import org.seamware.edc.otel.OtelCoreExtension;

/**
 * Registers a {@link BusinessMetricsEventSubscriber} that records OpenTelemetry business metrics
 * for contract negotiation and transfer process state transitions.
 */
@Extension(value = OtelBusinessMetricsExtension.NAME)
public class OtelBusinessMetricsExtension implements ServiceExtension {

  public static final String NAME = "OpenTelemetry Business Metrics";

  @Inject private EventRouter eventRouter;

  @Inject private Meter meter;

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public void initialize(ServiceExtensionContext context) {
    var monitor = context.getMonitor();
    if (!OtelCoreExtension.isEnabled(context.getConfig())) {
      monitor.info("Otel Metrics: disabled via " + OtelCoreExtension.ENABLED_SETTING);
      return;
    }
    var config = BusinessMetricsConfig.fromConfig(context.getConfig());
    if (!config.isEnabled()) {
      monitor.info("Otel Metrics: disabled via " + BusinessMetricsConfig.ENABLED_KEY);
      return;
    }

    var subscriber =
        new BusinessMetricsEventSubscriber(
            meter, monitor, config.getStateCacheSize(), config.getMaxDistinctReasons());
    eventRouter.register(ContractNegotiationEvent.class, subscriber);
    eventRouter.register(TransferProcessEvent.class, subscriber);

    monitor.info("Otel Business Metrics Extension initialized successfully");
  }
}
