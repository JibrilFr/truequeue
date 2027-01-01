package io.github.jibrilfr.truequeue.extension.commands;

import androidx.annotation.Nullable;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Reads and writes the few protobuf fields that are needed. The classes of the messages in the app have names that
 * change with every version, but the numbers of the fields never change.
 */
public final class Proto {

    private static final int VARINT = 0;
    private static final int FIXED_64 = 1;
    private static final int LENGTH_DELIMITED = 2;
    private static final int FIXED_32 = 5;

    private static final int CUT = -1;

    private Proto() {
    }

    /**
     * @param path The number of a field, then of a field inside it, and so on.
     * @return The content of the last field, or null if the message does not have it or is not valid.
     */
    @Nullable
    public static byte[] read(byte[] message, int... path) {
        byte[] content = message;
        for (int field : path) {
            content = readField(content, field);
            if (content == null) return null;
        }
        return content;
    }

    @Nullable
    private static byte[] readField(byte[] message, int wanted) {
        List<Field> fields = fields(message);
        if (fields == null) return null;
        for (Field field : fields) {
            if (field.number == wanted && field.content != null) return field.content;
        }
        return null;
    }

    /**
     * A field of a message.
     *
     * @param content What the field has, or null if it is a number.
     * @param bytes   The whole field, as it is in the message.
     */
    public record Field(int number, @Nullable byte[] content, byte[] bytes) {

        public static Field of(int number, byte[] content) {
            return new Field(number, content, message(number, content));
        }
    }

    /** @return The fields in their order, or null if the message is not valid. */
    @Nullable
    public static List<Field> fields(byte[] message) {
        List<Field> fields = new ArrayList<>();
        int[] position = {0};
        while (position[0] < message.length) {
            final int start = position[0];
            final long tag = readVarint(message, position);
            final int type = (int) (tag & 7);
            final long length;
            switch (type) {
                case VARINT -> {
                    readVarint(message, position);
                    length = 0;
                }
                case FIXED_64 -> length = 8;
                case FIXED_32 -> length = 4;
                case LENGTH_DELIMITED -> length = readVarint(message, position);
                default -> {
                    return null;
                }
            }
            if (position[0] == CUT || !isAvailable(message, position[0], length)) return null;
            final int end = position[0] + (int) length;
            byte[] content = type == LENGTH_DELIMITED ? Arrays.copyOfRange(message, position[0], end) : null;
            fields.add(new Field((int) (tag >>> 3), content, Arrays.copyOfRange(message, start, end)));
            position[0] = end;
        }
        return fields;
    }

    /** @return If the data has these bytes anywhere. */
    public static boolean contains(byte[] data, byte[] wanted) {
        return indexOf(data, wanted, 0) >= 0;
    }

    /** @return Where the bytes are in the data, from this index, or -1. */
    public static int indexOf(byte[] data, byte[] wanted, int from) {
        for (int start = from; start <= data.length - wanted.length; start++) {
            int same = 0;
            while (same < wanted.length && data[start + same] == wanted[same]) same++;
            if (same == wanted.length) return start;
        }
        return -1;
    }

    public static byte[] message(List<Field> fields) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        for (Field field : fields) output.write(field.bytes, 0, field.bytes.length);
        return output.toByteArray();
    }

    private static boolean isAvailable(byte[] message, int position, long length) {
        return length >= 0 && length <= message.length - position;
    }

    /**
     * Reads a number, that can use all the 64 bits.
     *
     * @param position Where the number starts. It becomes the end of the number, or {@link #CUT} if the number is not whole.
     */
    private static long readVarint(byte[] message, int[] position) {
        long value = 0;
        if (position[0] == CUT) return value;
        for (int shift = 0; shift < 64 && position[0] < message.length; shift += 7) {
            byte next = message[position[0]++];
            value |= (long) (next & 0x7F) << shift;
            if (next >= 0) return value;
        }
        position[0] = CUT;
        return value;
    }

    public static byte[] message(int field, byte[] content) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        writeVarint(output, (long) field << 3 | LENGTH_DELIMITED);
        writeVarint(output, content.length);
        output.write(content, 0, content.length);
        return output.toByteArray();
    }

    public static byte[] number(int field, long value) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        writeVarint(output, (long) field << 3 | VARINT);
        writeVarint(output, value);
        return output.toByteArray();
    }

    public static byte[] join(byte[]... parts) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        for (byte[] part : parts) output.write(part, 0, part.length);
        return output.toByteArray();
    }

    private static void writeVarint(ByteArrayOutputStream output, long value) {
        long rest = value;
        while ((rest & ~0x7FL) != 0) {
            output.write((int) (rest & 0x7F | 0x80));
            rest >>>= 7;
        }
        output.write((int) rest);
    }
}
