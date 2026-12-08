package xyz.eaker.etlib.manager;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.saveddata.SavedData;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import xyz.eaker.etlib.api.ETValueRegistry;
import xyz.eaker.etlib.api.IETValueTransformer;
import xyz.eaker.etlib.api.manager.IETManaged;
import xyz.eaker.etlib.api.manager.annotation.AutoPersist;
import xyz.eaker.etlib.api.manager.annotation.AutoRerender;
import xyz.eaker.etlib.api.manager.annotation.AutoSync;
import xyz.eaker.etlib.api.manager.annotation.OnClientFieldChange;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.VarHandle;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link ClassValue}-cached metadata scanner for {@link IETManaged} classes.
 *
 * <p>Scans fields and {@link OnClientFieldChange} callbacks in parent-first order and fails fast
 * on invalid annotation combinations, unsupported types, or non-in-place {@code final} fields.
 */
public final class ETManagedClassData {

    private static final Logger LOGGER = LoggerFactory.getLogger(ETManagedClassData.class);

    private static final ClassValue<ETManagedClassData> CACHE = new ClassValue<>() {
        @Override
        protected ETManagedClassData computeValue(Class<?> type) {
            return scanClass(type);
        }
    };

    private final Class<?> targetClass;
    private final List<ETManagedFieldData> allFields;
    private final List<ETManagedFieldData> persistFields;
    private final List<ETManagedFieldData> syncFields;
    private final Map<String, ETManagedFieldData> fieldsByName;
    private final Map<String, List<ETManagedFieldData>> syncFieldsByName;
    private final List<ETManagedFieldData> nestedManagedSyncFields;

    private ETManagedClassData(
            Class<?> targetClass,
            List<ETManagedFieldData> allFields,
            List<ETManagedFieldData> persistFields,
            List<ETManagedFieldData> syncFields,
            Map<String, ETManagedFieldData> fieldsByName,
            Map<String, List<ETManagedFieldData>> syncFieldsByName,
            List<ETManagedFieldData> nestedManagedSyncFields
    ) {
        this.targetClass = targetClass;
        this.allFields = Collections.unmodifiableList(allFields);
        this.persistFields = Collections.unmodifiableList(persistFields);
        this.syncFields = Collections.unmodifiableList(syncFields);
        this.fieldsByName = Collections.unmodifiableMap(fieldsByName);
        this.syncFieldsByName = Collections.unmodifiableMap(syncFieldsByName);
        this.nestedManagedSyncFields = Collections.unmodifiableList(nestedManagedSyncFields);
    }

    public static ETManagedClassData of(Class<?> clazz) {
        return CACHE.get(clazz);
    }

    public Class<?> targetClass() {
        return targetClass;
    }

    public List<ETManagedFieldData> allFields() {
        return allFields;
    }

    public List<ETManagedFieldData> persistFields() {
        return persistFields;
    }

    public List<ETManagedFieldData> syncFields() {
        return syncFields;
    }

    public List<ETManagedFieldData> nestedManagedSyncFields() {
        return nestedManagedSyncFields;
    }

    public @Nullable ETManagedFieldData field(String fieldName) {
        return fieldsByName.get(fieldName);
    }

    public @Nullable ETManagedFieldData syncField(String fieldName) {
        List<ETManagedFieldData> matches = syncFieldsByName.get(fieldName);
        return (matches != null && !matches.isEmpty()) ? matches.getLast() : null;
    }

    public List<ETManagedFieldData> syncFieldsNamed(String fieldName) {
        return syncFieldsByName.getOrDefault(fieldName, List.of());
    }

    public @Nullable ETManagedFieldData syncFieldByIndex(int syncIndex) {
        return syncIndex >= 0 && syncIndex < syncFields.size() ? syncFields.get(syncIndex) : null;
    }

    private record PendingField(
            Field reflectField,
            String fieldName,
            String persistKey,
            Class<?> declaringClass,
            TypeDeclaration typeDecl,
            IETValueTransformer<?> transformer,
            VarHandle varHandle,
            boolean persist,
            boolean sync,
            boolean rerender,
            boolean isFinal,
            boolean isPrimitive,
            int syncIndex
    ) {}

