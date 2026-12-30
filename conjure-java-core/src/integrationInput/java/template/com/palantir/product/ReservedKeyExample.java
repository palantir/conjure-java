package template.com.palantir.product;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.google.errorprone.annotations.CheckReturnValue;
import com.palantir.conjure.java.lib.internal.ConjureCollections;
import com.palantir.logsafe.Preconditions;
import com.palantir.logsafe.SafeArg;
import com.palantir.logsafe.exceptions.SafeIllegalArgumentException;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import javax.annotation.processing.Generated;

@JsonDeserialize(builder = ReservedKeyExample.DefaultBuilder.class)
@Generated("com.palantir.conjure.java.types.BeanGenerator")
public final class ReservedKeyExample {
    private final String package_;

    private final String interface_;

    private final String fieldNameWithDashes;

    private final int primitveFieldNameWithDashes;

    private final int memoizedHashCode_;

    private final int result;

    private final List<String> missingFields;

    private int memoizedHashCode;

    private ReservedKeyExample(
            String package_,
            String interface_,
            String fieldNameWithDashes,
            int primitveFieldNameWithDashes,
            int memoizedHashCode_,
            int result,
            List<String> missingFields) {
        validateFields(package_, interface_, fieldNameWithDashes, missingFields);
        this.package_ = package_;
        this.interface_ = interface_;
        this.fieldNameWithDashes = fieldNameWithDashes;
        this.primitveFieldNameWithDashes = primitveFieldNameWithDashes;
        this.memoizedHashCode_ = memoizedHashCode_;
        this.result = result;
        this.missingFields = ConjureCollections.unmodifiableList(missingFields);
    }

    @JsonProperty("package")
    public String getPackage() {
        return this.package_;
    }

    @JsonProperty("interface")
    public String getInterface() {
        return this.interface_;
    }

    @JsonProperty("field-name-with-dashes")
    public String getFieldNameWithDashes() {
        return this.fieldNameWithDashes;
    }

    @JsonProperty("primitve-field-name-with-dashes")
    public int getPrimitveFieldNameWithDashes() {
        return this.primitveFieldNameWithDashes;
    }

    @JsonProperty("memoizedHashCode")
    public int getMemoizedHashCode() {
        return this.memoizedHashCode_;
    }

    @JsonProperty("result")
    public int getResult() {
        return this.result;
    }

    @JsonProperty("missingFields")
    public List<String> getMissingFields() {
        return this.missingFields;
    }

    @Override
    public boolean equals(@Nullable Object other) {
        return this == other || (other instanceof ReservedKeyExample && equalTo((ReservedKeyExample) other));
    }

    private boolean equalTo(ReservedKeyExample other) {
        if (this.memoizedHashCode != 0
                && other.memoizedHashCode != 0
                && this.memoizedHashCode != other.memoizedHashCode) {
            return false;
        }
        return this.package_.equals(other.package_)
                && this.interface_.equals(other.interface_)
                && this.fieldNameWithDashes.equals(other.fieldNameWithDashes)
                && this.primitveFieldNameWithDashes == other.primitveFieldNameWithDashes
                && this.memoizedHashCode_ == other.memoizedHashCode_
                && this.result == other.result
                && this.missingFields.equals(other.missingFields);
    }

    @Override
    public int hashCode() {
        int result = memoizedHashCode;
        if (result == 0) {
            int hash = 1;
            hash = 31 * hash + this.package_.hashCode();
            hash = 31 * hash + this.interface_.hashCode();
            hash = 31 * hash + this.fieldNameWithDashes.hashCode();
            hash = 31 * hash + this.primitveFieldNameWithDashes;
            hash = 31 * hash + this.memoizedHashCode_;
            hash = 31 * hash + this.result;
            hash = 31 * hash + this.missingFields.hashCode();
            result = hash;
            memoizedHashCode = result;
        }
        return result;
    }

    @Override
    public String toString() {
        return "ReservedKeyExample{package: " + package_ + ", interface: " + interface_ + ", field-name-with-dashes: "
                + fieldNameWithDashes + ", primitve-field-name-with-dashes: " + primitveFieldNameWithDashes
                + ", memoizedHashCode: " + memoizedHashCode_ + ", result: " + result + ", missingFields: "
                + missingFields + '}';
    }

