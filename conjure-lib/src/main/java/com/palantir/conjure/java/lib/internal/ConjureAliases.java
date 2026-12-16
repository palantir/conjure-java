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

import java.util.Objects;

/** Internal utility functions for conjure alias types. */
public final class ConjureAliases {

    private ConjureAliases() {
        // cannot instantiate
    }

    /**
     * Returns the plain string encoding of an externally imported header, path, or query parameter. Generated aliases
     * are unwrapped to their underlying value, so the result does not depend on the alias's {@code toString}. Any
     * other value keeps its {@link Objects#toString(Object)} encoding.
     */
    public static String toPlainString(Object value) {
        Object current = value;
        while (current instanceof ConjureAlias<?> alias) {
            current = alias.get();
        }
        return Objects.toString(current);
    }
}
