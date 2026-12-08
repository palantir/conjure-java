package sealedunions.com.palantir.product;

import allexamples.com.palantir.product.UnionTypeExample;
import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.fasterxml.jackson.annotation.Nulls;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.palantir.conjure.java.lib.internal.ConjureJacksonSupport;
import com.palantir.logsafe.Preconditions;
import com.palantir.logsafe.Safe;
import com.palantir.logsafe.SafeArg;
import com.palantir.logsafe.exceptions.SafeIllegalArgumentException;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import javax.annotation.processing.Generated;

@Generated("com.palantir.conjure.java.types.UnionGenerator")
@JsonDeserialize(using = NestedEmptyUnion.Deserializer.class)
@JsonSerialize(using = ConjureJacksonSupport.UnionSerializer.class)
@JsonIgnoreProperties(ignoreUnknown = true)
public abstract sealed class NestedEmptyUnion
        permits NestedEmptyUnion.Empty, NestedEmptyUnion.Children, NestedEmptyUnion.Legacy, NestedEmptyUnion.Unknown {
    public static NestedEmptyUnion empty(EmptyObject value) {
        return new Empty(value);
    }

    public static NestedEmptyUnion children(Set<NestedEmptyUnion> value) {
        return new Children(value);
    }

    public static NestedEmptyUnion legacy(List<UnionTypeExample> value) {
        return new Legacy(value);
    }

    public static NestedEmptyUnion unknown(@Safe String type, Object value) {
        switch (Preconditions.checkNotNull(type, "Type is required")) {
            case "empty":
                throw new SafeIllegalArgumentException(
                        "Unknown type cannot be created as the provided type is known: empty");
            case "children":
                throw new SafeIllegalArgumentException(
                        "Unknown type cannot be created as the provided type is known: children");
            case "legacy":
                throw new SafeIllegalArgumentException(
                        "Unknown type cannot be created as the provided type is known: legacy");
            default:
                return new Unknown(type, Collections.singletonMap(type, value));
        }
    }

    public Known throwOnUnknown() {
        if (this instanceof Unknown) {
            throw new SafeIllegalArgumentException(
                    "Unknown variant of the 'NestedEmptyUnion' union",
                    SafeArg.of("unknownType", ((Unknown) this).type()));
        } else {
            return (Known) this;
        }
    }

    public abstract <T> T accept(Visitor<T> visitor);

    public sealed interface Known permits Empty, Children, Legacy {}

    @JsonTypeName("empty")
    @JsonPropertyOrder("type")
    @JsonDeserialize
    @JsonSerialize
    public static final class Empty extends NestedEmptyUnion implements Known {
        private final EmptyObject value;

        @JsonCreator(mode = JsonCreator.Mode.PROPERTIES)
        private Empty(@JsonSetter("empty") @Nonnull EmptyObject value) {
            Preconditions.checkNotNull(value, "empty cannot be null");
            this.value = value;
        }

        @JsonProperty(index = 0)
        private String type() {
            return "empty";
        }

        @JsonProperty("empty")
        public EmptyObject value() {
            return value;
        }

        @Override
        public <T> T accept(Visitor<T> visitor) {
            return visitor.visitEmpty(value);
        }

        @Override
        public boolean equals(@Nullable Object other) {
            return this == other || (other instanceof Empty && equalTo((Empty) other));
        }

        private boolean equalTo(Empty other) {
            return this.value.equals(other.value);
        }

        @Override
        public int hashCode() {
            return this.value.hashCode();
        }

        @Override
        public String toString() {
            return "NestedEmptyUnion{value: EmptyWrapper{value: " + value + "}}";
        }
    }

    @JsonTypeName("children")
    @JsonPropertyOrder("type")
    @JsonDeserialize
    @JsonSerialize
    public static final class Children extends NestedEmptyUnion implements Known {
        private final Set<NestedEmptyUnion> value;

        @JsonCreator(mode = JsonCreator.Mode.PROPERTIES)
        private Children(
                @JsonSetter(value = "children", nulls = Nulls.AS_EMPTY)
                        @JsonDeserialize(as = LinkedHashSet.class)
                        @Nonnull
                        Set<NestedEmptyUnion> value) {
            Preconditions.checkNotNull(value, "children cannot be null");
            this.value = value;
        }

        @JsonProperty(index = 0)
        private String type() {
            return "children";
        }

        @JsonProperty("children")
        public Set<NestedEmptyUnion> value() {
            return value;
        }

        @Override
        public <T> T accept(Visitor<T> visitor) {
            return visitor.visitChildren(value);
        }

        @Override
        public boolean equals(@Nullable Object other) {
            return this == other || (other instanceof Children && equalTo((Children) other));
        }

        private boolean equalTo(Children other) {
            return this.value.equals(other.value);
        }

        @Override
        public int hashCode() {
            return this.value.hashCode();
        }

        @Override
        public String toString() {
            return "NestedEmptyUnion{value: ChildrenWrapper{value: " + value + "}}";
        }
    }

    @JsonTypeName("legacy")
    @JsonPropertyOrder("type")
    @JsonDeserialize
    @JsonSerialize
    public static final class Legacy extends NestedEmptyUnion implements Known {
        private final List<UnionTypeExample> value;

        @JsonCreator(mode = JsonCreator.Mode.PROPERTIES)
        private Legacy(@JsonSetter(value = "legacy", nulls = Nulls.AS_EMPTY) @Nonnull List<UnionTypeExample> value) {
            Preconditions.checkNotNull(value, "legacy cannot be null");
            this.value = value;
        }

        @JsonProperty(index = 0)
        private String type() {
            return "legacy";
        }

        @JsonProperty("legacy")
        public List<UnionTypeExample> value() {
            return value;
        }

        @Override
        public <T> T accept(Visitor<T> visitor) {
            return visitor.visitLegacy(value);
        }

        @Override
        public boolean equals(@Nullable Object other) {
            return this == other || (other instanceof Legacy && equalTo((Legacy) other));
        }

        private boolean equalTo(Legacy other) {
            return this.value.equals(other.value);
        }

        @Override
        public int hashCode() {
            return this.value.hashCode();
        }

        @Override
        public String toString() {
            return "NestedEmptyUnion{value: LegacyWrapper{value: " + value + "}}";
        }
    }

    @JsonPropertyOrder("type")
    @JsonDeserialize
    @JsonSerialize
    public static final class Unknown extends NestedEmptyUnion {
        private final String type;

        private final Map<String, Object> value;

        @JsonCreator(mode = JsonCreator.Mode.PROPERTIES)
        private Unknown(@JsonProperty("type") String type) {
            this(type, new HashMap<String, Object>());
        }

        private Unknown(@Nonnull String type, @Nonnull Map<String, Object> value) {
            Preconditions.checkNotNull(type, "type cannot be null");
            Preconditions.checkNotNull(value, "value cannot be null");
            this.type = type;
            this.value = value;
        }

        @JsonProperty
        public String type() {
            return type;
        }

        @JsonAnyGetter
        public Map<String, Object> value() {
            return value;
        }

        @JsonAnySetter
        private void put(String key, Object val) {
            value.put(key, val);
        }

        @Override
        public <T> T accept(Visitor<T> visitor) {
            return visitor.visitUnknown(type, value.get(type));
        }

        @Override
        public boolean equals(@Nullable Object other) {
            return this == other || (other instanceof Unknown && equalTo((Unknown) other));
        }

        private boolean equalTo(Unknown other) {
            return this.type.equals(other.type) && this.value.equals(other.value);
        }

        @Override
        public int hashCode() {
            int hash = 1;
            hash = 31 * hash + this.type.hashCode();
            hash = 31 * hash + this.value.hashCode();
            return hash;
        }

        @Override
        public String toString() {
            return "NestedEmptyUnion{value: UnknownWrapper{value: " + value + "}}";
        }
    }

    static final class Deserializer extends ConjureJacksonSupport.UnionDeserializer<NestedEmptyUnion> {
        Deserializer() {
            super(
                    NestedEmptyUnion.class,
                    Map.of("empty", Empty.class, "children", Children.class, "legacy", Legacy.class),
                    Unknown::new);
        }
    }

    public interface Visitor<T> {
        T visitEmpty(EmptyObject value);

        T visitChildren(Set<NestedEmptyUnion> value);

        T visitLegacy(List<UnionTypeExample> value);

        T visitUnknown(@Safe String unknownType, Object unknownValue);

        static <T> ChildrenStageVisitorBuilder<T> builder() {
            return new VisitorBuilder<T>();
        }
    }

    private static final class VisitorBuilder<T>
            implements ChildrenStageVisitorBuilder<T>,
                    EmptyStageVisitorBuilder<T>,
                    LegacyStageVisitorBuilder<T>,
                    UnknownStageVisitorBuilder<T>,
                    Completed_StageVisitorBuilder<T> {
        private Function<Set<NestedEmptyUnion>, T> childrenVisitor;

        private Function<EmptyObject, T> emptyVisitor;

        private Function<List<UnionTypeExample>, T> legacyVisitor;

        private BiFunction<@Safe String, Object, T> unknownVisitor;

        @Override
        public EmptyStageVisitorBuilder<T> children(@Nonnull Function<Set<NestedEmptyUnion>, T> childrenVisitor) {
            Preconditions.checkNotNull(childrenVisitor, "childrenVisitor cannot be null");
            this.childrenVisitor = childrenVisitor;
            return this;
        }

        @Override
        public LegacyStageVisitorBuilder<T> empty(@Nonnull Function<EmptyObject, T> emptyVisitor) {
            Preconditions.checkNotNull(emptyVisitor, "emptyVisitor cannot be null");
            this.emptyVisitor = emptyVisitor;
            return this;
        }

        @Override
        public UnknownStageVisitorBuilder<T> legacy(@Nonnull Function<List<UnionTypeExample>, T> legacyVisitor) {
            Preconditions.checkNotNull(legacyVisitor, "legacyVisitor cannot be null");
            this.legacyVisitor = legacyVisitor;
            return this;
        }

        @Override
        public Completed_StageVisitorBuilder<T> unknown(@Nonnull BiFunction<@Safe String, Object, T> unknownVisitor) {
            Preconditions.checkNotNull(unknownVisitor, "unknownVisitor cannot be null");
            this.unknownVisitor = unknownVisitor;
            return this;
        }

        @Override
        public Completed_StageVisitorBuilder<T> unknown(@Nonnull Function<@Safe String, T> unknownVisitor) {
            Preconditions.checkNotNull(unknownVisitor, "unknownVisitor cannot be null");
            this.unknownVisitor = (unknownType, _unknownValue) -> unknownVisitor.apply(unknownType);
            return this;
        }

        @Override
        public Completed_StageVisitorBuilder<T> throwOnUnknown() {
            this.unknownVisitor = (unknownType, _unknownValue) -> {
                throw new SafeIllegalArgumentException(
                        "Unknown variant of the 'NestedEmptyUnion' union", SafeArg.of("unknownType", unknownType));
            };
            return this;
        }

        @Override
        public Visitor<T> build() {
            final Function<Set<NestedEmptyUnion>, T> childrenVisitor = this.childrenVisitor;
            final Function<EmptyObject, T> emptyVisitor = this.emptyVisitor;
            final Function<List<UnionTypeExample>, T> legacyVisitor = this.legacyVisitor;
            final BiFunction<@Safe String, Object, T> unknownVisitor = this.unknownVisitor;
            return new Visitor<T>() {
                @Override
                public T visitChildren(Set<NestedEmptyUnion> value) {
                    return childrenVisitor.apply(value);
                }

                @Override
                public T visitEmpty(EmptyObject value) {
                    return emptyVisitor.apply(value);
                }

                @Override
                public T visitLegacy(List<UnionTypeExample> value) {
                    return legacyVisitor.apply(value);
                }

                @Override
                public T visitUnknown(String unknownType, Object unknownValue) {
                    return unknownVisitor.apply(unknownType, unknownValue);
                }
            };
        }
    }

    public interface ChildrenStageVisitorBuilder<T> {
        EmptyStageVisitorBuilder<T> children(@Nonnull Function<Set<NestedEmptyUnion>, T> childrenVisitor);
    }

    public interface EmptyStageVisitorBuilder<T> {
        LegacyStageVisitorBuilder<T> empty(@Nonnull Function<EmptyObject, T> emptyVisitor);
    }

    public interface LegacyStageVisitorBuilder<T> {
        UnknownStageVisitorBuilder<T> legacy(@Nonnull Function<List<UnionTypeExample>, T> legacyVisitor);
    }

    public interface UnknownStageVisitorBuilder<T> {
        Completed_StageVisitorBuilder<T> unknown(@Nonnull BiFunction<@Safe String, Object, T> unknownVisitor);

        Completed_StageVisitorBuilder<T> unknown(@Nonnull Function<@Safe String, T> unknownVisitor);

        Completed_StageVisitorBuilder<T> throwOnUnknown();
    }

    public interface Completed_StageVisitorBuilder<T> {
        Visitor<T> build();
    }
}
