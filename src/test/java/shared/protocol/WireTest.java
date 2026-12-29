package shared.protocol;

import java.io.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WireTest {
    @Test void rejectInvalidFrames() {
        assertThrows(StreamCorruptedException.class, () ->
                Wire.read(new ByteArrayInputStream(new byte[]{1,0,0,0}),Request.class));
        assertThrows(EOFException.class, () ->
                Wire.read(new ByteArrayInputStream(new byte[]{0,0,0,8,1}),Request.class));
    }

    @Test void rejectUnexpectedObjects() throws Exception {
        var out = new ByteArrayOutputStream();
        Wire.write(out,new java.util.Date());
        assertThrows(InvalidClassException.class, () ->
                Wire.read(new ByteArrayInputStream(out.toByteArray()),Request.class));
    }
}
