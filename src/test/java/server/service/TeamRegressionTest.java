package server.service;

import org.junit.jupiter.api.Test;

class TeamRegressionTest {
    @Test
    void originalTenScenarios() throws Exception {
        EnrollmentServiceConcurrencyTest.main(new String[0]);
    }
}
