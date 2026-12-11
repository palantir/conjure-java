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

package com.palantir.conjure.java.lib.internal;

import com.palantir.logsafe.DoNotLog;
import com.palantir.logsafe.SafeArg;
import com.palantir.logsafe.logger.SafeLogger;
import com.palantir.logsafe.logger.SafeLoggerFactory;
import java.lang.StackWalker.StackFrame;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Renders {@code @DoNotLog} values inside generated {@code toString} methods. Each distinct call site is reported once
 * per JVM, so code that depends on the rendered text can be found before redaction is enabled, and code paths that
 * first run after redaction is enabled are still reported.
 */
public final class DoNotLogToString {
    private static final SafeLogger log = SafeLoggerFactory.get(DoNotLogToString.class);

    static final String REDACTED = "REDACTED";

    /**
     * Restores real values in {@link #redact} output. Generated {@code toString} methods that redact are not annotated
     * {@code @DoNotLog}, so enabling this can write {@code @DoNotLog} values to logs. It exists only to recover from a
     * caller that depends on the rendered text.
     */
    static final String DISABLE_REDACTION_PROPERTY = "conjure.toString.doNotLog.disableRedaction";

    private static final int MAX_FRAMES = 8;
    private static final int MAX_REPORTED_CALL_SITES = 10_000;
    private static final StackWalker walker = StackWalker.getInstance();
    private static final Set<String> reportedCallSites = ConcurrentHashMap.newKeySet();

    enum Mode {
        AUDIT,
        REDACT
    }

    private DoNotLogToString() {}

    /** Returns the real rendering of {@code value} and reports the call site. */
    @DoNotLog
    public static String audit(Class<?> owner, @DoNotLog Object value) {
        report(owner, Mode.AUDIT);
        return String.valueOf(value);
    }

    /**
     * Returns {@value #REDACTED} and reports the call site. Not annotated {@code @DoNotLog} because generated
     * {@code toString} methods that redact rely on this result being loggable.
     */
    @SuppressWarnings("SafeLoggingPropagation")
    public static String redact(Class<?> owner, @DoNotLog Object value) {
        report(owner, Mode.REDACT);
        return Boolean.getBoolean(DISABLE_REDACTION_PROPERTY) ? String.valueOf(value) : REDACTED;
    }

    private static void report(Class<?> owner, Mode mode) {
        if (reportedCallSites.size() >= MAX_REPORTED_CALL_SITES) {
            return;
        }
        List<String> callSite = callSite();
        if (reportedCallSites.add(owner.getName() + callSite)) {
            log.info(
                    "Rendered a DoNotLog value in a generated toString method",
                    SafeArg.of("type", owner.getName()),
                    SafeArg.of("mode", mode),
                    SafeArg.of("callSite", callSite));
        }
    }

    private static List<String> callSite() {
        // Frames are created lazily, so limit() bounds the cost of the walk.
        return walker.walk(frames -> frames.dropWhile(DoNotLogToString::isOwnFrame)
                .filter(DoNotLogToString::isCallSiteFrame)
                .limit(MAX_FRAMES)
                .map(frame -> frame.getClassName() + '.' + frame.getMethodName() + ':' + frame.getLineNumber())
                .toList());
    }

    private static boolean isOwnFrame(StackFrame frame) {
        return frame.getClassName().equals(DoNotLogToString.class.getName());
    }

    // JDK rendering frames such as AbstractCollection.toString are kept because they show how the value was rendered.
    private static boolean isCallSiteFrame(StackFrame frame) {
        String className = frame.getClassName();
        return !className.startsWith("java.lang.invoke.") && !className.startsWith("jdk.internal.");
    }

    static Set<String> reportedCallSites() {
        return Set.copyOf(reportedCallSites);
    }

    static void resetReportedCallSites() {
        reportedCallSites.clear();
    }
}
