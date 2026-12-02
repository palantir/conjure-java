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

package com.palantir.conjure.java.undertow.runtime;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.BeanDescription;
import com.fasterxml.jackson.databind.DeserializationConfig;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.deser.BeanDeserializerModifier;
import com.fasterxml.jackson.databind.deser.std.DelegatingDeserializer;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.palantir.conjure.java.lib.internal.UnknownUnionSubType;
import com.palantir.conjure.java.lib.internal.UnknownUnionVariants;
import java.io.IOException;

final class UnknownUnionVariantsModule extends SimpleModule {
    UnknownUnionVariantsModule() {
        super("ConjureUnknownUnionVariants");
        setDeserializerModifier(new BeanDeserializerModifier() {
            @Override
            public JsonDeserializer<?> modifyDeserializer(
                    DeserializationConfig _config, BeanDescription bean, JsonDeserializer<?> delegate) {
                if (bean.getBeanClass().isAnnotationPresent(UnknownUnionSubType.class)) {
                    return new UnknownVariantDeserializer(delegate);
                }
                return delegate;
            }
        });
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
            if (UnknownUnionVariants.shouldReject(context)) {
                return context.reportInputMismatch(handledType(), "Unknown Conjure union variant");
            }
            return super.deserialize(parser, context);
        }
    }
}