    private static ETManagedClassData scanClass(Class<?> leafClass) {
        boolean isSavedData = SavedData.class.isAssignableFrom(leafClass);
        List<Class<?>> hierarchy = collectHierarchyParentFirst(leafClass);

        List<PendingField> pendingList = new ArrayList<>();
        Map<String, PendingField> pendingByName = new LinkedHashMap<>();
        Map<String, Class<?>> seenFieldNameOwners = new HashMap<>();
        Map<String, Class<?>> seenPersistKeyOwners = new HashMap<>();
        int nextSyncIndex = 0;

        for (Class<?> currentClass : hierarchy) {
            MethodHandles.Lookup lookup = null;
            Map<String, Field> sameClassPersistKeys = new HashMap<>();

            for (Field field : currentClass.getDeclaredFields()) {
                AutoPersist persistAnn = field.getAnnotation(AutoPersist.class);
                AutoSync syncAnn = field.getAnnotation(AutoSync.class);
                AutoRerender rerenderAnn = field.getAnnotation(AutoRerender.class);

                if (persistAnn == null && syncAnn == null && rerenderAnn == null) {
                    continue;
                }

                String qualifiedName = currentClass.getName() + "#" + field.getName();
                int mods = field.getModifiers();

                if (Modifier.isStatic(mods)) {
                    throw new IllegalStateException("Managed annotations cannot be placed on static field: " + qualifiedName);
                }
                if (isSavedData && (syncAnn != null || rerenderAnn != null)) {
                    throw new IllegalStateException(
                            "SavedData does not support client sync annotations (@AutoSync / @AutoRerender) on field: " + qualifiedName);
                }
                if (rerenderAnn != null && syncAnn == null) {
                    throw new IllegalStateException("@AutoRerender requires @AutoSync on field: " + qualifiedName);
                }

                TypeDeclaration typeDecl = TypeDeclaration.of(field.getGenericType());
                IETValueTransformer<?> transformer = ETValueRegistry.get(typeDecl);
                if (transformer == null) {
                    throw new IllegalStateException(
                            "Unsupported managed field type '" + typeDecl + "' on " + qualifiedName
                                    + "; register a Codec or IETValueTransformer in ETValueRegistry first.");
                }

                boolean isFinal = Modifier.isFinal(mods);
                if (isFinal && !transformer.supportsInPlace()) {
                    throw new IllegalStateException(
                            "Final managed field " + qualifiedName + " of immutable/non-in-place type '" + typeDecl
                                    + "' is not allowed. Remove 'final' or use an in-place container (IETManaged, ValueIOSerializable, List, Set, Map).");
                }

                boolean persist = persistAnn != null;
                boolean sync = syncAnn != null;
                boolean rerender = rerenderAnn != null;
                String fieldName = field.getName();
                String persistKey = (persistAnn != null && !persistAnn.value().isEmpty())
                        ? persistAnn.value()
                        : fieldName;

                if (persist) {
                    Field sameClassDup = sameClassPersistKeys.put(persistKey, field);
                    if (sameClassDup != null) {
                        throw new IllegalStateException(
                                "Duplicate @AutoPersist key '" + persistKey + "' in " + currentClass.getName()
                                        + " between fields '" + sameClassDup.getName() + "' and '" + fieldName + "'");
                    }
                    Class<?> prevPersistOwner = seenPersistKeyOwners.put(persistKey, currentClass);
                    if (prevPersistOwner != null && prevPersistOwner != currentClass) {
                        LOGGER.warn("Subclass {} declares @AutoPersist key '{}' shadowing ancestor {}; subclass value will load after superclass.",
                                currentClass.getName(), persistKey, prevPersistOwner.getName());
                    }
                }

                Class<?> prevFieldOwner = seenFieldNameOwners.put(fieldName, currentClass);
                if (prevFieldOwner != null && prevFieldOwner != currentClass) {
                    LOGGER.warn("Subclass {} declares managed field '{}' with the same name as ancestor {}.",
                            currentClass.getName(), fieldName, prevFieldOwner.getName());
                }

                if (lookup == null) {
                    lookup = ETValueRegistry.lookupFor(currentClass);
                }
                VarHandle vh;
                try {
                    vh = lookup.unreflectVarHandle(field);
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException("Failed to create VarHandle for " + qualifiedName, e);
                }

                int syncIdx = sync ? nextSyncIndex++ : -1;
                PendingField pf = new PendingField(
                        field,
                        fieldName,
                        persistKey,
                        currentClass,
                        typeDecl,
                        transformer,
                        vh,
                        persist,
                        sync,
                        rerender,
                        isFinal,
                        field.getType().isPrimitive(),
                        syncIdx
                );
                pendingList.add(pf);
                pendingByName.put(fieldName, pf);
            }
        }

        // Scan @OnClientFieldChange methods parent-first
        Map<PendingField, List<ETManagedFieldData.ClientChangeListener>> listenersByField = new HashMap<>();
        for (Class<?> currentClass : hierarchy) {
            MethodHandles.Lookup lookup = null;
            for (Method method : currentClass.getDeclaredMethods()) {
                if (method.isSynthetic() || method.isBridge()) {
                    continue;
                }
                OnClientFieldChange changeAnn = method.getAnnotation(OnClientFieldChange.class);
                if (changeAnn == null) {
                    continue;
                }
                String qualifiedMethod = currentClass.getName() + "#" + method.getName();
                if (isSavedData) {
                    throw new IllegalStateException(
                            "@OnClientFieldChange is not supported on SavedData class: " + qualifiedMethod);
                }
                if (Modifier.isStatic(method.getModifiers())) {
                    throw new IllegalStateException(
                            "@OnClientFieldChange method cannot be static: " + qualifiedMethod);
                }

                String[] targetNames = changeAnn.value();
                if (targetNames.length == 0) {
                    throw new IllegalStateException(
                            "@OnClientFieldChange must specify at least one field name on: " + qualifiedMethod);
                }

                Class<?>[] paramTypes = method.getParameterTypes();
                if (paramTypes.length != 0 && paramTypes.length != 2) {
                    throw new IllegalStateException(
                            "@OnClientFieldChange method " + qualifiedMethod
                                    + " must declare either 0 parameters () or 2 parameters (oldVal, newVal), got "
                                    + paramTypes.length);
                }

                if (lookup == null) {
                    lookup = ETValueRegistry.lookupFor(currentClass);
                }
                MethodHandle rawHandle;
                try {
                    rawHandle = lookup.unreflect(method);
                } catch (IllegalAccessException e) {
                    try {
                        method.setAccessible(true);
                        rawHandle = lookup.unreflect(method);
                    } catch (IllegalAccessException ex) {
                        throw new IllegalStateException("Failed to access @OnClientFieldChange method " + qualifiedMethod, ex);
                    }
                }

                boolean twoArgs = paramTypes.length == 2;
                MethodHandle adapted = twoArgs
                        ? rawHandle.asType(MethodType.methodType(void.class, Object.class, Object.class, Object.class))
                        : rawHandle.asType(MethodType.methodType(void.class, Object.class));

                for (String targetFieldName : targetNames) {
                    PendingField targetField = resolveTargetFieldForCallback(currentClass, targetFieldName, pendingList, pendingByName);
                    if (targetField == null) {
                        throw new IllegalStateException(
                                "@OnClientFieldChange on " + qualifiedMethod + " references unknown managed field '" + targetFieldName + "'");
                    }
                    if (!targetField.sync()) {
                        throw new IllegalStateException(
                                "@OnClientFieldChange on " + qualifiedMethod + " references field '" + targetFieldName
                                        + "' which is missing @AutoSync");
                    }
                    if (twoArgs) {
                        validateCallbackParamTypes(qualifiedMethod, targetField, paramTypes[0], paramTypes[1]);
                    }
                    listenersByField
                            .computeIfAbsent(targetField, ignored -> new ArrayList<>())
                            .add(new ETManagedFieldData.ClientChangeListener(method.getName(), twoArgs, adapted));
                }
            }
        }

        List<ETManagedFieldData> allFields = new ArrayList<>(pendingList.size());
        List<ETManagedFieldData> persistFields = new ArrayList<>();
        List<ETManagedFieldData> syncFields = new ArrayList<>();
        Map<String, ETManagedFieldData> fieldsByName = new LinkedHashMap<>();
        Map<String, List<ETManagedFieldData>> syncFieldsByName = new LinkedHashMap<>();
        List<ETManagedFieldData> nestedManagedSyncFields = new ArrayList<>();

        for (PendingField pf : pendingList) {
            ETManagedFieldData fd = new ETManagedFieldData(
                    pf.fieldName(),
                    pf.persistKey(),
                    pf.declaringClass(),
                    pf.typeDecl(),
                    pf.transformer(),
                    pf.varHandle(),
                    pf.persist(),
                    pf.sync(),
                    pf.rerender(),
                    pf.isFinal(),
                    pf.isPrimitive(),
                    pf.syncIndex(),
                    listenersByField.getOrDefault(pf, List.of())
            );
            allFields.add(fd);
            fieldsByName.put(fd.fieldName(), fd);
            if (fd.isPersist()) {
                persistFields.add(fd);
            }
            if (fd.isSync()) {
                syncFields.add(fd);
                syncFieldsByName.computeIfAbsent(fd.fieldName(), ignored -> new ArrayList<>()).add(fd);
                if (IETManaged.class.isAssignableFrom(fd.typeDeclaration().rawClass())) {
                    nestedManagedSyncFields.add(fd);
                }
            }
        }
        syncFieldsByName.replaceAll((k, list) -> List.copyOf(list));

        return new ETManagedClassData(
                leafClass,
                allFields,
                persistFields,
                syncFields,
                fieldsByName,
                syncFieldsByName,
                nestedManagedSyncFields
        );
    }

