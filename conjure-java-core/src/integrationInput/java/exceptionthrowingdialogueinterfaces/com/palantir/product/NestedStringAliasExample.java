package exceptionthrowingdialogueinterfaces.com.palantir.product;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.palantir.conjure.java.lib.internal.ConjureAlias;
import com.palantir.logsafe.Preconditions;
import com.palantir.logsafe.Safe;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import javax.annotation.processing.Generated;

@Safe
@Generated("com.palantir.conjure.java.types.AliasGenerator")
public final class NestedStringAliasExample
        implements Comparable<NestedStringAliasExample>, ConjureAlias<StringAliasExample> {
    private final StringAliasExample value;

    private NestedStringAliasExample(@Nonnull StringAliasExample value) {
        this.value = Preconditions.checkNotNull(value, "value cannot be null");
    }

    @Override
    @JsonValue
    public StringAliasExample get() {
        return value;
    }

    @Override
    public String toString() {
        return value.toString();
    }

    @Override
    public boolean equals(@Nullable Object other) {
        return this == other
                || (other instanceof NestedStringAliasExample && equalTo((NestedStringAliasExample) other));
    }

    private boolean equalTo(NestedStringAliasExample other) {
        return this.value.equals(other.value);
    }

    @Override
    public int hashCode() {
        return this.value.hashCode();
    }

    @Override
    public int compareTo(NestedStringAliasExample other) {
        return value.compareTo(other.get());
    }

    public static NestedStringAliasExample valueOf(@Safe String value) {
        return of(StringAliasExample.valueOf(value));
    }

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static NestedStringAliasExample of(@Nonnull StringAliasExample value) {
        return new NestedStringAliasExample(value);
    }
}
