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

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.BeanDescription;
import com.fasterxml.jackson.databind.BeanProperty;
import com.fasterxml.jackson.databind.DeserializationConfig;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.cfg.MapperConfig;
import com.fasterxml.jackson.databind.deser.BeanDeserializerModifier;
import com.fasterxml.jackson.databind.deser.std.DelegatingDeserializer;
import com.fasterxml.jackson.databind.introspect.AnnotatedClass;
import com.fasterxml.jackson.databind.introspect.NopAnnotationIntrospector;
import com.fasterxml.jackson.databind.jsontype.NamedType;
import com.fasterxml.jackson.databind.jsontype.TypeDeserializer;
import com.fasterxml.jackson.databind.jsontype.TypeResolverBuilder;
import com.fasterxml.jackson.databind.jsontype.impl.AsPropertyTypeDeserializer;
import com.fasterxml.jackson.databind.jsontype.impl.StdTypeResolverBuilder;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.util.TokenBuffer;
import com.palantir.conjure.java.lib.internal.UnknownUnionSubType;
import com.palantir.conjure.java.lib.internal.UnknownUnionVariantException;
import com.palantir.conjure.java.lib.internal.UnknownUnionVariants;
import java.io.IOException;
import java.util.Collection;
import javax.annotation.Nullable;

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

    @Override
    public void setupModule(SetupContext context) {
        super.setupModule(context);
        context.insertAnnotationIntrospector(new NopAnnotationIntrospector() {
            @Override
            @Nullable
            public TypeResolverBuilder<?> findTypeResolver(
                    MapperConfig<?> config, AnnotatedClass annotatedClass, JavaType _baseType) {
                JsonTypeInfo info = annotatedClass.getAnnotation(JsonTypeInfo.class);
                if (config instanceof DeserializationConfig
                        && info != null
                        && info.use() == JsonTypeInfo.Id.NAME
                        && info.include() == JsonTypeInfo.As.EXISTING_PROPERTY
                        && info.defaultImpl().isAnnotationPresent(UnknownUnionSubType.class)) {
                    return new UnionTypeResolverBuilder(JsonTypeInfo.Value.from(info));
                }
                return null;
            }
        });
    }

    private static final class UnionTypeResolverBuilder extends StdTypeResolverBuilder {
        UnionTypeResolverBuilder(JsonTypeInfo.Value settings) {
            super(settings);
        }

        @Override
        @Nullable
        public TypeDeserializer buildTypeDeserializer(
                DeserializationConfig config, JavaType baseType, Collection<NamedType> subtypes) {
            TypeDeserializer delegate = super.buildTypeDeserializer(config, baseType, subtypes);
            return delegate instanceof AsPropertyTypeDeserializer property
                    ? new UnionTypeDeserializer(property, null)
                    : delegate;
        }
    }

    private static final class UnionTypeDeserializer extends AsPropertyTypeDeserializer {
        UnionTypeDeserializer(AsPropertyTypeDeserializer delegate, @Nullable BeanProperty property) {
            super(delegate, property);
        }

        @Override
        @SuppressWarnings("ReferenceEquality") // Contextualization depends on the exact Jackson property instance.
        public TypeDeserializer forProperty(@Nullable BeanProperty property) {
            return _property == property ? this : new UnionTypeDeserializer(this, property);
        }

        @Override
        protected Object _deserializeTypedForId(
                JsonParser parser, DeserializationContext context, TokenBuffer prefix, String typeId)
                throws IOException {
            if (UnknownUnionVariants.shouldReject(context)) {
                if (!parser.hasToken(JsonToken.VALUE_STRING)) {
                    return context.reportInputMismatch(baseType(), "Union discriminator 'type' must be a string");
                }
                Class<?> fallback = getDefaultImpl();
                if (fallback != null
                        && fallback.equals(_findDeserializer(context, typeId).handledType())) {
                    Class<?> enclosingType = fallback.getEnclosingClass();
                    JavaType unionType = enclosingType == null ? baseType() : context.constructType(enclosingType);
                    throw new UnknownUnionVariantException(parser, unionType, typeId);
                }
            }
            return super._deserializeTypedForId(parser, context, prefix, typeId);
        }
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
                // Jackson can select the fallback without dispatching on a type property, such as for missing IDs.
                return context.reportInputMismatch(handledType(), "Unknown or missing Conjure union discriminator");
            }
            return super.deserialize(parser, context);
        }
    }
}
