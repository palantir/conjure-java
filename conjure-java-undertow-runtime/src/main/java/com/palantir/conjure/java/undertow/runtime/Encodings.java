/*
 * (c) Copyright 2018 Palantir Technologies Inc. All rights reserved.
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

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParseException;
import com.fasterxml.jackson.core.exc.StreamConstraintsException;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.palantir.conjure.java.api.errors.ErrorType;
import com.palantir.conjure.java.api.errors.ServiceException;
import com.palantir.conjure.java.lib.internal.UnknownUnionVariantException;
import com.palantir.conjure.java.lib.internal.UnknownUnionVariants;
import com.palantir.conjure.java.serialization.ObjectMappers;
import com.palantir.conjure.java.undertow.lib.Endpoint;
import com.palantir.conjure.java.undertow.lib.TypeMarker;
import com.palantir.logsafe.Preconditions;
import com.palantir.logsafe.SafeArg;
import com.palantir.logsafe.UnsafeArg;
import com.palantir.logsafe.exceptions.SafeIllegalArgumentException;
import com.palantir.logsafe.exceptions.SafeIoException;
import java.io.IOException;

// TODO(rfink): Consider async Jackson, see
//              https://github.com/spring-projects/spring-framework/commit/31e0e537500c0763a36d3af2570d5c253a374690
//              and https://groups.google.com/forum/#!topic/jackson-user/m_prSo8d_Pw
public final class Encodings {
    private static final String REJECT_UNKNOWN_UNION_VARIANTS_TAG = "server-reject-unknown-union-variants";
    private static final int MAX_REPORTED_VARIANT_LENGTH = 128;
    private static final ErrorType UNKNOWN_UNION_VARIANT =
            ErrorType.create(ErrorType.Code.INVALID_ARGUMENT, "Conjure:UnknownUnionVariant");

    private Encodings() {}

    private abstract static class AbstractJacksonEncoding implements Encoding {

        private final ObjectMapper mapper;

        AbstractJacksonEncoding(ObjectMapper mapper) {
            this.mapper = Preconditions.checkNotNull(mapper, "ObjectMapper is required");
        }

        @Override
        public final boolean supportsContentType(String contentType) {
            // TODO(ckozak): support wildcards? See javax.ws.rs.core.MediaType.isCompatible
            if (contentType == null) {
                return false;
            }

            String supportedContentType = getContentType();
            if (contentType.length() < supportedContentType.length()) {
                return false;
            }

            for (int i = 0; i < supportedContentType.length(); i++) {
                if (Character.toLowerCase(contentType.charAt(i)) != supportedContentType.charAt(i)) {
                    return false;
                }
            }

            return true;
        }

        @Override
        public final <T> Serializer<T> serializer(TypeMarker<T> type) {
            ObjectWriter writer = mapper.writerFor(mapper.constructType(type.getType()));
            return (value, output) -> {
                Preconditions.checkNotNull(value, "cannot serialize null value");
                writer.writeValue(output, value);
            };
        }

        @Override
        public final <T> Deserializer<T> deserializer(TypeMarker<T> type) {
            return deserializer(type, false);
        }

        @Override
        public final <T> Deserializer<T> deserializer(TypeMarker<T> type, Endpoint endpoint) {
            return deserializer(type, endpoint.tags().contains(REJECT_UNKNOWN_UNION_VARIANTS_TAG));
        }

        private <T> Deserializer<T> deserializer(TypeMarker<T> type, boolean rejectUnknownUnionVariants) {
            ObjectReader defaultReader = mapper.readerFor(mapper.constructType(type.getType()));
            ObjectReader reader = rejectUnknownUnionVariants
                    ? UnknownUnionVariants.rejectingUnknownVariants(defaultReader)
                    : defaultReader;
            return input -> {
                try {
                    T value = reader.readValue(input);
                    // Bad input should result in a 4XX response status, throw IAE rather than NPE.
                    Preconditions.checkArgument(value != null, "cannot deserialize a JSON null value");
                    return value;
                } catch (UnknownUnionVariantException e) {
                    throw unknownUnionVariant(e);
                } catch (JsonMappingException e) {
                    // JsonMappingException includes both MismatchedInputException and InvalidDefinitionException
                    // which is important for us to detect when both parsing fails (in jackson code) and when object
                    // validation (setter null checks) fail in our objects.
                    throw FrameworkException.unprocessableEntity(
                            "Failed to deserialize request",
                            e,
                            SafeArg.of("contentType", getContentType()),
                            SafeArg.of("type", type));
                } catch (StreamConstraintsException e) {
                    throw FrameworkException.unprocessableEntity(
                            "Stream constraint violation deserializing request",
                            e,
                            SafeArg.of("contentType", getContentType()),
                            SafeArg.of("type", type));
                } catch (JsonParseException | NullPointerException e) {
                    // JsonParseException is thrown when the input cannot be parsed as JSON, for example '{"value"}'.
                    // NPE is often thrown when an unexpected `null` is contained within the request, e.g. '[null]'.
                    throw new SafeIllegalArgumentException(
                            "Failed to parse request due to malformed content",
                            e,
                            SafeArg.of("contentType", getContentType()),
                            SafeArg.of("type", type));
                } catch (IOException e) {
                    throw new SafeIoException(
                            "Failed to deserialize request",
                            e,
                            SafeArg.of("contentType", getContentType()),
                            SafeArg.of("type", type));
                }
            };
        }
    }

    private static ServiceException unknownUnionVariant(UnknownUnionVariantException cause) {
        SafeArg<String> unionType =
                SafeArg.of("unionType", cause.getBaseType().getRawClass().getSimpleName());
        String variant = cause.getTypeId();
        return variant.length() <= MAX_REPORTED_VARIANT_LENGTH
                ? new ServiceException(UNKNOWN_UNION_VARIANT, cause, unionType, UnsafeArg.of("unknownVariant", variant))
                : new ServiceException(UNKNOWN_UNION_VARIANT, cause, unionType);
    }

    /** Returns a serializer for the Conjure JSON wire format. */
    public static Encoding json() {
        return new AbstractJacksonEncoding(configure(ObjectMappers.newServerObjectMapper())) {
            private static final String CONTENT_TYPE = "application/json";

            @Override
            public String getContentType() {
                return CONTENT_TYPE;
            }
        };
    }

    /** Returns a serializer for the Conjure CBOR wire format. */
    public static Encoding cbor() {
        return new AbstractJacksonEncoding(configure(ObjectMappers.newCborServerObjectMapper())) {
            private static final String CONTENT_TYPE = "application/cbor";

            @Override
            public String getContentType() {
                return CONTENT_TYPE;
            }
        };
    }

    /** Returns a serializer for the Conjure Smile wire format. */
    public static Encoding smile() {
        return new AbstractJacksonEncoding(configure(ObjectMappers.newSmileServerObjectMapper())) {
            private static final String CONTENT_TYPE = "application/x-jackson-smile";

            @Override
            public String getContentType() {
                return CONTENT_TYPE;
            }
        };
    }

    private static ObjectMapper configure(ObjectMapper mapper) {
        // See documentation on Encoding.Serializer#serialize: Implementations must not close the stream.
        return mapper.registerModule(new UnknownUnionVariantsModule())
                .disable(JsonGenerator.Feature.AUTO_CLOSE_TARGET)
                // Avoid flushing, allowing us to set content-length if the length is below the buffer size.
                .disable(JsonGenerator.Feature.FLUSH_PASSED_TO_STREAM);
    }
}
