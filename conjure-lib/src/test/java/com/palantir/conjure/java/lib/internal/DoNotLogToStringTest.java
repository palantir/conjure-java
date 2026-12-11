/*
 * (c) Copyright 2026 Palantir Technologies Inc. All rights reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.palantir.conjure.java.lib.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DoNotLogToStringTest {

    @BeforeEach
    void before() {
        DoNotLogToString.resetReportedCallSites();
    }

    @Test
    void audit_returns_real_value() {
        assertThat(new AuditedSecret("value").toString()).isEqualTo("value");
    }

    @Test
    void redact_returns_redacted() {
        assertThat(new RedactedSecret("value").toString()).isEqualTo("REDACTED");
    }

    @Test
    void redact_returns_real_value_when_redaction_disabled() {
        System.setProperty(DoNotLogToString.DISABLE_REDACTION_PROPERTY, "true");
        try {
            assertThat(new RedactedSecret("value").toString()).isEqualTo("value");
        } finally {
            System.clearProperty(DoNotLogToString.DISABLE_REDACTION_PROPERTY);
        }
    }

    @Test
    void reports_repeated_call_site_once() {
        AuditedSecret secret = new AuditedSecret("value");
        for (int i = 0; i < 3; i++) {
            assertThat("Bearer " + secret).isEqualTo("Bearer value");
        }
        assertThat(DoNotLogToString.reportedCallSites()).hasSize(1);
    }

    @Test
    void reports_distinct_call_sites_separately() {
        AuditedSecret secret = new AuditedSecret("value");
        assertThat("Bearer " + secret).isEqualTo("Bearer value");
        assertThat(List.of(secret).toString()).isEqualTo("[value]");
        assertThat(DoNotLogToString.reportedCallSites()).hasSize(2);
    }

    @Test
    void report_includes_type_and_caller_of_implicit_conversion() {
        assertThat("Bearer " + new AuditedSecret("value")).isEqualTo("Bearer value");
        assertThat(DoNotLogToString.reportedCallSites())
                .singleElement()
                .asString()
                .startsWith(AuditedSecret.class.getName())
                .contains(AuditedSecret.class.getName() + ".toString")
                .contains(DoNotLogToStringTest.class.getName()
                        + ".report_includes_type_and_caller_of_implicit_conversion");
    }

    private record AuditedSecret(String value) {
        @Override
        public String toString() {
            return DoNotLogToString.audit(AuditedSecret.class, value);
        }
    }

    private record RedactedSecret(String value) {
        @Override
        public String toString() {
            return DoNotLogToString.redact(RedactedSecret.class, value);
        }
    }
}
