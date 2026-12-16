package exceptionthrowingdialogueinterfaces.com.palantir.product;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.palantir.conjure.java.lib.internal.ConjureAlias;
import com.palantir.logsafe.Preconditions;
import java.util.Collections;
import java.util.List;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import javax.annotation.processing.Generated;

@Generated("com.palantir.conjure.java.types.AliasGenerator")
public final class CollectionAlias implements ConjureAlias<List<String>> {
    private static final CollectionAlias EMPTY = new CollectionAlias();

    private final List<String> value;

    private int memoizedHashCode;

    private CollectionAlias(@Nonnull List<String> value) {
        this.value = Preconditions.checkNotNull(value, "value cannot be null");
    }

    private CollectionAlias() {
        this(Collections.emptyList());
    }

    @Override
    @JsonValue
    public List<String> get() {
        return value;
    }

    @Override
    public String toString() {
        return value.toString();
    }

    @Override
    public boolean equals(@Nullable Object other) {
        return this == other || (other instanceof CollectionAlias && equalTo((CollectionAlias) other));
    }

    private boolean equalTo(CollectionAlias other) {
        if (this.memoizedHashCode != 0
                && other.memoizedHashCode != 0
                && this.memoizedHashCode != other.memoizedHashCode) {
            return false;
        }
        return this.value.equals(other.value);
    }

    @Override
    public int hashCode() {
        int result = memoizedHashCode;
        if (result == 0) {
            result = this.value.hashCode();
            memoizedHashCode = result;
        }
        return result;
    }

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static CollectionAlias of(@Nonnull List<String> value) {
        return new CollectionAlias(value);
    }

    public static CollectionAlias empty() {
        return EMPTY;
    }
}
