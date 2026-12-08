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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.common.util.concurrent.AbstractFuture;
import com.google.common.util.concurrent.SettableFuture;
import com.palantir.conjure.java.undertow.lib.Endpoint;
import com.palantir.conjure.java.undertow.lib.ReturnValueWriter;
import io.undertow.Undertow;
import io.undertow.server.HttpHandler;
import io.undertow.server.HttpServerExchange;
import io.undertow.util.Methods;
import io.undertow.util.SameThreadExecutor;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.xnio.XnioExecutor;
import org.xnio.XnioIoThread;

final class ConjureAsyncRequestProcessingTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private final ConjureAsyncRequestProcessing async =
            new ConjureAsyncRequestProcessing(TIMEOUT, ConjureExceptions.INSTANCE);

    /**
     * Completes the future while the callback is being registered. With {@code blocking} the endpoint runs on a worker
     * thread behind {@link ConjureHandler}'s BlockingHandler, otherwise it runs directly on the IO thread.
     */
    @ParameterizedTest(name = "blocking={0}")
    @ValueSource(booleans = {true, false})
    void writesOnWorkerWhenFutureCompletesWhileRegisteringCallback(boolean blocking) throws Exception {
        CompletesOnLateListenerFuture future = new CompletesOnLateListenerFuture();
        AtomicReference<Boolean> registeredInIoThread = new AtomicReference<>();
        AtomicReference<Boolean> writtenInIoThread = new AtomicReference<>();
        AtomicReference<Boolean> writtenInsideCompletion = new AtomicReference<>();
        ReturnValueWriter<String> writer = (value, exchange) -> {
            writtenInIoThread.set(exchange.isInIoThread());
            writtenInsideCompletion.set(future.isCompleting());
            exchange.getResponseSender().send(value);
        };
        HttpHandler endpointHandler = exchange -> {
            registeredInIoThread.set(exchange.isInIoThread());
            async.register(future, writer, exchange);
            // Any listener added from here on is added after the endpoint returns, which is when the callback is
            // registered. Completing the future at that point exercises the race between callback registration and
            // future completion.
            future.arm();
        };

        Undertow server = Undertow.builder()
                .addHttpListener(0, "localhost")
                .setHandler(blocking ? conjureHandler("/async", endpointHandler) : endpointHandler)
                .build();
        server.start();
        try {
            HttpResponse<String> response = HttpClient.newHttpClient()
                    .send(
                            HttpRequest.newBuilder(uri(server, "/async"))
                                    .timeout(TIMEOUT.multipliedBy(2))
                                    .build(),
                            HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.body()).isEqualTo(CompletesOnLateListenerFuture.VALUE);
        } finally {
            server.stop();
        }

        assertThat(registeredInIoThread.get()).isEqualTo(!blocking);
        assertThat(future.completedFromLateListener()).isTrue();
        assertThat(writtenInIoThread.get()).isFalse();
        // The response must be written from the server task pool, not inline from whatever completed the future.
        assertThat(writtenInsideCompletion.get()).isFalse();
    }

    @Test
    void registersCallbackOnCurrentThread() throws IOException {
        HttpServerExchange exchange = mockExchange();
        async.register(SettableFuture.<String>create(), (_value, _exchange) -> {}, exchange);
        verify(exchange).dispatch(eq(SameThreadExecutor.INSTANCE), any(Runnable.class));
        verify(exchange, never()).dispatch(any(Runnable.class));
    }

    private static HttpHandler conjureHandler(String path, HttpHandler handler) {
        return ConjureHandler.builder()
                .services(EndpointService.of(Endpoint.builder()
                        .method(Methods.GET)
                        .template(path)
                        .serviceName("TestService")
                        .name("async")
                        .handler(handler)
                        .build()))
                .build();
    }

    private static URI uri(Undertow server, String path) {
        int port = ((InetSocketAddress) server.getListenerInfo().get(0).getAddress()).getPort();
        return URI.create("http://localhost:" + port + path);
    }

    private static HttpServerExchange mockExchange() {
        HttpServerExchange exchange = mock(HttpServerExchange.class);
        XnioIoThread ioThread = mock(XnioIoThread.class);
        when(exchange.getIoThread()).thenReturn(ioThread);
        when(ioThread.executeAfter(any(Runnable.class), anyLong(), any())).thenReturn(mock(XnioExecutor.Key.class));
        return exchange;
    }

    /**
     * Completes itself, inline, the first time a listener is added after {@link #arm()} is called. Tracks whether the
     * completion is in progress on the current thread so tests can detect work that runs on the completer's stack.
     */
    private static final class CompletesOnLateListenerFuture extends AbstractFuture<String> {
        static final String VALUE = "completed while registering callback";

        private final AtomicBoolean armed = new AtomicBoolean();
        private final AtomicBoolean completedFromLateListener = new AtomicBoolean();
        private final ThreadLocal<Boolean> completing = ThreadLocal.withInitial(() -> false);

        void arm() {
            armed.set(true);
        }

        boolean isCompleting() {
            return completing.get();
        }

        boolean completedFromLateListener() {
            return completedFromLateListener.get();
        }

        @Override
        public void addListener(Runnable listener, Executor executor) {
            super.addListener(listener, executor);
            if (armed.get() && !isDone()) {
                completing.set(true);
                try {
                    completedFromLateListener.set(set(VALUE));
                } finally {
                    completing.remove();
                }
            }
        }
    }
}
