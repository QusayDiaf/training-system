package shared.dto;

import java.io.Serializable;

/** Never contains a session token or credential. Profile IDs differ from the user's ID. */
public record AccountDTO(UserDTO user, Long studentId, Long instructorId,
                         boolean admin) implements Serializable {}
