package it.unina.picus.identity.web;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.ui.Model;

import static org.assertj.core.api.Assertions.assertThat;

class LoginControllerTest {

    @Test
    void demoAccountsShownOnlyWithDevOrDemoProfile() {
        assertThat(showDemoAccountsWithProfile("dev")).isTrue();
        assertThat(showDemoAccountsWithProfile("demo")).isTrue();
        assertThat(showDemoAccountsWithProfile("prod")).isFalse();
        assertThat(showDemoAccountsWithProfile()).isFalse();
    }

    private boolean showDemoAccountsWithProfile(String... profiles) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(profiles);
        Model model = new ExtendedModelMap();
        new LoginController(environment).loginPage(model);
        return Boolean.TRUE.equals(model.getAttribute("showDemoAccounts"));
    }
}
