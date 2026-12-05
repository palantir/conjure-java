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

import com.google.common.collect.ListMultimap;
import com.google.common.collect.MultimapBuilder;
import com.google.common.collect.Multimaps;
import io.undertow.UndertowOptions;
import io.undertow.server.HttpHandler;
import io.undertow.server.RoutingHandler;
import io.undertow.util.HttpString;
import io.undertow.util.PathTemplateMatch;
import io.undertow.util.URLUtils;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import javax.annotation.Nullable;

/**
 * Registers routes with Undertow, adding support for path segments that mix literals and parameters, e.g.
 * {@code {id}.{format}}. Undertow routes each such segment as a single parameter, then a dispatcher splits its value
 * and calls the first route whose literals fit.
 */
final class CompositePathSegments {

    private static final Pattern VARIABLE = Pattern.compile("\\{([^{}]+)}");

    // Keyed by method and the template Undertow sees, so routes it can't tell apart share one dispatcher
    private final ListMultimap<String, Route> routes =
            MultimapBuilder.linkedHashKeys().arrayListValues().build();

    void add(HttpString method, String template, HttpHandler handler) {
        Route route = Route.of(method, template, handler);
        routes.put(method + " " + route.routingTemplate(), route);
    }

    void register(RoutingHandler routingHandler, HttpHandler fallback) {
        for (List<Route> group : Multimaps.asMap(routes).values()) {
            Route first = group.get(0);
            if (group.size() == 1 && first.plain()) {
                routingHandler.add(first.method(), first.template(), first.handler());
                continue;
            }
            // Most specific first, so e.g. {id}.json is tried before {id}
            group.sort(Comparator.comparingInt(Route::literalLength).reversed());
            routingHandler.add(first.method(), first.routingTemplate(), exchange -> {
                Map<String, String> params =
                        exchange.getAttachment(PathTemplateMatch.ATTACHMENT_KEY).getParameters();
                // Match on decoded copies, leaving the request untouched until a route fits
                boolean encoded = !exchange.getConnection().getUndertowOptions().get(UndertowOptions.DECODE_URL, true);
                List<String> values = IntStream.range(0, first.segments().size())
                        .mapToObj(i -> params.get("_" + i))
                        .map(value ->
                                encoded ? URLUtils.decode(value, "UTF-8", true, false, new StringBuilder()) : value)
                        .toList();
                for (Route route : group) {
                    Map<String, String> matched = route.match(values);
                    if (matched != null) {
                        // Decode the request as the route's own decoding handler would (which then skips decoding)
                        GlobRetainingDecodingHandler.decoding(first.routingTemplate(), decoded -> {
                                    IntStream.range(0, values.size()).forEach(i -> params.remove("_" + i));
                                    params.putAll(matched);
                                    route.handler().handleRequest(decoded);
                                })
                                .handleRequest(exchange);
                        return;
                    }
                }
                // Treat values that don't fit any route as an unmatched route
                fallback.handleRequest(exchange);
            });
        }
    }

    /** A route, and the template Undertow routes it by: each variable segment numbered, e.g. {@code /tiles/{_0}}. */
    private record Route(
            HttpString method, String template, HttpHandler handler, String routingTemplate, List<Composite> segments) {

        static Route of(HttpString method, String template, HttpHandler handler) {
            List<Composite> segments = new ArrayList<>();
            String[] parts = template.split("/", -1);
            for (int i = 0; i < parts.length; i++) {
                List<String> variables = VARIABLE.matcher(parts[i])
                        .results()
                        .map(result -> result.group(1))
                        .toList();
                if (!variables.isEmpty()) {
                    segments.add(new Composite(List.of(VARIABLE.split(parts[i], -1)), variables));
                    parts[i] = "{_" + (segments.size() - 1) + "}";
                }
            }
            return new Route(method, template, handler, String.join("/", parts), segments);
        }

        /** Whether each variable segment is a lone parameter, e.g. {@code {id}}, which Undertow routes as is. */
        boolean plain() {
            return segments.stream().allMatch(segment -> segment.literals().equals(List.of("", "")));
        }

        int literalLength() {
            return segments.stream()
                    .flatMap(segment -> segment.literals().stream())
                    .mapToInt(String::length)
                    .sum();
        }

        /** Returns this route's parameters extracted from the segment values, or null if they don't fit. */
        @Nullable
        Map<String, String> match(List<String> values) {
            Map<String, String> params = new HashMap<>();
            for (int i = 0; i < segments.size(); i++) {
                Composite segment = segments.get(i);
                String[] split = segment.split(values.get(i));
                if (split == null) {
                    return null;
                }
                for (int j = 0; j < split.length; j++) {
                    params.put(segment.variables().get(j), split[j]);
                }
            }
            return params;
        }
    }

    /** The literals around and between a segment's variables, e.g. {@code ["", ".", ""]} for {@code {id}.{format}}. */
    private record Composite(List<String> literals, List<String> variables) {

        /** Splits a value into variable values (which may be empty), binding each literal to its last occurrence. */
        @Nullable
        String[] split(String value) {
            String prefix = literals.get(0);
            String suffix = literals.get(literals.size() - 1);
            int end = value.length() - suffix.length();
            if (end < prefix.length() || !value.startsWith(prefix) || !value.endsWith(suffix)) {
                return null;
            }
            String[] values = new String[variables.size()];
            // Scan right to left so matching is linear, unlike a backtracking regex
            for (int i = variables.size() - 1; i > 0; i--) {
                String literal = literals.get(i);
                int start = value.lastIndexOf(literal, end - literal.length());
                if (start < prefix.length()) {
                    return null;
                }
                values[i] = value.substring(start + literal.length(), end);
                end = start;
            }
            values[0] = value.substring(prefix.length(), end);
            return values;
        }
    }
}
