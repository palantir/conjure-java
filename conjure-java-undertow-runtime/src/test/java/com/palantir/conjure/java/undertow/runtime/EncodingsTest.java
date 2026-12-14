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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.palantir.conjure.java.lib.Bytes;
import com.palantir.conjure.java.serialization.ObjectMappers;
import com.palantir.conjure.java.undertow.lib.TypeMarker;
import com.palantir.logsafe.Preconditions;
import com.palantir.logsafe.exceptions.SafeIllegalArgumentException;
import com.palantir.logsafe.exceptions.SafeNullPointerException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class EncodingsTest {

    private final Encoding json = Encodings.json();
    private final Encoding cbor = Encodings.cbor();
    private final Encoding smile = Encodings.smile();

    // TODO(rfink): Wire tests for JSON serializer

    @Test
    void json_supportsContentType() {
        assertThat(json.supportsContentType("application/json")).isTrue();
        assertThat(json.supportsContentType("application/json; charset=utf-8")).isTrue();
        assertThat(json.supportsContentType("Application/json")).isTrue();
        assertThat(json.supportsContentType("application/Json")).isTrue();

        assertThat(json.supportsContentType("application/unknown")).isFalse();
    }

    @Test
    void json_deserialize_throwsDeserializationErrorsAsIllegalArgumentException() {
        assertThatThrownBy(() -> deserialize(asStream("\"2018-08-bogus\""), new TypeMarker<OffsetDateTime>() {}))
                .isInstanceOf(FrameworkException.class)
                .hasMessageContaining("Failed to deserialize")
                .matches(exception -> ((FrameworkException) exception).getStatusCode() == 422, "Expected 422 status");
    }

    @Test
    void json_deserialize_missingField() {
        assertThatThrownBy(() -> deserialize(asStream("{\"value\":null}"), new TypeMarker<SimpleObject>() {}))
                .isInstanceOf(FrameworkException.class)
                .hasMessageContaining("Failed to deserialize")
                .matches(exception -> ((FrameworkException) exception).getStatusCode() == 422, "Expected 422 status");
    }

    @Test
    void json_deserialize_invalidToken() {
        assertThatThrownBy(() -> deserialize(asStream("{\"invalid\"}"), new TypeMarker<SimpleObject>() {}))
                // SafeIllegalArgumentException is mapped to a 400 response status
                .isInstanceOf(SafeIllegalArgumentException.class)
                .hasMessageContaining("Failed to parse request due to malformed content");
    }

    /** Approximation of a generated bean object. */
    @JsonDeserialize(builder = SimpleObject.Builder.class)
    public static final class SimpleObject {

        private String value;

        private SimpleObject(String value) {
            this.value = Preconditions.checkNotNull(value, "value");
        }

        @JsonProperty("value")
        public String getValue() {
            return value;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (other == null || getClass() != other.getClass()) {
                return false;
            }
            SimpleObject that = (SimpleObject) other;
            return value.equals(that.value);
        }

        @Override
        public int hashCode() {
            return Objects.hashCode(value);
        }

        public static Builder builder() {
            return new Builder();
        }

        public static final class Builder {
            private String value;

            private Builder() {}

            @JsonSetter("value")
            public Builder value(String val) {
                this.value = Preconditions.checkNotNull(val, "value");
                return this;
            }

            public SimpleObject build() {
                return new SimpleObject(value);
            }
        }
    }

    @Test
    public void json_serialize_rejectsNulls() {
        assertThatThrownBy(() -> serialize(null /* under test: null value throws */, null /* unused stream */))
                .isInstanceOf(SafeNullPointerException.class);
    }

    @Test
    public void json_deserialize_rejectsNulls() throws IOException {
        // TODO(rfink): Do we need to test this for all primitive types?
        assertThatThrownBy(() -> deserialize(asStream("null"), new TypeMarker<String>() {}))
                .isInstanceOf(SafeIllegalArgumentException.class);
        assertThat(deserialize(asStream("null"), new TypeMarker<Optional<String>>() {}))
                .isEmpty();
    }

    @Test
    public void json_serialize_doesNotCloseOutputStream() throws IOException {
        OutputStream outputStream = mock(OutputStream.class);
        serialize("test", outputStream);
        verify(outputStream, never()).close();
    }

    @Test
    @SuppressWarnings("InputStreamSlowMultibyteRead")
    void json_deserialize_largeStringsExceedConstraints() {
        int length = 100 * 1024 * 1024;
        InputStream jsonStringStream = new InputStream() {
            int position = 0;

            // test code
            @Override
            public int read() {
                if (position == 0 || position == length + 1) {
                    position++;
                    return 0x22; // "
                }
                if (position <= length) {
                    position++;
                    return 0x30; // 0
                }
                return -1; // EOF
            }
        };
        assertThatThrownBy(() -> deserialize(jsonStringStream, new TypeMarker<String>() {}))
                .isInstanceOfSatisfying(
                        FrameworkException.class,
                        frameworkException -> assertThat(frameworkException)
                                .hasMessageContaining("Stream constraint violation")
                                .extracting(FrameworkException::getStatusCode)
                                .isEqualTo(422));
    }

    @Test
    void cbor_supportsContentType() {
        assertThat(cbor.supportsContentType("application/cbor")).isTrue();
        assertThat(cbor.supportsContentType("application/cbor; charset=utf-8")).isTrue();
        assertThat(cbor.supportsContentType("Application/cbor")).isTrue();
        assertThat(cbor.supportsContentType("application/Cbor")).isTrue();

        assertThat(cbor.supportsContentType("application/unknown")).isFalse();
    }

    @Test
    void smile_supportsContentType() {
        assertThat(smile.supportsContentType("application/x-jackson-smile")).isTrue();
        assertThat(smile.supportsContentType("application/x-jackson-smile; charset=utf-8"))
                .isTrue();
        assertThat(smile.supportsContentType("Application/x-jackson-smile")).isTrue();
        assertThat(smile.supportsContentType("application/unknown")).isFalse();
    }

    @Test
    void any_deserializesDifferentlyBetweenJsonAndSmile() throws IOException {
        UUID id = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");
        Map<String, Object> request = Map.of(
                "uuid",
                id,
                "bytes",
                Bytes.from(new byte[] {1, 2, 3}),
                "nan",
                Double.NaN,
                "float",
                1.5f,
                "bigDecimal",
                new BigDecimal("1.25"));

        TypeMarker<Map<String, Object>> mapOfAny = new TypeMarker<>() {};

        // Call #1: Dialogue sends JSON -> Undertow deserializes JSON
        byte[] jsonWire = ObjectMappers.newClientObjectMapper().writeValueAsBytes(request);
        Map<String, Object> fromJson = json.deserializer(mapOfAny).deserialize(new ByteArrayInputStream(jsonWire));

        // Call #2: Dialogue sends Smile -> Undertow deserializes Smile
        byte[] smileWire = ObjectMappers.newClientSmileMapper().writeValueAsBytes(request);
        Map<String, Object> fromSmile = smile.deserializer(mapOfAny).deserialize(new ByteArrayInputStream(smileWire));
        Map<String, Object> fromSmileAgain =
                smile.deserializer(mapOfAny).deserialize(new ByteArrayInputStream(smileWire));

        // 1. Different Java types on the server for the exact same client request
        assertThat(fromJson.get("uuid")).isInstanceOf(String.class).isEqualTo(id.toString());
        assertThat(fromSmile.get("uuid")).isInstanceOf(byte[].class);

        assertThat(fromJson.get("bytes")).isInstanceOf(String.class).isEqualTo("AQID");
        assertThat(fromSmile.get("bytes")).isInstanceOf(byte[].class);

        assertThat(fromJson.get("nan")).isInstanceOf(String.class).isEqualTo("NaN");
        assertThat(fromSmile.get("nan")).isInstanceOf(Double.class).isEqualTo(Double.NaN);

        assertThat(fromJson.get("float")).isInstanceOf(Double.class).isEqualTo(1.5d);
        assertThat(fromSmile.get("float")).isInstanceOf(Float.class).isEqualTo(1.5f);

        assertThat(fromJson.get("bigDecimal")).isInstanceOf(Double.class).isEqualTo(1.25d);
        assertThat(fromSmile.get("bigDecimal")).isInstanceOf(BigDecimal.class).isEqualTo(new BigDecimal("1.25"));

        // 2. Two identical Smile requests are not .equals() (byte[] identity equality)
        assertThat(fromSmile).isNotEqualTo(fromSmileAgain);

        // 3. Re-serializing to JSON silently corrupts UUID into Base64
        String jsonReencoded = ObjectMappers.newServerObjectMapper().writeValueAsString(fromJson.get("uuid"));
        String smileReencoded = ObjectMappers.newServerObjectMapper().writeValueAsString(fromSmile.get("uuid"));
        assertThat(jsonReencoded).isEqualTo("\"550e8400-e29b-41d4-a716-446655440000\"");
        assertThat(smileReencoded).isEqualTo("\"VQ6EAOKbQdSnFkRmVUQAAA==\"");
    }

    @Test
    void externalImport_stringFallback_silentlyCorruptsUuidToBase64InSmile() throws IOException {
        UUID id = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");

        byte[] jsonWire = ObjectMappers.newClientObjectMapper().writeValueAsBytes(id);
        assertThat(json.deserializer(new TypeMarker<String>() {}).deserialize(new ByteArrayInputStream(jsonWire)))
                .isEqualTo("550e8400-e29b-41d4-a716-446655440000");

        byte[] smileWire = ObjectMappers.newClientSmileMapper().writeValueAsBytes(id);
        assertThat(smile.deserializer(new TypeMarker<String>() {}).deserialize(new ByteArrayInputStream(smileWire)))
                .isEqualTo("VQ6EAOKbQdSnFkRmVUQAAA==");
    }

    private static InputStream asStream(String data) {
        return new ByteArrayInputStream(data.getBytes(StandardCharsets.UTF_8));
    }

    private void serialize(Object object, OutputStream stream) throws IOException {
        json.serializer(new TypeMarker<Object>() {}).serialize(object, stream);
    }

    private <T> T deserialize(InputStream stream, TypeMarker<T> token) throws IOException {
        return json.deserializer(token).deserialize(stream);
    }
}
