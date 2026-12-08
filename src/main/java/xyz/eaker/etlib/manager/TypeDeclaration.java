package xyz.eaker.etlib.manager;

import org.jspecify.annotations.Nullable;

import java.lang.reflect.Array;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Resolved generic type descriptor for managed fields, collection type arguments, and arrays.
 */
public final class TypeDeclaration {

    public static final TypeDeclaration OBJECT = new TypeDeclaration(Object.class, Object.class, null, List.of());

    private final Type reflectType;
    private final Class<?> rawClass;
    private final @Nullable TypeDeclaration componentType;
    private final List<TypeDeclaration> typeArguments;

    private TypeDeclaration(
            Type reflectType,
            Class<?> rawClass,
            @Nullable TypeDeclaration componentType,
            List<TypeDeclaration> typeArguments
    ) {
        this.reflectType = Objects.requireNonNull(reflectType, "reflectType");
        this.rawClass = Objects.requireNonNull(rawClass, "rawClass");
        this.componentType = componentType;
        this.typeArguments = Collections.unmodifiableList(typeArguments);
    }

    public static TypeDeclaration of(Type type) {
        Objects.requireNonNull(type, "type");
        if (type instanceof Class<?> clazz) {
            if (clazz.isArray()) {
                return new TypeDeclaration(clazz, clazz, of(clazz.getComponentType()), List.of());
            }
            return new TypeDeclaration(clazz, clazz, null, List.of());
        }
        if (type instanceof ParameterizedType pt) {
            Class<?> raw = resolveRawClass(pt.getRawType());
            Type[] actualArgs = pt.getActualTypeArguments();
            List<TypeDeclaration> args = new ArrayList<>(actualArgs.length);
            for (Type arg : actualArgs) {
                args.add(of(arg));
            }
            return new TypeDeclaration(type, raw, null, args);
        }
        if (type instanceof GenericArrayType gat) {
            TypeDeclaration comp = of(gat.getGenericComponentType());
            Class<?> arrayClass = Array.newInstance(comp.rawClass(), 0).getClass();
            return new TypeDeclaration(type, arrayClass, comp, List.of());
        }
        if (type instanceof WildcardType wt) {
            Type[] upper = wt.getUpperBounds();
            return upper.length > 0 ? of(upper[0]) : OBJECT;
        }
        if (type instanceof TypeVariable<?> tv) {
            Type[] bounds = tv.getBounds();
            return bounds.length > 0 ? of(bounds[0]) : OBJECT;
        }
        return OBJECT;
    }

    private static Class<?> resolveRawClass(Type type) {
        if (type instanceof Class<?> clazz) {
            return clazz;
        }
        if (type instanceof ParameterizedType pt) {
            return resolveRawClass(pt.getRawType());
        }
        return Object.class;
    }

    public Type reflectType() {
        return reflectType;
    }

    public Class<?> rawClass() {
        return rawClass;
    }

    public boolean isArray() {
        return componentType != null;
    }

    public @Nullable TypeDeclaration componentType() {
        return componentType;
    }

    public List<TypeDeclaration> typeArguments() {
        return typeArguments;
    }

    public TypeDeclaration typeArgumentOrObject(int index) {
        return index >= 0 && index < typeArguments.size() ? typeArguments.get(index) : OBJECT;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof TypeDeclaration that)) return false;
        return Objects.equals(rawClass, that.rawClass)
                && Objects.equals(componentType, that.componentType)
                && Objects.equals(typeArguments, that.typeArguments);
    }

    @Override
    public int hashCode() {
        return Objects.hash(rawClass, componentType, typeArguments);
    }

    @Override
    public String toString() {
        return reflectType.getTypeName();
    }
}
