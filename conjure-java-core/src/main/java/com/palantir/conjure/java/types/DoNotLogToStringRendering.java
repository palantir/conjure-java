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

package com.palantir.conjure.java.types;

import com.palantir.conjure.java.Options;
import com.palantir.conjure.java.lib.internal.DoNotLogToString;
import com.palantir.conjure.spec.FieldName;
import com.palantir.javapoet.ClassName;
import com.palantir.javapoet.CodeBlock;
import java.util.Set;

/** How generated {@code toString} methods render {@code @DoNotLog} values. */
enum DoNotLogToStringRendering {
    /** Render the value directly. */
    NONE,
    /** Render the real value through {@link DoNotLogToString#audit}, which reports the call site. */
    AUDIT,
    /** Render through {@link DoNotLogToString#redact}, which reports the call site and hides the value. */
    REDACT;

    static DoNotLogToStringRendering from(Options options) {
        if (options.redactToStringDoNotLog()) {
            return REDACT;
        }
        return options.auditToStringDoNotLog() ? AUDIT : NONE;
    }

    boolean enabled() {
        return this != NONE;
    }

    /** Wraps {@code value} in a call to the conjure-lib hook that reports {@code owner} as the rendered type. */
    CodeBlock render(ClassName owner, CodeBlock value) {
        if (this == NONE) {
            return value;
        }
        return CodeBlock.of(
                "$T.$L($T.class, $L)", DoNotLogToString.class, this == REDACT ? "redact" : "audit", owner, value);
    }

    /** Fields of {@code owner} whose values are rendered with {@code rendering}. */
    record Fields(ClassName owner, Set<FieldName> fieldNames, DoNotLogToStringRendering rendering) {
        static final Fields NONE = new Fields(ClassName.OBJECT, Set.of(), DoNotLogToStringRendering.NONE);

        boolean contains(FieldName fieldName) {
            return rendering.enabled() && fieldNames.contains(fieldName);
        }
    }
}
