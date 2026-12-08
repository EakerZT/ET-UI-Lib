package xyz.eaker.etlib.ui.sync;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Binary codec for sync payloads. Maps 1-to-1 to Minecraft 26.x StreamCodec in the NeoForge adapter.
 */
public interface ISyncCodec<T> {

    void encode(DataOutputStream out, T value) throws IOException;

    T decode(DataInputStream in) throws IOException;

    default byte[] toBytes(T value) {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             DataOutputStream dos = new DataOutputStream(baos)) {
            encode(dos, value);
            dos.flush();
            return baos.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to encode sync value", e);
        }
    }

    default T fromBytes(byte[] data) {
        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(data))) {
            return decode(dis);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to decode sync value", e);
        }
    }

    ISyncCodec<Integer> INT = new ISyncCodec<>() {
        @Override public void encode(DataOutputStream out, Integer value) throws IOException { out.writeInt(value); }
        @Override public Integer decode(DataInputStream in) throws IOException { return in.readInt(); }
    };

    ISyncCodec<Long> LONG = new ISyncCodec<>() {
        @Override public void encode(DataOutputStream out, Long value) throws IOException { out.writeLong(value); }
        @Override public Long decode(DataInputStream in) throws IOException { return in.readLong(); }
    };

    ISyncCodec<Float> FLOAT = new ISyncCodec<>() {
        @Override public void encode(DataOutputStream out, Float value) throws IOException { out.writeFloat(value); }
        @Override public Float decode(DataInputStream in) throws IOException { return in.readFloat(); }
    };

    ISyncCodec<Double> DOUBLE = new ISyncCodec<>() {
        @Override public void encode(DataOutputStream out, Double value) throws IOException { out.writeDouble(value); }
        @Override public Double decode(DataInputStream in) throws IOException { return in.readDouble(); }
    };

    ISyncCodec<Void> UNIT = new ISyncCodec<>() {
        @Override public void encode(DataOutputStream out, Void value) {}
        @Override public Void decode(DataInputStream in) { return null; }
    };

    ISyncCodec<Boolean> BOOLEAN = new ISyncCodec<>() {
        @Override public void encode(DataOutputStream out, Boolean value) throws IOException { out.writeBoolean(value); }
        @Override public Boolean decode(DataInputStream in) throws IOException { return in.readBoolean(); }
    };

    ISyncCodec<String> STRING = new ISyncCodec<>() {
        @Override public void encode(DataOutputStream out, String value) throws IOException { out.writeUTF(value != null ? value : ""); }
        @Override public String decode(DataInputStream in) throws IOException { return in.readUTF(); }
    };

    ISyncCodec<List<String>> STRING_LIST = new ISyncCodec<>() {
        @Override
        public void encode(DataOutputStream out, List<String> value) throws IOException {
            out.writeInt(value.size());
            for (String s : value) {
                out.writeUTF(s != null ? s : "");
            }
        }

        @Override
        public List<String> decode(DataInputStream in) throws IOException {
            int size = in.readInt();
            List<String> list = new ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                list.add(in.readUTF());
            }
            return list;
        }
    };

    static <E extends Enum<E>> ISyncCodec<E> enumCodec(Class<E> enumClass) {
        E[] constants = enumClass.getEnumConstants();
        return new ISyncCodec<>() {
            @Override
            public void encode(DataOutputStream out, E value) throws IOException {
                out.writeInt(value != null ? value.ordinal() : 0);
            }

            @Override
            public E decode(DataInputStream in) throws IOException {
                int ord = in.readInt();
                if (ord < 0 || ord >= constants.length) {
                    return constants[0];
                }
                return constants[ord];
            }
        };
    }
}
