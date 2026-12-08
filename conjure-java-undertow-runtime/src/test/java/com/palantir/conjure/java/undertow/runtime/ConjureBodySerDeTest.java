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

import com.google.common.collect.ImmutableList;
import com.palantir.conjure.java.undertow.HttpServerExchanges;
import com.palantir.conjure.java.undertow.lib.BodySerDe;
import com.palantir.conjure.java.undertow.lib.TypeMarker;
import com.palantir.logsafe.Preconditions;
import com.palantir.logsafe.exceptions.SafeIllegalArgumentException;
import io.undertow.server.HttpServerExchange;
import io.undertow.util.Headers;
import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

public class ConjureBodySerDeTest {

    private static final TypeMarker<String> TYPE = new TypeMarker<String>() {};
    private static final String SMILE = "application/x-jackson-smile";
    private static final String CBOR = "application/cbor";

    @Test
    public void testRequestContentType() throws IOException {
        Encoding json = new StubEncoding("application/json");
        Encoding plain = new StubEncoding("text/plain");

        HttpServerExchange exchange = HttpServerExchanges.createStub();
        exchange.getRequestHeaders().put(Headers.CONTENT_TYPE, "text/plain");
        BodySerDe serializers = new ConjureBodySerDe(ImmutableList.of(json, plain));
        String value = serializers.deserializer(TYPE).deserialize(exchange);
        assertThat(value).isEqualTo(plain.getContentType());
    }

    @Test
    public void testRequestDefaultContentType_advertisesAcceptedRequestContentTypes() throws IOException {
        Encoding json = new StubEncoding("application/json");
        Encoding plain = new StubEncoding(SMILE);

        HttpServerExchange exchange = HttpServerExchanges.createStub();
        exchange.getRequestHeaders().put(Headers.CONTENT_TYPE, "application/json");
        exchange.getRequestHeaders().put(Headers.ACCEPT, "text/plain, application/json");
        BodySerDe serializers = new ConjureBodySerDe(ImmutableList.of(json, plain, new StubEncoding(SMILE)));
        assertThat(serializers.deserializer(TYPE).deserialize(exchange)).isEqualTo(json.getContentType());
        assertThat(exchange.getResponseHeaders().get(Headers.ACCEPT)).containsExactly("application/json, " + SMILE);
    }

    @Test
    public void testRequestDefaultContentType_noAccept_advertises() throws IOException {
        HttpServerExchange exchange = HttpServerExchanges.createStub();
        exchange.getRequestHeaders().put(Headers.CONTENT_TYPE, "application/json");
        BodySerDe serializers =
                new ConjureBodySerDe(ImmutableList.of(new StubEncoding("application/json"), new StubEncoding(SMILE)));
        serializers.deserializer(TYPE).deserialize(exchange);
        assertThat(exchange.getResponseHeaders().get(Headers.ACCEPT)).containsExactly("application/json, " + SMILE);
    }

    @Test
    public void testRequestDefaultContentType_onlyAcceptsDefault_doesNotAdvertise() throws IOException {
        HttpServerExchange exchange = HttpServerExchanges.createStub();
        exchange.getRequestHeaders().put(Headers.CONTENT_TYPE, "application/json");
        exchange.getRequestHeaders().put(Headers.ACCEPT, "application/json");
        BodySerDe serializers =
                new ConjureBodySerDe(ImmutableList.of(new StubEncoding("application/json"), new StubEncoding(SMILE)));
        serializers.deserializer(TYPE).deserialize(exchange);
        assertThat(exchange.getResponseHeaders().contains(Headers.ACCEPT)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "application/octet-stream",
                "*/*",
                "application/json, text/plain;q=0",
                "application/json,*/*",
                " "
            })
    public void testRequestDefaultContentType_acceptsOtherTypes_advertises(String accept) throws IOException {
        HttpServerExchange exchange = HttpServerExchanges.createStub();
        exchange.getRequestHeaders().put(Headers.CONTENT_TYPE, "application/json");
        exchange.getRequestHeaders().put(Headers.ACCEPT, accept);
        BodySerDe serializers =
                new ConjureBodySerDe(ImmutableList.of(new StubEncoding("application/json"), new StubEncoding(SMILE)));
        serializers.deserializer(TYPE).deserialize(exchange);
        assertThat(exchange.getResponseHeaders().get(Headers.ACCEPT)).containsExactly("application/json, " + SMILE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"application/json", " Application/JSON ; q=1 ", "application/json, application/json", ","})
    public void testNamesOnlyDefaultMediaType(String accept) {
        assertThat(ConjureBodySerDe.namesOtherMediaType(accept, "application/json"))
                .isFalse();
    }