    private static void validateFields(
            String package_, String interface_, String fieldNameWithDashes, List<String> missingFields) {
        List<String> missingFields_ = null;
        missingFields_ = addFieldIfMissing(missingFields_, package_, "package");
        missingFields_ = addFieldIfMissing(missingFields_, interface_, "interface");
        missingFields_ = addFieldIfMissing(missingFields_, fieldNameWithDashes, "field-name-with-dashes");
        missingFields_ = addFieldIfMissing(missingFields_, missingFields, "missingFields");
        if (missingFields_ != null) {
            throw new SafeIllegalArgumentException(
                    "Some required fields have not been set", SafeArg.of("missingFields", missingFields_));
        }
    }

    private static List<String> addFieldIfMissing(List<String> prev, Object fieldValue, String fieldName) {
        List<String> missingFields = prev;
        if (fieldValue == null) {
            if (missingFields == null) {
                missingFields = new ArrayList<>(4);
            }
            missingFields.add(fieldName);
        }
        return missingFields;
    }

    public static Package_StageBuilder builder() {
        return new DefaultBuilder();
    }

    public interface Package_StageBuilder {
        Interface_StageBuilder package_(@Nonnull String package_);

        Builder from(ReservedKeyExample other);
    }

    public interface Interface_StageBuilder {
        FieldNameWithDashesStageBuilder interface_(@Nonnull String interface_);
    }

    public interface FieldNameWithDashesStageBuilder {
        PrimitveFieldNameWithDashesStageBuilder fieldNameWithDashes(@Nonnull String fieldNameWithDashes);
    }

    public interface PrimitveFieldNameWithDashesStageBuilder {
        MemoizedHashCode_StageBuilder primitveFieldNameWithDashes(@Nonnull int primitveFieldNameWithDashes);
    }

    public interface MemoizedHashCode_StageBuilder {
        ResultStageBuilder memoizedHashCode_(@Nonnull int memoizedHashCode_);
    }

    public interface ResultStageBuilder {
        Completed_StageBuilder result(@Nonnull int result);
    }

    public interface Completed_StageBuilder {
        @CheckReturnValue
        ReservedKeyExample build();

        Completed_StageBuilder missingFields(@Nonnull Iterable<String> missingFields);

        Completed_StageBuilder addAllMissingFields(@Nonnull Iterable<String> missingFields);

        Completed_StageBuilder missingFields(String missingFields);
    }

    public interface Builder
            extends Package_StageBuilder,
                    Interface_StageBuilder,
                    FieldNameWithDashesStageBuilder,
                    PrimitveFieldNameWithDashesStageBuilder,
                    MemoizedHashCode_StageBuilder,
                    ResultStageBuilder,
                    Completed_StageBuilder {
        @Override
        Builder package_(@Nonnull String package_);

        @Override
        Builder from(ReservedKeyExample other);

        @Override
        Builder interface_(@Nonnull String interface_);

        @Override
        Builder fieldNameWithDashes(@Nonnull String fieldNameWithDashes);

        @Override
        Builder primitveFieldNameWithDashes(@Nonnull int primitveFieldNameWithDashes);

        @Override
        Builder memoizedHashCode_(@Nonnull int memoizedHashCode_);

        @Override
        Builder result(@Nonnull int result);

        @CheckReturnValue
        @Override
        ReservedKeyExample build();

        @Override
        Builder missingFields(@Nonnull Iterable<String> missingFields);

        @Override
        Builder addAllMissingFields(@Nonnull Iterable<String> missingFields);

        @Override
        Builder missingFields(String missingFields);
    }

    @Generated("com.palantir.conjure.java.types.BeanBuilderGenerator")
    @JsonAutoDetect(setterVisibility = JsonAutoDetect.Visibility.NONE)
    static final class DefaultBuilder implements Builder {
        boolean _buildInvoked;

        private String package_;

        private String interface_;

        private String fieldNameWithDashes;

        private int primitveFieldNameWithDashes;

        private int memoizedHashCode_;

        private int result;

        private List<String> missingFields = ConjureCollections.newNonNullList();

        private boolean _primitveFieldNameWithDashesInitialized = false;

        private boolean _memoizedHashCode_Initialized = false;

        private boolean _resultInitialized = false;

        private DefaultBuilder() {}

