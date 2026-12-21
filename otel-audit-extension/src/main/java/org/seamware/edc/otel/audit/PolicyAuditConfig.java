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

import java.util.Set;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.eclipse.edc.spi.system.configuration.Config;

/** Settings of the policy decision audit. */
@EqualsAndHashCode
@ToString
public class PolicyAuditConfig {

  /** Enables the audit of policy evaluations and rejected requests. */
  public static final String ENABLED_KEY = "edc.otel.audit.policy.enabled";

  /**
   * Comma-separated policy scopes whose permitted evaluations are not audited. An entry ending in
   * {@code *} excludes every scope starting with the text before it.
   */
  public static final String EXCLUDED_SCOPES_KEY = "edc.otel.audit.policy.excluded.scopes";

  static final boolean DEFAULT_ENABLED = true;

  private boolean enabled = DEFAULT_ENABLED;
  private Set<String> excludedScopes =
      PolicyEvaluationAuditValidator.parseScopes(
          PolicyEvaluationAuditValidator.DEFAULT_EXCLUDED_SCOPES);

  public boolean isEnabled() {
    return enabled;
  }

  public Set<String> getExcludedScopes() {
    return excludedScopes;
  }

  public static PolicyAuditConfig fromConfig(Config config) {
    var builder = Builder.newInstance().enabled(config.getBoolean(ENABLED_KEY, DEFAULT_ENABLED));
    // an explicitly empty value audits every scope, so it is read as is, not as "not set"
    var excludedScopes = config.getString(EXCLUDED_SCOPES_KEY, null);
    if (excludedScopes != null) {
      builder.excludedScopes(PolicyEvaluationAuditValidator.parseScopes(excludedScopes));
    }
    return builder.build();
  }

  public static class Builder {
    private final PolicyAuditConfig policyAuditConfig;

    private Builder(PolicyAuditConfig policyAuditConfig) {
      this.policyAuditConfig = policyAuditConfig;
    }

    public static Builder newInstance() {
      return new Builder(new PolicyAuditConfig());
    }

    public Builder enabled(boolean enabled) {
      policyAuditConfig.enabled = enabled;
      return this;
    }

    public Builder excludedScopes(Set<String> excludedScopes) {
      policyAuditConfig.excludedScopes = Set.copyOf(excludedScopes);
      return this;
    }

    public PolicyAuditConfig build() {
      return policyAuditConfig;
    }
  }
}