    private static @Nullable PendingField resolveTargetFieldForCallback(
            Class<?> methodOwner,
            String targetFieldName,
            List<PendingField> pendingList,
            Map<String, PendingField> pendingByName
    ) {
        PendingField bestInScope = null;
        for (PendingField pf : pendingList) {
            if (pf.fieldName().equals(targetFieldName) && pf.declaringClass().isAssignableFrom(methodOwner)) {
                bestInScope = pf;
            }
        }
        return bestInScope != null ? bestInScope : pendingByName.get(targetFieldName);
    }

    private static void validateCallbackParamTypes(
            String qualifiedMethod,
            PendingField field,
            Class<?> oldParam,
            Class<?> newParam
    ) {
        Class<?> fieldRaw = field.typeDecl().rawClass();
        if (!field.isPrimitive() && (oldParam.isPrimitive() || newParam.isPrimitive())) {
            throw new IllegalStateException(
                    "@OnClientFieldChange method " + qualifiedMethod + " uses primitive parameters for nullable field '"
                            + field.fieldName() + "'; use boxed/object parameter types instead.");
        }
        Class<?> boxedField = boxType(fieldRaw);
        if (!boxType(oldParam).isAssignableFrom(boxedField) || !boxType(newParam).isAssignableFrom(boxedField)) {
            throw new IllegalStateException(
                    "@OnClientFieldChange method " + qualifiedMethod + " parameter types ("
                            + oldParam.getSimpleName() + ", " + newParam.getSimpleName()
                            + ") are incompatible with field '" + field.fieldName() + "' of type " + fieldRaw.getSimpleName());
        }
    }

    private static Class<?> boxType(Class<?> type) {
        if (!type.isPrimitive()) return type;
        if (type == boolean.class) return Boolean.class;
        if (type == byte.class) return Byte.class;
        if (type == short.class) return Short.class;
        if (type == int.class) return Integer.class;
        if (type == long.class) return Long.class;
        if (type == float.class) return Float.class;
        if (type == double.class) return Double.class;
        if (type == char.class) return Character.class;
        return type;
    }

    private static List<Class<?>> collectHierarchyParentFirst(Class<?> leafClass) {
        List<Class<?>> reversed = new ArrayList<>();
        Class<?> cur = leafClass;
        while (cur != null
                && cur != Object.class
                && cur != BlockEntity.class
                && cur != SavedData.class) {
            reversed.add(cur);
            cur = cur.getSuperclass();
        }
        Collections.reverse(reversed);
        return reversed;
    }
}