        @Override
        public Builder from(ReservedKeyExample other) {
            checkNotBuilt();
            package_(other.getPackage());
            interface_(other.getInterface());
            fieldNameWithDashes(other.getFieldNameWithDashes());
            primitveFieldNameWithDashes(other.getPrimitveFieldNameWithDashes());
            memoizedHashCode_(other.getMemoizedHashCode());
            result(other.getResult());
            missingFields(other.getMissingFields());
            return this;
        }

        @Override
        @JsonSetter("package")
        public Builder package_(@Nonnull String package_) {
            checkNotBuilt();
            this.package_ = Preconditions.checkNotNull(package_, "package cannot be null");
            return this;
        }

        @Override
        @JsonSetter("interface")
        public Builder interface_(@Nonnull String interface_) {
            checkNotBuilt();
            this.interface_ = Preconditions.checkNotNull(interface_, "interface cannot be null");
            return this;
        }

        @Override
        @JsonSetter("field-name-with-dashes")
        public Builder fieldNameWithDashes(@Nonnull String fieldNameWithDashes) {
            checkNotBuilt();
            this.fieldNameWithDashes =
                    Preconditions.checkNotNull(fieldNameWithDashes, "field-name-with-dashes cannot be null");
            return this;
        }

        @Override
        @JsonSetter("primitve-field-name-with-dashes")
        public Builder primitveFieldNameWithDashes(int primitveFieldNameWithDashes) {
            checkNotBuilt();
            this.primitveFieldNameWithDashes = primitveFieldNameWithDashes;
            this._primitveFieldNameWithDashesInitialized = true;
            return this;
        }

        @Override
        @JsonSetter("memoizedHashCode")
        public Builder memoizedHashCode_(int memoizedHashCode_) {
            checkNotBuilt();
            this.memoizedHashCode_ = memoizedHashCode_;
            this._memoizedHashCode_Initialized = true;
            return this;
        }

        @Override
        @JsonSetter("result")
        public Builder result(int result) {
            checkNotBuilt();
            this.result = result;
            this._resultInitialized = true;
            return this;
        }

        @Override
        @JsonSetter(value = "missingFields", nulls = Nulls.SKIP, contentNulls = Nulls.FAIL)
        public Builder missingFields(@Nonnull Iterable<String> missingFields) {
            checkNotBuilt();
            this.missingFields = ConjureCollections.newNonNullList(
                    Preconditions.checkNotNull(missingFields, "missingFields cannot be null"));
            return this;
        }

        @Override
        public Builder addAllMissingFields(@Nonnull Iterable<String> missingFields) {
            checkNotBuilt();
            ConjureCollections.addAllAndCheckNonNull(
                    this.missingFields, Preconditions.checkNotNull(missingFields, "missingFields cannot be null"));
            return this;
        }

        @Override
        public Builder missingFields(String missingFields) {
            checkNotBuilt();
            Preconditions.checkNotNull(missingFields, "missingFields cannot be null");
            this.missingFields.add(missingFields);
            return this;
        }

        private void validatePrimitiveFieldsHaveBeenInitialized() {
            List<String> missingFields = null;
            missingFields = addFieldIfMissing(
                    missingFields, _primitveFieldNameWithDashesInitialized, "primitve-field-name-with-dashes");
            missingFields = addFieldIfMissing(missingFields, _memoizedHashCode_Initialized, "memoizedHashCode");
            missingFields = addFieldIfMissing(missingFields, _resultInitialized, "result");
            if (missingFields != null) {
                throw new SafeIllegalArgumentException(
                        "Some required fields have not been set", SafeArg.of("missingFields", missingFields));
            }
        }

        private static List<String> addFieldIfMissing(List<String> prev, boolean initialized, String fieldName) {
            List<String> missingFields = prev;
            if (!initialized) {
                if (missingFields == null) {
                    missingFields = new ArrayList<>(3);
                }
                missingFields.add(fieldName);
            }
            return missingFields;
        }

        @Override
        @CheckReturnValue
        public ReservedKeyExample build() {
            checkNotBuilt();
            this._buildInvoked = true;
            validatePrimitiveFieldsHaveBeenInitialized();
            return new ReservedKeyExample(
                    package_,
                    interface_,
                    fieldNameWithDashes,
                    primitveFieldNameWithDashes,
                    memoizedHashCode_,
                    result,
                    missingFields);
        }

        private void checkNotBuilt() {
            Preconditions.checkState(!_buildInvoked, "Build has already been called");
        }
    }
}
