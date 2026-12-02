package excludeemptycollections.com.palantir.product;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.google.errorprone.annotations.CheckReturnValue;
import com.palantir.conjure.java.lib.internal.ConjureJacksonSupport;
import com.palantir.logsafe.Preconditions;
import com.palantir.logsafe.SafeArg;
import com.palantir.logsafe.exceptions.SafeIllegalArgumentException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import javax.annotation.processing.Generated;

@JsonDeserialize(builder = RecursiveMapExample.Builder.class)
@Generated("com.palantir.conjure.java.types.BeanGenerator")
public final class RecursiveMapExample {
    private final Map<String, RecursiveMapExample> children;

    private int memoizedHashCode;

    private RecursiveMapExample(Map<String, RecursiveMapExample> children) {
        validateFields(children);
        this.children = Collections.unmodifiableMap(children);
    }

    @JsonProperty("children")
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public Map<String, RecursiveMapExample> getChildren() {
        return this.children;
    }

    @Override
    public boolean equals(@Nullable Object other) {
        return this == other || (other instanceof RecursiveMapExample && equalTo((RecursiveMapExample) other));
    }

    private boolean equalTo(RecursiveMapExample other) {
        if (this.memoizedHashCode != 0
                && other.memoizedHashCode != 0
                && this.memoizedHashCode != other.memoizedHashCode) {
            return false;
        }
        return this.children.equals(other.children);
    }

    @Override
    public int hashCode() {
        int result = memoizedHashCode;
        if (result == 0) {
            result = this.children.hashCode();
            memoizedHashCode = result;
        }
        return result;
    }

    @Override
    public String toString() {
        return "RecursiveMapExample{children: " + children + '}';
    }

    public static RecursiveMapExample of(Map<String, RecursiveMapExample> children) {
        return builder().children(children).build();
    }

    private static void validateFields(Map<String, RecursiveMapExample> children) {
        List<String> missingFields = null;
        missingFields = addFieldIfMissing(missingFields, children, "children");
        if (missingFields != null) {
            throw new SafeIllegalArgumentException(
                    "Some required fields have not been set", SafeArg.of("missingFields", missingFields));
        }
    }

    private static List<String> addFieldIfMissing(List<String> prev, Object fieldValue, String fieldName) {
        List<String> missingFields = prev;
        if (fieldValue == null) {
            if (missingFields == null) {
                missingFields = new ArrayList<>(1);
            }
            missingFields.add(fieldName);
        }
        return missingFields;
    }

    public static Builder builder() {
        return new Builder();
    }

    @Generated("com.palantir.conjure.java.types.BeanBuilderGenerator")
    @JsonAutoDetect(setterVisibility = JsonAutoDetect.Visibility.NONE)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static final class Builder {
        boolean _buildInvoked;

        @JsonSetter(value = "children", nulls = Nulls.SKIP)
        @JsonDeserialize(using = ConjureJacksonSupport.ContainerDeserializer.class)
        private Map<String, RecursiveMapExample> children = new LinkedHashMap<>();

        private Builder() {}

        public Builder from(RecursiveMapExample other) {
            checkNotBuilt();
            children(other.getChildren());
            return this;
        }

        public Builder children(@Nonnull Map<String, RecursiveMapExample> children) {
            checkNotBuilt();
            this.children = new LinkedHashMap<>(Preconditions.checkNotNull(children, "children cannot be null"));
            return this;
        }

        public Builder putAllChildren(@Nonnull Map<String, RecursiveMapExample> children) {
            checkNotBuilt();
            this.children.putAll(Preconditions.checkNotNull(children, "children cannot be null"));
            return this;
        }

        public Builder children(String key, RecursiveMapExample value) {
            checkNotBuilt();
            this.children.put(key, value);
            return this;
        }

        @CheckReturnValue
        public RecursiveMapExample build() {
            checkNotBuilt();
            this._buildInvoked = true;
            return new RecursiveMapExample(children);
        }

        private void checkNotBuilt() {
            Preconditions.checkState(!_buildInvoked, "Build has already been called");
        }
    }
}
