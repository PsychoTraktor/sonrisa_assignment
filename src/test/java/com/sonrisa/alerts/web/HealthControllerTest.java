package com.sonrisa.alerts.web;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HealthControllerTest {

    @Test
    void healthReturnsOk() {
        HealthController controller = new HealthController();

        assertThat(controller.health()).isEqualTo("OK");
    }
}
