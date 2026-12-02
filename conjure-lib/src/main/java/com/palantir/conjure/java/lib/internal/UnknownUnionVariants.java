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

import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.ObjectReader;

/** Jackson support for rejecting unknown variants of Conjure unions on selected reads. */
public final class UnknownUnionVariants {
    private static final String REJECT_UNKNOWN_VARIANTS = "com.palantir.conjure.java.rejectUnknownUnionVariants";

    private UnknownUnionVariants() {}

    /** Enables unknown union variant rejection for deserializers that consult {@link #shouldReject}. */
    public static ObjectReader rejectingUnknownVariants(ObjectReader reader) {
        return reader.withAttribute(REJECT_UNKNOWN_VARIANTS, true);
    }

    /** Returns whether the current read rejects unknown union variants. */
    public static boolean shouldReject(DeserializationContext context) {
        return Boolean.TRUE.equals(context.getAttribute(REJECT_UNKNOWN_VARIANTS));
    }
}
