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
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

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
            // Literal parts are quoted and each parameter captures one group
            String regex = Arrays.stream(VARIABLE.split(segments[i], -1))
                    .map(Pattern::quote)
                    .collect(Collectors.joining("(.+)"));
            composites.add(new Composite(Pattern.compile(regex), variables));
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
                        Matcher matcher = composite
                                .pattern()
                                .matcher(params.get(composite.variables().get(0)));
                        if (!matcher.matches()) {
                            // Treat a value that doesn't fit the segment as an unmatched route
                            fallback.handleRequest(exchange);
                            return;
                        }
                        for (int i = 0; i < composite.variables().size(); i++) {
                            params.put(composite.variables().get(i), matcher.group(i + 1));
                        }
                    }
                    endpoint.handler().handleRequest(exchange);
                })
                .build();
    }

    private record Composite(Pattern pattern, List<String> variables) {}

    private CompositePathSegments() {}
}
