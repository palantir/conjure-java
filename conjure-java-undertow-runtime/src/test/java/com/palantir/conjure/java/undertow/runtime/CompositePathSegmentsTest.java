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

import static org.assertj.core.api.Assertions.assertThat;

import com.google.common.collect.Iterables;
import com.palantir.conjure.java.undertow.lib.Endpoint;
import io.undertow.Undertow;
import io.undertow.UndertowOptions;
import io.undertow.server.handlers.ResponseCodeHandler;
import io.undertow.util.Methods;
import io.undertow.util.PathTemplateMatch;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

public final class CompositePathSegmentsTest {

    private Undertow server;
    private int port;

    @BeforeEach
    public void before() {
        server = Undertow.builder()
                .addHttpListener(0, "localhost")
                // As configured by servers that allow encoded slashes in parameters
                .setServerOption(UndertowOptions.DECODE_URL, false)
                .setHandler(ConjureHandler.builder()
                        .services(EndpointService.of(Endpoint.builder()
                                .method(Methods.GET)
                                .template("/tiles/{y}.{format}")
                                .serviceName("TileService")
                                .name("getTile")
                                .handler(exchange -> {
                                    Map<String, String> params = exchange.getAttachment(
                                                    PathTemplateMatch.ATTACHMENT_KEY)
                                            .getParameters();
                                    exchange.getResponseSender().send(params.get("y") + "|" + params.get("format"));
                                })
                                .build()))
                        .services(EndpointService.of(
                                endpoint("/stress/{a}-{b}-{c}.json", 200),
                                endpoint("/files/{id}.png", 201),
                                endpoint("/files/{id}.json", 202),
                                endpoint("/files/{id}", 203),
                                endpoint("/mid/{a}.json/{b}", 200),
                                endpoint("/fallback/{id}.png", 200)))
                        .fallback(ConjureHandler.builder()
                                .services(EndpointService.of(Endpoint.builder()
                                        .method(Methods.GET)
                                        .template("/fallback/{id}")
                                        .serviceName("FallbackService")
                                        .name("fallback")
                                        .handler(exchange -> exchange.getResponseSender()
                                                .send(exchange.getAttachment(PathTemplateMatch.ATTACHMENT_KEY)
                                                        .getParameters()
                                                        .get("id")))
                                        .build()))
                                .build())
                        .build())
                .build();
        server.start();
        port = ((InetSocketAddress)
                        Iterables.getOnlyElement(server.getListenerInfo()).getAddress())
                .getPort();
    }

    @AfterEach
    public void after() {
        server.stop();
    }

    @Test
    public void splitsCompositeSegmentAtLastLiteral() throws IOException {
        HttpURLConnection connection = execute("/tiles/a.b.png");
        assertThat(connection.getResponseCode()).isEqualTo(200);
        assertThat(new String(connection.getInputStream().readAllBytes(), StandardCharsets.UTF_8))
                .isEqualTo("a.b|png");
    }

    @Test
    public void splitsEmptyValues() throws IOException {
        assertThat(body("/tiles/.png")).isEqualTo("|png");
        assertThat(body("/tiles/a.")).isEqualTo("a|");
    }

    @Test
    public void matchesDecodedValues() throws IOException {
        // An encoded literal (%2E), slash and non-ASCII character
        assertThat(body("/tiles/%C3%A9%2Fx%2Epng")).isEqualTo("é/x|png");
        // Decoded exactly once: %252F would become / if decoded twice
        assertThat(body("/tiles/a%252Fb.png")).isEqualTo("a%2Fb|png");
    }

    @Test
    public void unmatchedCompositeSegmentFallsThroughStillEncoded() throws IOException {
        assertThat(body("/fallback/a%2Fb.txt")).isEqualTo("a/b.txt");
    }

    @Test
    public void unmatchedCompositeSegmentIsNotFound() throws IOException {
        assertThat(execute("/tiles/5").getResponseCode()).isEqualTo(404);
    }

    @Test
    @Timeout(5)
    public void longUnmatchedCompositeSegmentIsNotFoundQuickly() throws IOException {
        assertThat(execute("/stress/" + "-".repeat(10_000) + ".jso").getResponseCode())
                .isEqualTo(404);
        assertThat(execute("/stress/" + "-".repeat(10_000) + "x.json").getResponseCode())
                .isEqualTo(200);
    }

    @Test
    public void dispatchesRoutesThatDifferOnlyInLiterals() throws IOException {
        assertThat(execute("/files/a.png").getResponseCode()).isEqualTo(201);
        assertThat(execute("/files/a.json").getResponseCode()).isEqualTo(202);
        assertThat(execute("/files/a.txt").getResponseCode()).isEqualTo(203);
    }

    @Test
    public void answersOptionsForCompositeSegmentFollowedByParameter() throws IOException {
        HttpURLConnection connection = execute("/mid/a.json/b");
        connection.setRequestMethod("OPTIONS");
        assertThat(connection.getResponseCode()).isEqualTo(204);
    }

    private HttpURLConnection execute(String path) throws IOException {
        return (HttpURLConnection) new URL("http://localhost:" + port + path).openConnection();
    }

    private String body(String path) throws IOException {
        return new String(execute(path).getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }

    private static Endpoint endpoint(String template, int code) {
        return Endpoint.builder()
                .method(Methods.GET)
                .template(template)
                .serviceName("TestService")
                .name(template)
                .handler(new ResponseCodeHandler(code))
                .build();
    }
}