    @Test
    public void testRequestEncodingsSharingContentType_doesNotAdvertise() throws IOException {
        HttpServerExchange exchange = HttpServerExchanges.createStub();
        exchange.getRequestHeaders().put(Headers.CONTENT_TYPE, "application/json");
        BodySerDe serializers = new ConjureBodySerDe(
                ImmutableList.of(new StubEncoding("application/json"), new StubEncoding("application/json")));
        serializers.deserializer(TYPE).deserialize(exchange);
        assertThat(exchange.getResponseHeaders().contains(Headers.ACCEPT)).isFalse();
    }

    @Test
    public void testRequestJsonNotFirstEncoding_advertises() throws IOException {
        HttpServerExchange exchange = HttpServerExchanges.createStub();
        exchange.getRequestHeaders().put(Headers.CONTENT_TYPE, "application/json");
        BodySerDe serializers =
                new ConjureBodySerDe(ImmutableList.of(new StubEncoding(SMILE), new StubEncoding("application/json")));
        serializers.deserializer(TYPE).deserialize(exchange);
        assertThat(exchange.getResponseHeaders().get(Headers.ACCEPT)).containsExactly(SMILE + ", application/json");
    }

    @Test
    public void testRequestFirstEncodingNotJson_doesNotAdvertise() throws IOException {
        HttpServerExchange exchange = HttpServerExchanges.createStub();
        exchange.getRequestHeaders().put(Headers.CONTENT_TYPE, SMILE);
        BodySerDe serializers =
                new ConjureBodySerDe(ImmutableList.of(new StubEncoding(SMILE), new StubEncoding("application/json")));
        serializers.deserializer(TYPE).deserialize(exchange);
        assertThat(exchange.getResponseHeaders().contains(Headers.ACCEPT)).isFalse();
    }

    @Test
    public void testNamesOtherMediaTypeWithParametersInLaterRanges() {
        assertThat(ConjureBodySerDe.namesOtherMediaType("application/json, application/json;q=0.5", "application/json"))
                .isFalse();
        assertThat(ConjureBodySerDe.namesOtherMediaType("application/json, text/plain;q=0.5", "application/json"))
                .isTrue();
    }

    @Test
    public void testRequestNonDefaultContentType_doesNotAdvertise() throws IOException {
        HttpServerExchange exchange = HttpServerExchanges.createStub();
        exchange.getRequestHeaders().put(Headers.CONTENT_TYPE, SMILE);
        BodySerDe serializers =
                new ConjureBodySerDe(ImmutableList.of(new StubEncoding("application/json"), new StubEncoding(SMILE)));
        serializers.deserializer(TYPE).deserialize(exchange);
        assertThat(exchange.getResponseHeaders().contains(Headers.ACCEPT)).isFalse();
    }

    @Test
    public void testRequestSingleEncoding_doesNotAdvertise() throws IOException {
        HttpServerExchange exchange = HttpServerExchanges.createStub();
        exchange.getRequestHeaders().put(Headers.CONTENT_TYPE, "application/json");
        exchange.getRequestHeaders().put(Headers.ACCEPT, "application/json, text/plain");
        BodySerDe serializers = new ConjureBodySerDe(ImmutableList.of(new StubEncoding("application/json")));
        serializers.deserializer(TYPE).deserialize(exchange);
        assertThat(exchange.getResponseHeaders().contains(Headers.ACCEPT)).isFalse();
    }

