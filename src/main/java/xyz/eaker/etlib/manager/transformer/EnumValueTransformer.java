package xyz.eaker.etlib.manager.transformer;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;
import xyz.eaker.etlib.api.IETValueTransformer;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Persists {@link Enum} constants by name (surviving enum constant reordering) and transmits
 * them over network packets as compact VarInt ordinals.
 */
public final class EnumValueTransformer<E extends Enum<E>> implements IETValueTransformer<E> {

    private final E[] constants;
    private final Map<String, E> byName;

    public EnumValueTransformer(Class<E> enumClass) {
        E[] vals = enumClass.getEnumConstants();
        if (vals == null) {
            throw new IllegalArgumentException("Not an enum class: " + enumClass.getName());
        }
        this.constants = vals;
        this.byName = new HashMap<>(vals.length * 2);
        for (E constant : vals) {
            this.byName.put(constant.name(), constant);
        }
    }

    @Override
    public void save(ValueOutput output, String key, E value) {
        output.putString(key, value.name());
    }

    @Override
    public @Nullable E load(ValueInput input, String key, @Nullable E existing) {
        Optional<String> nameOpt = input.getString(key);
        if (nameOpt.isPresent()) {
            E matched = byName.get(nameOpt.get());
            if (matched != null) {
                return matched;
            }
            return existing;
        }
        Optional<Integer> ordOpt = input.getInt(key);
        if (ordOpt.isPresent()) {
            int ord = ordOpt.get();
            if (ord >= 0 && ord < constants.length) {
                return constants[ord];
            }
        }
        return existing;
    }

    @Override
    public void writePacket(RegistryFriendlyByteBuf buf, E value) {
        buf.writeVarInt(value.ordinal());
    }

    @Override
    public @Nullable E readPacket(RegistryFriendlyByteBuf buf, @Nullable E existing) {
        int ord = buf.readVarInt();
        if (ord >= 0 && ord < constants.length) {
            return constants[ord];
        }
        return existing != null ? existing : (constants.length > 0 ? constants[0] : null);
    }
}
