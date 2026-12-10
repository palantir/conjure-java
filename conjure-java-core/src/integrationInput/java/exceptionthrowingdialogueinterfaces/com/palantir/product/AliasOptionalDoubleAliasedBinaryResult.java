package exceptionthrowingdialogueinterfaces.com.palantir.product;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.palantir.conjure.java.lib.internal.ConjureAlias;
import com.palantir.logsafe.Preconditions;
import java.util.Optional;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import javax.annotation.processing.Generated;

@Generated("com.palantir.conjure.java.types.AliasGenerator")
public final class AliasOptionalDoubleAliasedBinaryResult implements ConjureAlias<Optional<DoubleAliasedBinaryResult>> {
    private static final AliasOptionalDoubleAliasedBinaryResult EMPTY = new AliasOptionalDoubleAliasedBinaryResult();

    private final Optional<DoubleAliasedBinaryResult> value;

    private AliasOptionalDoubleAliasedBinaryResult(@Nonnull Optional<DoubleAliasedBinaryResult> value) {
        this.value = Preconditions.checkNotNull(value, "value cannot be null");
    }

    private AliasOptionalDoubleAliasedBinaryResult() {
        this(Optional.empty());
    }

    @Override
    @JsonValue
    public Optional<DoubleAliasedBinaryResult> get() {
        return value;
    }

    @Override
    public String toString() {
        return value.toString();
    }

    @Override
    public boolean equals(@Nullable Object other) {
        return this == other
                || (other instanceof AliasOptionalDoubleAliasedBinaryResult
                        && equalTo((AliasOptionalDoubleAliasedBinaryResult) other));
    }

    private boolean equalTo(AliasOptionalDoubleAliasedBinaryResult other) {
        return this.value.equals(other.value);
    }

    @Override
    public int hashCode() {
        return this.value.hashCode();
    }

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static AliasOptionalDoubleAliasedBinaryResult of(@Nonnull Optional<DoubleAliasedBinaryResult> value) {
        return new AliasOptionalDoubleAliasedBinaryResult(value);
    }

    public static AliasOptionalDoubleAliasedBinaryResult empty() {
        return EMPTY;
    }
}
