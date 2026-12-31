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

import com.palantir.tokens.auth.BearerToken;
import com.palantir.tokens.auth.UnverifiedJsonWebToken;
import io.undertow.server.HttpServerExchange;
import io.undertow.util.AttachmentKey;
import java.util.Objects;
import java.util.Optional;
import javax.annotation.Nullable;

/**
 * Shares one unverified parse between request attribution and logging. A null cookie name denotes the
 * Authorization header. The public JWT attachment does not identify the source and cannot be used here.
 */
final class RequestJwt {
    private static final AttachmentKey<RequestJwt> KEY = AttachmentKey.create(RequestJwt.class);

    @Nullable
    private final String cookieName;

    private final String value;
    private final Optional<UnverifiedJsonWebToken> parsed;

    private RequestJwt(@Nullable String cookieName, String value) {
        this.cookieName = cookieName;
        this.value = value;
        this.parsed = UnverifiedJsonWebToken.tryParse(value);
    }

    static Optional<UnverifiedJsonWebToken> parse(
            HttpServerExchange exchange, @Nullable String cookieName, String value) {
        RequestJwt cached = exchange.getAttachment(KEY);
        if (cached == null || !cached.matches(cookieName, value)) {
            cached = new RequestJwt(cookieName, value);
            exchange.putAttachment(KEY, cached);
        }
        return cached.parsed;
    }

    // Only called after credential validation. Avoid creating a cache entry for extraction alone.
    static Optional<UnverifiedJsonWebToken> forLogging(
            HttpServerExchange exchange, @Nullable String cookieName, String value, BearerToken token) {
        RequestJwt cached = exchange.getAttachment(KEY);
        return cached != null && cached.matches(cookieName, value)
                ? cached.parsed
                : UnverifiedJsonWebToken.tryParse(token.getToken());
    }

    private boolean matches(@Nullable String sourceCookieName, String sourceValue) {
        return Objects.equals(cookieName, sourceCookieName) && value.equals(sourceValue);
    }
}
