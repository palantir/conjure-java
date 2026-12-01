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

import com.palantir.conjure.java.undertow.lib.Endpoint;
import io.undertow.server.HttpHandler;
import io.undertow.util.PathTemplateMatch;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import javax.annotation.Nullable;

/** Supports path segments that mix literals and parameters, e.g. {@code {id}.{format}}, which Undertow can't route. */
final class CompositePathSegments {

    private static final Pattern VARIABLE = Pattern.compile("\\{([^{}]+)}");

    /** Routes each composite segment as its first parameter, then splits the matched value into all its parameters. */
    static Endpoint route(Endpoint endpoint, HttpHandler fallback) {
        List<Composite> composites = new ArrayList<>();
        String[] segments = endpoint.template().split("/", -1);
        for (int i = 0; i < segments.length; i++) {
            List<String> variables = VARIABLE.matcher(segments[i])
                    .results()
                    .map(result -> result.group(1))
                    .toList();
            if (variables.isEmpty() || segments[i].equals("{" + variables.get(0) + "}")) {
                continue;
            }
            composites.add(new Composite(List.of(VARIABLE.split(segments[i], -1)), variables));
            segments[i] = "{" + variables.get(0) + "}";
        }
        if (composites.isEmpty()) {
            return endpoint;
        }
        return Endpoint.builder()
                .from(endpoint)
                .template(String.join("/", segments))
                .handler(exchange -> {
                    Map<String, String> params = exchange.getAttachment(PathTemplateMatch.ATTACHMENT_KEY)
                            .getParameters();
                    for (Composite composite : composites) {
                        String[] values =
                                composite.split(params.get(composite.variables().get(0)));
                        if (values == null) {
                            // Treat a value that doesn't fit the segment as an unmatched route
                            fallback.handleRequest(exchange);
                            return;
                        }
                        for (int i = 0; i < values.length; i++) {
                            params.put(composite.variables().get(i), values[i]);
                        }
                    }
                    endpoint.handler().handleRequest(exchange);
                })
                .build();
    }

    /** The literals around and between a segment's variables, e.g. {@code ["", ".", ""]} for {@code {id}.{format}}. */
    private record Composite(List<String> literals, List<String> variables) {

        /** Splits a value into non-empty variable values, binding each literal to its last occurrence. */
        @Nullable
        String[] split(String value) {
            String prefix = literals.get(0);
            String suffix = literals.get(literals.size() - 1);
            if (!value.startsWith(prefix) || !value.endsWith(suffix)) {
                return null;
            }
            String[] values = new String[variables.size()];
            int end = value.length() - suffix.length();
            // Scan right to left so matching is linear, unlike a backtracking regex
            for (int i = variables.size() - 1; i > 0; i--) {
                String literal = literals.get(i);
                int start = value.lastIndexOf(literal, end - literal.length() - 1);
                if (start <= prefix.length()) {
                    return null;
                }
                values[i] = value.substring(start + literal.length(), end);
                end = start;
            }
            if (end <= prefix.length()) {
                return null;
            }
            values[0] = value.substring(prefix.length(), end);
            return values;
        }
    }

    private CompositePathSegments() {}
}
