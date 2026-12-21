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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;
import org.eclipse.edc.participantcontext.spi.identity.ParticipantIdentityResolver;
import org.eclipse.edc.spi.system.ServiceExtensionContext;
import org.eclipse.edc.spi.system.configuration.ConfigFactory;
import org.junit.jupiter.api.Test;

public class OwnParticipantIdTest {

  private static final String DEFAULT_DID = "did:web:dataspace-a";

  private final ParticipantIdentityResolver resolver =
      (contextId, protocol) ->
          Map.of("dataspace-a", DEFAULT_DID, "dataspace-b", "did:web:dataspace-b").get(contextId);

  @Test
  void classicRuntimeUsesTheConfiguredIdForEveryContext() {
    var own = new OwnParticipantId(() -> null, "did:web:classic", "default");

    assertEquals("did:web:classic", own.forContext("any"));
    assertEquals("did:web:classic", own.forContext(null));
  }

  @Test
  void multiDataspaceRuntimeResolvesEachContext() {
    var own = new OwnParticipantId(() -> resolver, DEFAULT_DID, "dataspace-a");

    assertEquals(DEFAULT_DID, own.forContext("dataspace-a"));
    assertEquals("did:web:dataspace-b", own.forContext("dataspace-b"));
  }

  @Test
  void unknownOrMissingContextGetsNoId() {
    var own = new OwnParticipantId(() -> resolver, DEFAULT_DID, "dataspace-a");

    assertNull(own.forContext("dataspace-c"));
    assertNull(own.forContext(null));
  }

  @Test
  void defaultContextFallsBackToTheConfiguredId() {
    ParticipantIdentityResolver failing =
        (contextId, protocol) -> {
          throw new IllegalStateException("no such context");
        };
    var own = new OwnParticipantId(() -> failing, DEFAULT_DID, "dataspace-a");

    assertEquals(DEFAULT_DID, own.forContext("dataspace-a"));
    assertNull(own.forContext("dataspace-b"));
  }

  @Test
  void resolverIsLookedUpLazilyFromTheContext() {
    var context = mock(ServiceExtensionContext.class);
    when(context.getConfig())
        .thenReturn(
            ConfigFactory.fromMap(
                Map.of(
                    "edc.participant.id",
                    DEFAULT_DID,
                    OwnParticipantId.DEFAULT_CONTEXT_SETTING,
                    "dataspace-a")));
    var own = OwnParticipantId.from(context);
    when(context.getService(ParticipantIdentityResolver.class, true)).thenReturn(resolver);

    assertEquals("did:web:dataspace-b", own.forContext("dataspace-b"));
  }
}
