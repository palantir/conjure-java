package allexamples.com.palantir.product;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.palantir.conjure.java.lib.internal.ConjureAlias;
import com.palantir.logsafe.Preconditions;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import javax.annotation.processing.Generated;

@Generated("com.palantir.conjure.java.types.AliasGenerator")
public final class AliasOfUuidAliasExample
        implements Comparable<AliasOfUuidAliasExample>, ConjureAlias<UuidAliasExample> {
    private final UuidAliasExample value;

    private AliasOfUuidAliasExample(@Nonnull UuidAliasExample value) {
        this.value = Preconditions.checkNotNull(value, "value cannot be null");
    }

    @Override
    @JsonValue
    public UuidAliasExample get() {
        return value;
    }

    @Override
    public String toString() {
        return value.toString();
    }

    @Override
    public boolean equals(@Nullable Object other) {
        return this == other || (other instanceof AliasOfUuidAliasExample && equalTo((AliasOfUuidAliasExample) other));
    }

    private boolean equalTo(AliasOfUuidAliasExample other) {
        return this.value.equals(other.value);
    }

    @Override
    public int hashCode() {
        return this.value.hashCode();
    }

    @Override
    public int compareTo(AliasOfUuidAliasExample other) {
        return value.compareTo(other.get());
    }

    public static AliasOfUuidAliasExample valueOf(String value) {
        return of(UuidAliasExample.valueOf(value));
    }

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static AliasOfUuidAliasExample of(@Nonnull UuidAliasExample value) {
        return new AliasOfUuidAliasExample(value);
    }
}
