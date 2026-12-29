package shared.protocol;

import java.io.Serializable;

/** Only an authenticated administrator can submit a change. */
public record RoleChange(long userId, boolean student, boolean instructor, boolean admin)
        implements Serializable {}