    @Test
    public void testUnsupportedRequestContentType_advertisesAcceptedRequestContentTypes() {
        HttpServerExchange exchange = HttpServerExchanges.createStub();
        exchange.getRequestHeaders().put(Headers.CONTENT_TYPE, "application/unknown");
        BodySerDe serializers = new ConjureBodySerDe(ImmutableList.of(new StubEncoding("application/json")));
        assertThatThrownBy(() -> serializers.deserializer(TYPE).deserialize(exchange))
                .isInstanceOf(FrameworkException.class);
        assertThat(exchange.getResponseHeaders().get(Headers.ACCEPT)).containsExactly("application/json");
    }

    @Test
    public void testRequestOnlyAdvertisesSpecifiedContentTypes() throws IOException {
        HttpServerExchange exchange = HttpServerExchanges.createStub();
        exchange.getRequestHeaders().put(Headers.CONTENT_TYPE, "application/json");
        BodySerDe serializers = new ConjureBodySerDe(ImmutableList.of(
                new StubEncoding("application/json"), new StubEncoding(CBOR), new StubEncoding(SMILE)));
        serializers.deserializer(TYPE).deserialize(exchange);
        assertThat(exchange.getResponseHeaders().get(Headers.ACCEPT)).containsExactly("application/json, " + SMILE);
    }

    @Test
    public void testRequestOnlyUnspecifiedAlternatives_doesNotAdvertise() throws IOException {
        HttpServerExchange exchange = HttpServerExchanges.createStub();
        exchange.getRequestHeaders().put(Headers.CONTENT_TYPE, "application/json");
        BodySerDe serializers =
                new ConjureBodySerDe(ImmutableList.of(new StubEncoding("application/json"), new StubEncoding(CBOR)));
        serializers.deserializer(TYPE).deserialize(exchange);
        assertThat(exchange.getResponseHeaders().contains(Headers.ACCEPT)).isFalse();
    }

    @Test
    public void testUnsupportedRequestContentType_noSpecifiedEncodings_doesNotAdvertise() {
        HttpServerExchange exchange = HttpServerExchanges.createStub();
        exchange.getRequestHeaders().put(Headers.CONTENT_TYPE, "application/unknown");
        BodySerDe serializers = new ConjureBodySerDe(ImmutableList.of(new StubEncoding("text/plain")));
        assertThatThrownBy(() -> serializers.deserializer(TYPE).deserialize(exchange))
                .isInstanceOf(FrameworkException.class);
        assertThat(exchange.getResponseHeaders().contains(Headers.ACCEPT)).isFalse();
    }

    @Test
    public void testRequestNoContentType() {
        HttpServerExchange exchange = HttpServerExchanges.createStub();
        BodySerDe serializers = new ConjureBodySerDe(ImmutableList.of(new StubEncoding("application/json")));
        assertThatThrownBy(() -> serializers.deserializer(TYPE).deserialize(exchange))
                .isInstanceOf(SafeIllegalArgumentException.class)
                .hasMessageContaining("Request is missing Content-Type header");
    }

    @Test
    public void testUnsupportedRequestContentType() {
        HttpServerExchange exchange = HttpServerExchanges.createStub();
        exchange.getRequestHeaders().put(Headers.CONTENT_TYPE, "application/unknown");
        BodySerDe serializers = new ConjureBodySerDe(ImmutableList.of(new StubEncoding("application/json")));
        assertThatThrownBy(() -> serializers.deserializer(TYPE).deserialize(exchange))
                .isInstanceOf(FrameworkException.class)
                .hasMessageContaining("Unsupported Content-Type");
    }

    @Test
    public void testUnsupportedBinaryRequestContentType() {
        HttpServerExchange exchange = HttpServerExchanges.createStub();
        exchange.getRequestHeaders().put(Headers.CONTENT_TYPE, "application/unknown");
        BodySerDe serializers = new ConjureBodySerDe(ImmutableList.of(new StubEncoding("application/json")));
        assertThatThrownBy(() -> serializers.deserializeInputStream(exchange))
                .isInstanceOf(FrameworkException.class)
                .hasMessageContaining("Unsupported Content-Type");
    }

