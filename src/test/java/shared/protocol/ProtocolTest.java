/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package shared.protocol;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;









public class ProtocolTest {

    @Test
    public void testLoginRequest() {

        Request request = new Request(
                Action.LOGIN,
                "student@example.com",
                "test123",
                null
        );

        assertEquals(Action.LOGIN, request.getAction());
        assertEquals("student@example.com", request.getEmail());
        assertEquals("test123", request.getPassword());
        assertNull(request.getCourseId());
    }
    @Test
    public void testEnrollmentRequest() {

        Request request = new Request(
                Action.ENROLL,
                null,
                null,
                5L
        );

        assertEquals(Action.ENROLL, request.getAction());
        assertEquals(Long.valueOf(5L), request.getCourseId());
        assertNull(request.getEmail());
        assertNull(request.getPassword());
    }

    @Test
    public void testSuccessfulResponse() {

        Response response = Response.success(
                "Registration successful",
                "ENROLLED"
        );

        assertTrue(response.isSuccess());
        assertEquals("Registration successful",
                response.getMessage());
        assertEquals("ENROLLED", response.getData());
        assertNull(response.getErrorCode());
    }

    @Test
    public void testFailedResponse() {

        Response response = Response.failure(
                "REGISTRATION_CLOSED",
                "Registration is closed"
        );

        assertFalse(response.isSuccess());
        assertEquals("REGISTRATION_CLOSED",
                response.getErrorCode());
        assertEquals("Registration is closed",
                response.getMessage());
        assertNull(response.getData());
    }

    @Test
    public void testGetCoursesRequest() {

        Request request = new Request(
                Action.GET_COURSES,
                null,
                null,
                null
        );

        assertEquals(Action.GET_COURSES,
                request.getAction());
        assertNull(request.getCourseId());
        assertNull(request.getEmail());
        assertNull(request.getPassword());
  
    }
    @Test
    public void testRequestSerialization() throws Exception {

        Request original = new Request(
                Action.ENROLL,
                null,
                null,
                5L
        );

        ByteArrayOutputStream buffer =
                new ByteArrayOutputStream();

        try (ObjectOutputStream output =
                     new ObjectOutputStream(buffer)) {

            output.writeObject(original);
        }

        byte[] bytes = buffer.toByteArray();

        Request restored;

        try (ObjectInputStream input =
                     new ObjectInputStream(
                             new ByteArrayInputStream(bytes))) {

            restored = (Request) input.readObject();
        }

        assertEquals(original.getAction(),
                restored.getAction());

        assertEquals(original.getCourseId(),
                restored.getCourseId());

        assertNull(restored.getEmail());
        assertNull(restored.getPassword());
    }
    @Test
    public void testResponseSerialization() throws Exception {

        Response original = Response.success(
                "Registration successful",
                "ENROLLED"
        );

        ByteArrayOutputStream buffer =
                new ByteArrayOutputStream();

        try (ObjectOutputStream output =
                     new ObjectOutputStream(buffer)) {

            output.writeObject(original);
        }

        byte[] bytes = buffer.toByteArray();

        Response restored;

        try (ObjectInputStream input =
                     new ObjectInputStream(
                             new ByteArrayInputStream(bytes))) {

            restored = (Response) input.readObject();
        }

        assertTrue(restored.isSuccess());

        assertEquals(original.getMessage(),
                restored.getMessage());

        assertEquals(original.getData(),
                restored.getData());

        assertNull(restored.getErrorCode());
    }
}