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

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.BeanDescription;
import com.fasterxml.jackson.databind.DeserializationConfig;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.Module;
import com.fasterxml.jackson.databind.ObjectReader;
import com.fasterxml.jackson.databind.deser.BeanDeserializerModifier;
import com.fasterxml.jackson.databind.deser.std.DelegatingDeserializer;
import com.fasterxml.jackson.databind.module.SimpleModule;
import java.io.IOException;

/** Jackson support for rejecting unknown variants of Conjure unions on selected reads. */
public final class UnknownUnionVariants {
    private static final String REJECT_UNKNOWN_VARIANTS = "com.palantir.conjure.java.rejectUnknownUnionVariants";

    private UnknownUnionVariants() {}

    /** Returns a module that recognizes the generated unknown variant marker. */
    public static Module jacksonModule() {
        SimpleModule module = new SimpleModule("ConjureUnknownUnionVariants");
        module.setDeserializerModifier(new BeanDeserializerModifier() {
            @Override
            public JsonDeserializer<?> modifyDeserializer(
                    DeserializationConfig _config, BeanDescription bean, JsonDeserializer<?> delegate) {
                if (bean.getBeanClass().isAnnotationPresent(UnknownUnionSubType.class)) {
                    return new UnknownVariantDeserializer(delegate);
                }
                return delegate;
            }
        });
        return module;
    }

    /** Returns a reader that rejects unknown variants. The reader's mapper must register {@link #jacksonModule()}. */
    public static ObjectReader rejectingUnknownVariants(ObjectReader reader) {
        return reader.withAttribute(REJECT_UNKNOWN_VARIANTS, true);
    }

    static boolean shouldReject(DeserializationContext context) {
        return Boolean.TRUE.equals(context.getAttribute(REJECT_UNKNOWN_VARIANTS));
    }

    private static final class UnknownVariantDeserializer extends DelegatingDeserializer {
        UnknownVariantDeserializer(JsonDeserializer<?> delegate) {
            super(delegate);
        }

        @Override
        protected JsonDeserializer<?> newDelegatingInstance(JsonDeserializer<?> newDelegate) {
            return new UnknownVariantDeserializer(newDelegate);
        }

        @Override
        public Object deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (shouldReject(context)) {
                return context.reportInputMismatch(handledType(), "Unknown Conjure union variant");
            }
            return super.deserialize(parser, context);
        }
    }
}
