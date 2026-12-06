package com.frwss.system.security.controller;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.ui.ExtendedModelMap;

import static org.assertj.core.api.Assertions.assertThat;

class AuthControllerTest {
    private final AuthController controller = new AuthController();

    @ParameterizedTest
    @CsvSource(value = {
            "true|true|true|danger|Invalid username or password.",
            "NULL|true|true|success|You have been logged out successfully.",
            "NULL|NULL|true|warning|Your session expired. Please sign in again."
    }, delimiter = '|', nullValues = "NULL")
    void loginShowsTheHighestPriorityAlert(String error, String logout, String expired,
                                           String type, String message) {
        var model = new ExtendedModelMap();

        assertThat(controller.login(error, logout, expired, model)).isEqualTo("security/login");
        assertThat(model.asMap()).containsEntry("alertType", type).containsEntry("alertMessage", message);
    }

    @Test
    void ordinaryLoginHasNoAlert() {
        var model = new ExtendedModelMap();

        assertThat(controller.login(null, null, null, model)).isEqualTo("security/login");
        assertThat(model.asMap()).isEmpty();
    }
}