    @Test
    public void testBinaryRequestContentType_caseInsensitive() {
        HttpServerExchange exchange = HttpServerExchanges.createStub();
        exchange.getRequestHeaders().put(Headers.CONTENT_TYPE, "Application/Octet-Stream");
        BodySerDe serializers = new ConjureBodySerDe(ImmutableList.of(new StubEncoding("application/octet-stream")));
        // Test that no "Unsupported Content-Type" exception is thrown
        serializers.deserializeInputStream(exchange);
    }

    @Test
    public void testResponseContentType() throws IOException {
        Encoding json = new StubEncoding("application/json");
        Encoding plain = new StubEncoding("text/plain");

        HttpServerExchange exchange = HttpServerExchanges.createStub();
        exchange.getRequestHeaders().put(Headers.ACCEPT, "text/plain");
        BodySerDe serializers = new ConjureBodySerDe(ImmutableList.of(json, plain));
        serializers.serializer(TYPE).serialize("test", exchange);
        assertThat(exchange.getResponseHeaders().getFirst(Headers.CONTENT_TYPE)).isSameAs(plain.getContentType());
    }

    @Test
    public void testResponseContentType_singleHeader() throws IOException {
        Encoding json = new StubEncoding("application/json");
        Encoding plain = new StubEncoding("text/plain");

        HttpServerExchange exchange = HttpServerExchanges.createStub();
        exchange.getRequestHeaders().put(Headers.ACCEPT, "application/unknown, text/plain, application/json");
        BodySerDe serializers = new ConjureBodySerDe(ImmutableList.of(json, plain));
        serializers.serializer(TYPE).serialize("test", exchange);
        assertThat(exchange.getResponseHeaders().getFirst(Headers.CONTENT_TYPE)).isSameAs(plain.getContentType());
    }

    @Test
    public void testResponseNoContentType() throws IOException {
        Encoding json = new StubEncoding("application/json");
        Encoding plain = new StubEncoding("text/plain");

        HttpServerExchange exchange = HttpServerExchanges.createStub();
        BodySerDe serializers = new ConjureBodySerDe(ImmutableList.of(json, plain));
        serializers.serializer(TYPE).serialize("test", exchange);
        assertThat(exchange.getResponseHeaders().getFirst(Headers.CONTENT_TYPE)).isEqualTo(json.getContentType());
    }

    @Test
    public void testResponseUnknownContentType() throws IOException {
        Encoding json = new StubEncoding("application/json");
        Encoding plain = new StubEncoding("text/plain");

        HttpServerExchange exchange = HttpServerExchanges.createStub();
        exchange.getRequestHeaders().put(Headers.ACCEPT, "application/unknown");
        BodySerDe serializers = new ConjureBodySerDe(ImmutableList.of(json, plain));
        serializers.serializer(TYPE).serialize("test", exchange);
        assertThat(exchange.getResponseHeaders().getFirst(Headers.CONTENT_TYPE)).isEqualTo(json.getContentType());
    }

    /** Deserializes requests as the configured content type. */
    public static final class StubEncoding implements Encoding {

        private final String contentType;

        StubEncoding(String contentType) {
            this.contentType = contentType;
        }

        @Override
        public <T> Serializer<T> serializer(TypeMarker<T> _type) {
            return (_value, _output) -> {
                // nop
            };
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> Deserializer<T> deserializer(TypeMarker<T> type) {
            return _input -> {
                Preconditions.checkArgument(TYPE.equals(type), "This stub encoding only supports String");
                return (T) getContentType();
            };
        }

        @Override
        public String getContentType() {
            return contentType;
        }

        @Override
        public boolean supportsContentType(String input) {
            return contentType.equals(input);
        }

        @Override
        public String toString() {
            return "StubEncoding{" + contentType + '}';
        }
    }
}
