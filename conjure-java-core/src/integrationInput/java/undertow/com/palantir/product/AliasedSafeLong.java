package undertow.com.palantir.product;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.palantir.conjure.java.lib.SafeLong;
import com.palantir.conjure.java.lib.internal.ConjureAlias;
import com.palantir.logsafe.Preconditions;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import javax.annotation.processing.Generated;

@Generated("com.palantir.conjure.java.types.AliasGenerator")
public final class AliasedSafeLong implements Comparable<AliasedSafeLong>, ConjureAlias<SafeLong> {
    private final SafeLong value;

    private AliasedSafeLong(@Nonnull SafeLong value) {
        this.value = Preconditions.checkNotNull(value, "value cannot be null");
    }

    @Override
    @JsonValue
    public SafeLong get() {
        return value;
    }

    @Override
    public String toString() {
        return value.toString();
    }

    @Override
    public boolean equals(@Nullable Object other) {
        return this == other || (other instanceof AliasedSafeLong && equalTo((AliasedSafeLong) other));
    }

    private boolean equalTo(AliasedSafeLong other) {
        return this.value.equals(other.value);
    }

    @Override
    public int hashCode() {
        return this.value.hashCode();
    }

    @Override
    public int compareTo(AliasedSafeLong other) {
        return value.compareTo(other.get());
    }

    public static AliasedSafeLong valueOf(String value) {
        return of(SafeLong.valueOf(value));
    }

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static AliasedSafeLong of(@Nonnull SafeLong value) {
        return new AliasedSafeLong(value);
    }
}
