package com.portofino.rtmuworldconverter;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Java の直列化データを、クラス名と欄の表として読む。元のクラスは要らない */
final class JavaObjects {
    /** extra: クラスが自分で書き足した物 */
    record Instance(String type, Map<String, Object> fields, List<Object> extra) {
    }

    private record Field(char code, String name) {
    }

    private record Description(String name, int flags, List<Field> fields, Description parent) {
    }

    private static final int FIRST_HANDLE = 0x7E0000;
    private static final int NULL = 0x70, REFERENCE = 0x71, CLASS_DESCRIPTION = 0x72, OBJECT = 0x73, STRING = 0x74, ARRAY = 0x75,
            CLASS = 0x76, BLOCK = 0x77, END_BLOCK = 0x78, RESET = 0x79, LONG_BLOCK = 0x7A, LONG_STRING = 0x7C, ENUM = 0x7E;
    private static final int WRITES_EXTRA = 1, EXTERNAL = 4, EXTERNAL_BLOCKS = 8;

    private final DataInputStream in;
    /** 一度出た物は番号で指される */
    private final List<Object> seen = new ArrayList<>();

    private JavaObjects(byte[] bytes) {
        this.in = new DataInputStream(new ByteArrayInputStream(bytes));
    }

    /** 数の箱は値、列挙は名前、ArrayList は List、int[] はそのまま、他は Instance */
    static Object read(byte[] bytes) throws IOException {
        JavaObjects reader = new JavaObjects(bytes);
        if (reader.in.readUnsignedShort() != 0xACED || reader.in.readUnsignedShort() != 5) {
            throw new IOException("Not a Java object stream");
        }
        return reader.content(reader.in.readUnsignedByte());
    }

    private Object content(int tag) throws IOException {
        switch (tag) {
            case NULL:
                return null;
            case REFERENCE:
                return this.seen.get(this.in.readInt() - FIRST_HANDLE);
            case STRING:
                return this.remember(this.in.readUTF());
            case LONG_STRING:
                return this.remember(modifiedUtf(this.in.readNBytes(Math.toIntExact(this.in.readLong()))));
            case CLASS_DESCRIPTION:
                return this.description(tag);
            case CLASS:
                return this.remember(this.description(this.in.readUnsignedByte()));
            case OBJECT:
                return this.object();
            case ARRAY:
                return this.array();
            case ENUM: {
                this.description(this.in.readUnsignedByte());
                int slot = this.reserve();
                Object name = this.content(this.in.readUnsignedByte());
                this.seen.set(slot, name);
                return name;
            }
            case RESET:
                this.seen.clear();
                return this.content(this.in.readUnsignedByte());
            default:
                throw new IOException("Unsupported object stream tag " + tag);
        }
    }

    private Object remember(Object value) {
        this.seen.add(value);
        return value;
    }

    private int reserve() {
        this.seen.add(null);
        return this.seen.size() - 1;
    }

    private Description description(int tag) throws IOException {
        if (tag == NULL) {
            return null;
        }
        if (tag == REFERENCE) {
            return (Description) this.seen.get(this.in.readInt() - FIRST_HANDLE);
        }
        if (tag != CLASS_DESCRIPTION) {
            throw new IOException("Unsupported class description " + tag);
        }
        String name = this.in.readUTF();
        this.in.readLong();
        int slot = this.reserve();
        int flags = this.in.readUnsignedByte();
        List<Field> fields = new ArrayList<>();
        for (int count = this.in.readUnsignedShort(); count > 0; count--) {
            char code = (char) this.in.readUnsignedByte();
            String field = this.in.readUTF();
            if (code == 'L' || code == '[') {
                // 型の名前
                this.content(this.in.readUnsignedByte());
            }
            fields.add(new Field(code, field));
        }
        this.extra();
        Description made = new Description(name, flags, fields, this.description(this.in.readUnsignedByte()));
        this.seen.set(slot, made);
        return made;
    }

    /** 終わりの印までの物。生のバイトは捨てる */
    private List<Object> extra() throws IOException {
        List<Object> objects = new ArrayList<>();
        for (int tag; (tag = this.in.readUnsignedByte()) != END_BLOCK; ) {
            if (tag == BLOCK) {
                this.in.skipNBytes(this.in.readUnsignedByte());
            } else if (tag == LONG_BLOCK) {
                this.in.skipNBytes(this.in.readInt());
            } else {
                objects.add(this.content(tag));
            }
        }
        return objects;
    }

    private Object object() throws IOException {
        Description type = this.description(this.in.readUnsignedByte());
        int slot = this.reserve();
        Instance made = new Instance(type.name, new LinkedHashMap<>(), new ArrayList<>());
        this.seen.set(slot, made);
        List<Description> chain = new ArrayList<>();
        for (Description part = type; part != null; part = part.parent) {
            chain.addFirst(part);
        }
        // 親のクラスの分から順に並んでいる
        for (Description part : chain) {
            if ((part.flags & EXTERNAL) != 0) {
                if ((part.flags & EXTERNAL_BLOCKS) == 0) {
                    throw new IOException("Unsupported class " + part.name);
                }
                made.extra.addAll(this.extra());
                continue;
            }
            for (Field field : part.fields) {
                made.fields.put(field.name, this.value(field.code));
            }
            if ((part.flags & WRITES_EXTRA) != 0) {
                made.extra.addAll(this.extra());
            }
        }
        Object plain = switch (type.name) {
            case "java.lang.Integer", "java.lang.Long", "java.lang.Double", "java.lang.Float", "java.lang.Boolean",
                 "java.lang.Short", "java.lang.Byte", "java.lang.Character" -> made.fields.get("value");
            case "java.util.ArrayList", "java.util.LinkedList" -> made.extra;
            default -> made;
        };
        this.seen.set(slot, plain);
        return plain;
    }

    private Object array() throws IOException {
        Description type = this.description(this.in.readUnsignedByte());
        int slot = this.reserve();
        int size = this.in.readInt();
        char code = type.name.charAt(1);
        Object made;
        if (code == 'I') {
            int[] values = new int[size];
            for (int i = 0; i < size; i++) {
                values[i] = this.in.readInt();
            }
            made = values;
        } else {
            List<Object> values = new ArrayList<>();
            for (int i = 0; i < size; i++) {
                values.add(this.value(code));
            }
            made = values;
        }
        this.seen.set(slot, made);
        return made;
    }

    private Object value(char code) throws IOException {
        return switch (code) {
            case 'B' -> this.in.readByte();
            case 'C' -> this.in.readChar();
            case 'D' -> this.in.readDouble();
            case 'F' -> this.in.readFloat();
            case 'I' -> this.in.readInt();
            case 'J' -> this.in.readLong();
            case 'S' -> this.in.readShort();
            case 'Z' -> this.in.readBoolean();
            default -> this.content(this.in.readUnsignedByte());
        };
    }

    /** 64 KB を超える文字列。DataInput の書き方と同じ */
    private static String modifiedUtf(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length);
        for (int i = 0; i < bytes.length; ) {
            int first = bytes[i] & 255;
            if (first < 0x80) {
                out.append((char) first);
                i++;
            } else if (first < 0xE0) {
                out.append((char) ((first & 0x1F) << 6 | bytes[i + 1] & 0x3F));
                i += 2;
            } else {
                out.append((char) ((first & 0x0F) << 12 | (bytes[i + 1] & 0x3F) << 6 | bytes[i + 2] & 0x3F));
                i += 3;
            }
        }
        return out.toString();
    }
}
