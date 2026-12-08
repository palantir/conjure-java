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

package com.palantir.conjure.java.types;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import allexamples.com.palantir.product.ManyFieldExample;
import allexamples.com.palantir.product.StringExample;
import allexamples.com.palantir.product.UnionTypeExample;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.palantir.conjure.java.lib.SafeLong;
import com.palantir.conjure.java.serialization.ObjectMappers;
import com.palantir.conjure.java.undertow.lib.TypeMarker;
import com.palantir.conjure.java.undertow.runtime.Encodings;
import excludeemptycollections.com.palantir.product.RecursiveMapExample;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import sealedunions.com.palantir.product.NestedEmptyUnion;
import sealedunions.com.palantir.product.SimpleUnion;
import sealedunions.com.palantir.product.SimpleUnionAlias;

/**
 * Verifies that generated code is wired to {@code ConjureJacksonSupport}. Runtime edge cases are covered by the
 * conjure-lib tests for the helpers themselves.
 */
final class ConjureJacksonSupportIntegrationTest {
    private final ObjectMapper mapper = ObjectMappers.newServerObjectMapper();

    @Test
    void readsAndWritesGeneratedVariantsAndAliases() throws IOException {
        for (Example example : List.of(
                new Example("foo", "\"hello\"", SimpleUnion.foo("hello")),
                new Example("bar", "42", SimpleUnion.bar(42)),
                new Example("baz", "42", SimpleUnion.baz(SafeLong.of(42))),
                new Example("future", "42", SimpleUnion.unknown("future", 42)))) {
            String type = "\"type\":\"" + example.type() + "\"";
            String payload = "\"" + example.type() + "\":" + example.jsonValue();
            for (String json : List.of("{" + type + "," + payload + "}", "{" + payload + "," + type + "}")) {
                assertThat(mapper.readValue(json, SimpleUnion.class)).isEqualTo(example.value());
                SimpleUnionAlias alias = SimpleUnionAlias.of(example.value());
                assertThat(mapper.readValue(json, SimpleUnionAlias.class)).isEqualTo(alias);
                assertThat(mapper.readValue("{\"values\":[" + json + "," + json + "]}", Holder.class))
                        .isEqualTo(new Holder(List.of(alias, alias)));
                assertThat(mapper.readTree(mapper.writerFor(SimpleUnion.class).writeValueAsString(example.value())))
                        .isEqualTo(mapper.readTree(json));
                assertThat(mapper.readTree(mapper.writeValueAsString(alias))).isEqualTo(mapper.readTree(json));
            }
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void writesDiscriminatorFirst(boolean sortAlphabetically) throws IOException {
        ObjectMapper sorting = JsonMapper.builder()
                .configure(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY, sortAlphabetically)
                .build();
        for (SimpleUnion value : List.of(SimpleUnion.foo("value"), SimpleUnion.unknown("future", 42))) {
            for (Map.Entry<Class<?>, Object> entry : Map.<Class<?>, Object>of(
                            SimpleUnion.class,
                            value,
                            value.getClass(),
                            value,
                            SimpleUnionAlias.class,
                            SimpleUnionAlias.of(value))
                    .entrySet()) {
                assertThat(sorting.writerFor(entry.getKey()).writeValueAsString(entry.getValue()))
                        .startsWith("{\"type\":");
            }
        }
    }

    @Test
    void preservesGeneratedPayloadValidation() {
        for (String json :
                List.of("{\"type\":\"foo\"}", "{\"type\":\"foo\",\"foo\":null}", "{\"foo\":null,\"type\":\"foo\"}")) {
            assertThatThrownBy(() -> mapper.readValue(json, SimpleUnion.class))
                    .isInstanceOf(JsonMappingException.class);
            assertThatThrownBy(() -> mapper.readValue(json, SimpleUnionAlias.class))
                    .isInstanceOf(JsonMappingException.class);
        }
    }

    @Test
    void beanBuildersBindMapFieldsDirectly() throws ReflectiveOperationException {
        Class<?> builder = ManyFieldExample.builder().getClass();
        assertThat(builder.getDeclaredField("map").getAnnotation(JsonSetter.class))
                .extracting(JsonSetter::value)
                .isEqualTo("map");
        assertThat(builder.getDeclaredMethod("map", Map.class).getAnnotation(JsonSetter.class))
                .isNull();
    }

    @ParameterizedTest
    @MethodSource("wireFormats")
    void readsGeneratedBeanWithRecursiveMapValues(ObjectMapper format) throws IOException {
        ObjectMapper jackson = format.copy().addMixIn(RecursiveMapExample.Builder.class, JacksonMapBuilder.class);
        ObjectNode root = format.createObjectNode();
        ObjectNode children = root.putObject("children");
        children.putObject("empty").putNull("children");
        children.putObject("branch").putObject("children").putObject("leaf");
        children.putNull("nullable");
        byte[] input = format.writeValueAsBytes(root);

        RecursiveMapExample result = format.readerFor(RecursiveMapExample.class).readValue(input);
        assertThat(result).isEqualTo(jackson.readValue(input, RecursiveMapExample.class));
        assertThat(result.getChildren().keySet()).containsExactly("empty", "branch", "nullable");
        RecursiveMapExample leaf = RecursiveMapExample.of(Map.of());
        assertThat(result.getChildren())
                .containsEntry("branch", RecursiveMapExample.of(Map.of("leaf", leaf)))
                .containsEntry("empty", leaf)
                .containsEntry("nullable", null);
    }

    private abstract static class JacksonMapBuilder {
        @JsonDeserialize
        Map<String, RecursiveMapExample> children;
    }

    @ParameterizedTest
    @MethodSource("wireFormats")
    void readsRecursiveUnionsLikeJacksonTypeInfo(ObjectMapper format) throws IOException {
        ObjectMapper jackson = format.copy().addMixIn(NestedEmptyUnion.class, JacksonUnion.class);
        ObjectNode empty = format.createObjectNode().put("type", "empty");
        empty.putObject("empty");
        ObjectNode unknown =
                format.createObjectNode().put("future", new byte[] {0, 1, -1}).put("type", "future");
        ObjectNode branch = format.createObjectNode();
        branch.putArray("children").add(empty).add(unknown).add(empty);
        branch.put("type", "children");
        ObjectNode root = format.createObjectNode().put("type", "children");
        root.putArray("children").add(branch);

        for (ObjectNode node : List.of(branch, root)) {
            byte[] input = format.writeValueAsBytes(node);
            NestedEmptyUnion expected = jackson.readValue(input, NestedEmptyUnion.class);
            assertThat(expected).isInstanceOf(NestedEmptyUnion.Children.class);
            assertThat(format.readValue(input, NestedEmptyUnion.class))
                    .usingRecursiveComparison()
                    .isEqualTo(expected);
        }

        byte[] malformed = format.writeValueAsBytes(branch.put("children", 42));
        for (ObjectMapper reader : List.of(jackson, format)) {
            assertThatThrownBy(() -> reader.readValue(malformed, NestedEmptyUnion.class))
                    .isInstanceOf(JsonMappingException.class);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void readsEmbeddedMapInRecursiveUnionTreeLikeJacksonTypeInfo(boolean embeddedAtRoot) throws IOException {
        ObjectMapper jackson = mapper.copy().addMixIn(NestedEmptyUnion.class, JacksonUnion.class);
        ObjectNode root = mapper.createObjectNode();
        ObjectNode child = mapper.createObjectNode();
        (embeddedAtRoot ? root : child).putPOJO("future", Map.of("type", "payload"));
        child.put("type", "future");
        root.putArray("children").add(child);
        root.put("type", "children");

        NestedEmptyUnion expected = jackson.treeToValue(root, NestedEmptyUnion.class);
        assertThat(mapper.treeToValue(root, NestedEmptyUnion.class)).isEqualTo(expected);
    }

    @Test
    void undertowReadsGeneratedLegacyUnionsInsideABufferedSealedUnion() throws IOException {
        String json = """
            {
              "children": [
                {"legacy": [
                  {"stringExample": {"string": "first"}, "type": "stringExample"},
                  {"type": "safeInt", "safeInt": 2}
                ], "type": "legacy"},
                {"future": "tail", "type": "future"}
              ],
              "type": "children"
            }
            """;
        NestedEmptyUnion result = Encodings.json()
                .deserializer(TypeMarker.of(NestedEmptyUnion.class))
                .deserialize(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));

        assertThat(result)
                .isEqualTo(NestedEmptyUnion.children(Set.of(
                        NestedEmptyUnion.legacy(List.of(
                                UnionTypeExample.stringExample(StringExample.of("first")),
                                UnionTypeExample.safeInt(2))),
                        NestedEmptyUnion.unknown("future", "tail"))));
    }

    private static List<ObjectMapper> wireFormats() {
        return List.of(
                ObjectMappers.newClientObjectMapper(),
                ObjectMappers.newServerObjectMapper(),
                ObjectMappers.newSmileClientObjectMapper(),
                ObjectMappers.newSmileServerObjectMapper(),
                ObjectMappers.newCborClientObjectMapper(),
                ObjectMappers.newCborServerObjectMapper());
    }

    // Restore the annotations generated before ConjureJacksonSupport handled sealed unions.
    @JsonDeserialize
    @JsonTypeInfo(
            use = JsonTypeInfo.Id.NAME,
            include = JsonTypeInfo.As.EXISTING_PROPERTY,
            property = "type",
            visible = true,
            defaultImpl = NestedEmptyUnion.Unknown.class)
    @JsonSubTypes({
        @JsonSubTypes.Type(value = NestedEmptyUnion.Empty.class, name = "empty"),
        @JsonSubTypes.Type(value = NestedEmptyUnion.Children.class, name = "children"),
        @JsonSubTypes.Type(value = NestedEmptyUnion.Legacy.class, name = "legacy")
    })
    private interface JacksonUnion {}

    record Example(String type, String jsonValue, SimpleUnion value) {}

    record Holder(List<SimpleUnionAlias> values) {}
}
