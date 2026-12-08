package xyz.eaker.etlib.manager;

import org.jspecify.annotations.Nullable;
import xyz.eaker.etlib.api.IETValueTransformer;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.VarHandle;
import java.util.List;
import java.util.Objects;

/**
 * Immutable per-field metadata, {@link VarHandle} accessor, {@link IETValueTransformer},
 * and compiled {@code @OnClientFieldChange} {@link MethodHandle} callbacks.
 */
public final class ETManagedFieldData {

    public record ClientChangeListener(String methodName, boolean twoArgs, MethodHandle handle) {
        public void invoke(Object target, @Nullable Object oldVal, @Nullable Object newVal) {
            try {
                if (twoArgs) {
                    handle.invokeExact(target, oldVal, newVal);
                } else {
                    handle.invokeExact(target);
                }
            } catch (RuntimeException | Error e) {
                throw e;
            } catch (Throwable t) {
                throw new IllegalStateException("Failed to invoke @OnClientFieldChange method '" + methodName + "'", t);
            }
        }
    }

    private final String fieldName;
    private final String persistKey;
    private final Class<?> declaringClass;
    private final TypeDeclaration typeDeclaration;
    private final IETValueTransformer<Object> transformer;
    private final VarHandle varHandle;
    private final boolean persist;
    private final boolean sync;
    private final boolean rerender;
    private final boolean isFinal;
    private final boolean isPrimitive;
    private final int syncIndex;
    private final List<ClientChangeListener> changeListeners;

    @SuppressWarnings("unchecked")
    public ETManagedFieldData(
            String fieldName,
            String persistKey,
            Class<?> declaringClass,
            TypeDeclaration typeDeclaration,
            IETValueTransformer<?> transformer,
            VarHandle varHandle,
            boolean persist,
            boolean sync,
            boolean rerender,
            boolean isFinal,
            boolean isPrimitive,
            int syncIndex,
            List<ClientChangeListener> changeListeners
    ) {
        this.fieldName = Objects.requireNonNull(fieldName, "fieldName");
        this.persistKey = Objects.requireNonNull(persistKey, "persistKey");
        this.declaringClass = Objects.requireNonNull(declaringClass, "declaringClass");
        this.typeDeclaration = Objects.requireNonNull(typeDeclaration, "typeDeclaration");
        this.transformer = (IETValueTransformer<Object>) Objects.requireNonNull(transformer, "transformer");
        this.varHandle = Objects.requireNonNull(varHandle, "varHandle");
        this.persist = persist;
        this.sync = sync;
        this.rerender = rerender;
        this.isFinal = isFinal;
        this.isPrimitive = isPrimitive;
        this.syncIndex = syncIndex;
        this.changeListeners = List.copyOf(changeListeners);
    }

    public String fieldName() {
        return fieldName;
    }

    public String persistKey() {
        return persistKey;
    }

    public Class<?> declaringClass() {
        return declaringClass;
    }

    public TypeDeclaration typeDeclaration() {
        return typeDeclaration;
    }

    public IETValueTransformer<Object> transformer() {
        return transformer;
    }

    public boolean isPersist() {
        return persist;
    }

    public boolean isSync() {
        return sync;
    }

    public boolean isRerender() {
        return rerender;
    }

    public boolean isFinal() {
        return isFinal;
    }

    public boolean isPrimitive() {
        return isPrimitive;
    }

    public boolean supportsInPlace() {
        return transformer.supportsInPlace();
    }

    public int syncIndex() {
        return syncIndex;
    }

    public List<ClientChangeListener> changeListeners() {
        return changeListeners;
    }

    public boolean hasChangeListeners() {
        return !changeListeners.isEmpty();
    }

    public @Nullable Object get(Object instance) {
        return varHandle.get(instance);
    }

    public void set(Object instance, @Nullable Object value) {
        if (isFinal) {
            throw new IllegalStateException(
                    "Cannot reassign final managed field '" + declaringClass.getSimpleName() + "." + fieldName + "'");
        }
        if (value == null && isPrimitive) {
            throw new IllegalStateException(
                    "Cannot assign null to primitive managed field '" + declaringClass.getSimpleName() + "." + fieldName + "'");
        }
        varHandle.set(instance, value);
    }

    public void fireClientChange(Object instance, @Nullable Object oldVal, @Nullable Object newVal) {
        for (ClientChangeListener listener : changeListeners) {
            listener.invoke(instance, oldVal, newVal);
        }
    }
}
