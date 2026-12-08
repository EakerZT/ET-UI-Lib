package xyz.eaker.etlib.manager;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.common.util.ValueIOSerializable;
import org.junit.jupiter.api.Test;
import xyz.eaker.etlib.api.manager.ETManagedHolder;
import xyz.eaker.etlib.api.manager.ETManagedSavedData;
import xyz.eaker.etlib.api.manager.IETManaged;
import xyz.eaker.etlib.api.manager.annotation.AutoPersist;
import xyz.eaker.etlib.api.manager.annotation.AutoRerender;
import xyz.eaker.etlib.api.manager.annotation.AutoSync;
import xyz.eaker.etlib.api.manager.annotation.OnClientFieldChange;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class AutoManageScanAndValidationTest {

    static class DummyValueIO implements ValueIOSerializable {
        int v;

        @Override
        public void serialize(ValueOutput output) {
            output.putInt("v", v);
        }

        @Override
        public void deserialize(ValueInput input) {
            v = input.getIntOr("v", 0);
        }
    }

    static class NestedComp implements IETManaged {
        private final ETManagedHolder holder = new ETManagedHolder(this);
        @AutoPersist @AutoSync int power = 1;

        @Override
        public ETManagedHolder getManagedHolder() {
            return holder;
        }
    }

    static class ValidFinalContainers implements IETManaged {
        private final ETManagedHolder holder = new ETManagedHolder(this);

        @AutoPersist @AutoSync final List<String> list = new ArrayList<>();
        @AutoPersist @AutoSync final Set<Integer> set = new HashSet<>();
        @AutoPersist @AutoSync final Map<String, Integer> map = new HashMap<>();
        @AutoPersist @AutoSync final DummyValueIO valueIo = new DummyValueIO();
        @AutoPersist @AutoSync final NestedComp nested = new NestedComp();

        @Override
        public ETManagedHolder getManagedHolder() {
            return holder;
        }
    }

    static class BaseManaged implements IETManaged {
        private final ETManagedHolder holder = new ETManagedHolder(this);

        @AutoPersist("base_a")
        @AutoSync
        protected int alpha = 10;

        @AutoPersist
        @AutoSync
        protected String sharedName = "from_base";

        @Override
        public ETManagedHolder getManagedHolder() {
            return holder;
        }
    }

    static class ChildManaged extends BaseManaged {
        @AutoPersist
        @AutoSync
        @AutoRerender
        private int beta = 20;
    }

    static class ShadowingChildManaged extends BaseManaged {
        int baseObservedNew = -1;
        String childObservedNew = "";

        // Intentionally shadows ancestor field name with a different type to verify warning + safe scoping
        @AutoPersist("child_shared_name")
        @AutoSync
        private String sharedName = "from_child";

        @OnClientFieldChange("alpha")
        private void onAlpha(int oldVal, int newVal) {
            this.baseObservedNew = newVal;
        }

        @OnClientFieldChange("sharedName")
        private void onChildShared(String oldVal, String newVal) {
            this.childObservedNew = newVal;
        }

        String baseSharedName() {
            return super.sharedName;
        }

        String childSharedName() {
            return this.sharedName;
        }
    }

    @Test
    void scansParentBeforeChildAndAllowsFinalInPlaceContainers() {
        ValidFinalContainers valid = new ValidFinalContainers();
        assertEquals(5, valid.getManagedHolder().classData().persistFields().size());
        assertEquals(5, valid.getManagedHolder().classData().syncFields().size());

        ChildManaged child = new ChildManaged();
        ETManagedClassData data = child.getManagedHolder().classData();
        assertEquals(
                List.of("alpha", "sharedName", "beta"),
                data.persistFields().stream().map(ETManagedFieldData::fieldName).toList()
        );
        assertEquals("base_a", data.field("alpha").persistKey());
        assertEquals("beta", data.field("beta").persistKey());
        assertTrue(data.field("beta").isRerender());
    }

    @Test
    void shadowedParentChildFieldsPreserveBothInParentFirstOrder() {
        ShadowingChildManaged shadowed = new ShadowingChildManaged();
        ETManagedClassData data = shadowed.getManagedHolder().classData();
        assertEquals(3, data.persistFields().size());
        assertEquals(2, data.syncFieldsNamed("sharedName").size());
    }

    // --- Fail-fast negative classes ---

    static class InvalidFinalPrimitive implements IETManaged {
        private final ETManagedHolder holder = new ETManagedHolder(this);
        @AutoPersist final int bad = 42;
        @Override public ETManagedHolder getManagedHolder() { return holder; }
    }

    static class InvalidFinalString implements IETManaged {
        private final ETManagedHolder holder = new ETManagedHolder(this);
        @AutoSync final String bad = "immutable";
        @Override public ETManagedHolder getManagedHolder() { return holder; }
    }

    static class InvalidFinalBlockPos implements IETManaged {
        private final ETManagedHolder holder = new ETManagedHolder(this);
        @AutoPersist final BlockPos bad = BlockPos.ZERO;
        @Override public ETManagedHolder getManagedHolder() { return holder; }
    }

    static class InvalidStaticField implements IETManaged {
        private final ETManagedHolder holder = new ETManagedHolder(this);
        @AutoPersist static int bad = 1;
        @Override public ETManagedHolder getManagedHolder() { return holder; }
    }

    static class InvalidRerenderWithoutSync implements IETManaged {
        private final ETManagedHolder holder = new ETManagedHolder(this);
        @AutoPersist @AutoRerender int bad = 1;
        @Override public ETManagedHolder getManagedHolder() { return holder; }
    }

    static class InvalidDuplicateKeySameClass implements IETManaged {
        private final ETManagedHolder holder = new ETManagedHolder(this);
        @AutoPersist("same_key") int first = 1;
        @AutoPersist("same_key") int second = 2;
        @Override public ETManagedHolder getManagedHolder() { return holder; }
    }

    static class UnregisteredCustomPojo {
        int x;
    }

    static class InvalidUnsupportedType implements IETManaged {
        private final ETManagedHolder holder = new ETManagedHolder(this);
        @AutoPersist UnregisteredCustomPojo bad = new UnregisteredCustomPojo();
        @Override public ETManagedHolder getManagedHolder() { return holder; }
    }

    static class InvalidSavedDataWithSync extends ETManagedSavedData {
        @AutoPersist @AutoSync int syncedInSavedData = 1;
    }

    static class InvalidCallbackTargetMissing implements IETManaged {
        private final ETManagedHolder holder = new ETManagedHolder(this);
        @AutoSync int count = 0;
        @OnClientFieldChange("typoCount") void onBad() {}
        @Override public ETManagedHolder getManagedHolder() { return holder; }
    }

    static class InvalidCallbackTargetNotSynced implements IETManaged {
        private final ETManagedHolder holder = new ETManagedHolder(this);
        @AutoPersist int persistOnly = 0;
        @OnClientFieldChange("persistOnly") void onBad() {}
        @Override public ETManagedHolder getManagedHolder() { return holder; }
    }

    static class InvalidCallbackArgCount implements IETManaged {
        private final ETManagedHolder holder = new ETManagedHolder(this);
        @AutoSync int count = 0;
        @OnClientFieldChange("count") void onBad(int onlyNew) {}
        @Override public ETManagedHolder getManagedHolder() { return holder; }
    }

    static class InvalidCallbackPrimitiveForNullable implements IETManaged {
        private final ETManagedHolder holder = new ETManagedHolder(this);
        @AutoSync Integer nullableCount = 0;
        @OnClientFieldChange("nullableCount") void onBad(int oldV, int newV) {}
        @Override public ETManagedHolder getManagedHolder() { return holder; }
    }

    @Test
    void failFastRejectsAllInvalidDeclarations() {
        assertThrows(IllegalStateException.class, InvalidFinalPrimitive::new);
        assertThrows(IllegalStateException.class, InvalidFinalString::new);
        assertThrows(IllegalStateException.class, InvalidFinalBlockPos::new);
        assertThrows(IllegalStateException.class, InvalidStaticField::new);
        assertThrows(IllegalStateException.class, InvalidRerenderWithoutSync::new);
        assertThrows(IllegalStateException.class, InvalidDuplicateKeySameClass::new);
        assertThrows(IllegalStateException.class, InvalidUnsupportedType::new);
        assertThrows(IllegalStateException.class, InvalidSavedDataWithSync::new);
        assertThrows(IllegalStateException.class, InvalidCallbackTargetMissing::new);
        assertThrows(IllegalStateException.class, InvalidCallbackTargetNotSynced::new);
        assertThrows(IllegalStateException.class, InvalidCallbackArgCount::new);
        assertThrows(IllegalStateException.class, InvalidCallbackPrimitiveForNullable::new);
    }
}
