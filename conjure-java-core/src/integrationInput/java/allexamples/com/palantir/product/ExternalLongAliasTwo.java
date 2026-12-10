package allexamples.com.palantir.product;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.palantir.conjure.java.lib.internal.ConjureAlias;
import com.palantir.logsafe.Preconditions;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import javax.annotation.processing.Generated;

@Generated("com.palantir.conjure.java.types.AliasGenerator")
public final class ExternalLongAliasTwo
        implements Comparable<ExternalLongAliasTwo>, ConjureAlias<ExternalLongAliasOne> {
    private final ExternalLongAliasOne value;

    private ExternalLongAliasTwo(@Nonnull ExternalLongAliasOne value) {
        this.value = Preconditions.checkNotNull(value, "value cannot be null");
    }

    @Override
    @JsonValue
    public ExternalLongAliasOne get() {
        return value;
    }

    @Override
    public String toString() {
        return value.toString();
    }

    @Override
    public boolean equals(@Nullable Object other) {
        return this == other || (other instanceof ExternalLongAliasTwo && equalTo((ExternalLongAliasTwo) other));
    }

    private boolean equalTo(ExternalLongAliasTwo other) {
        return this.value.equals(other.value);
    }

    @Override
    public int hashCode() {
        return this.value.hashCode();
    }

    @Override
    public int compareTo(ExternalLongAliasTwo other) {
        return value.compareTo(other.get());
    }

    public static ExternalLongAliasTwo valueOf(String value) {
        return of(ExternalLongAliasOne.valueOf(value));
    }

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static ExternalLongAliasTwo of(@Nonnull ExternalLongAliasOne value) {
        return new ExternalLongAliasTwo(value);
    }
}
