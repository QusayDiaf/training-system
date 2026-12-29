package shared.protocol;

import java.io.*;

/** Each frame has its own stream and limits. Never deserialize an unbounded network stream. */
public final class Wire {
    private Wire() {}
    private static final int REQUEST_LIMIT = 64 * 1024;
    private static final int RESPONSE_LIMIT = 4 * 1024 * 1024;
    private static final String COMMON = "maxdepth=16;maxrefs=100000;maxarray=50000;"
            + "java.lang.Number;java.lang.Long;java.lang.String;java.time.Ser;"
            + "java.time.LocalDateTime;shared.dto.CourseDTO;";
    private static final ObjectInputFilter REQUEST = ObjectInputFilter.Config.createFilter(COMMON
            + "shared.protocol.Request;shared.protocol.Action;shared.dto.StudentRegistration;shared.protocol.RoleChange;java.lang.Enum;java.lang.Double;!*");
    private static final ObjectInputFilter RESPONSE = ObjectInputFilter.Config.createFilter(COMMON
            + "shared.protocol.Response;shared.dto.AccountDTO;shared.dto.UserDTO;shared.dto.EnrollmentDTO;"
            + "java.lang.Integer;java.math.BigDecimal;java.math.BigInteger;byte;!*");

    public static void write(OutputStream stream, Serializable message) throws IOException {
        int limit = message instanceof Request ? REQUEST_LIMIT : RESPONSE_LIMIT;
        var buffer = new ByteArrayOutputStream();
        try (var objects = new ObjectOutputStream(buffer)) {
            objects.writeObject(message);
        }
        if (buffer.size() > limit) throw new IOException("Message too large");
        var out = new DataOutputStream(stream);
        out.writeInt(buffer.size());
        buffer.writeTo(out);
        out.flush();
    }

    public static <T> T read(InputStream stream, Class<T> type) throws IOException {
        boolean request = type == Request.class;
        var in = new DataInputStream(stream);
        int size = in.readInt();
        if (size <= 0 || size > (request ? REQUEST_LIMIT : RESPONSE_LIMIT))
            throw new StreamCorruptedException("Invalid frame length");
        byte[] bytes = new byte[size];
        in.readFully(bytes);
        try (var objects = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
            objects.setObjectInputFilter(request ? REQUEST : RESPONSE);
            Object value = objects.readObject();
            if (!type.isInstance(value)) throw new InvalidObjectException("Unexpected message");
            return type.cast(value);
        } catch (ClassNotFoundException ex) {
            throw new InvalidObjectException("Unknown type");
        }
    }
}
