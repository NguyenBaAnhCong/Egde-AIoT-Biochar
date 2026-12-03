package vn.aiot.biochar.modules.devices;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

class DeviceControllerAuthorizationTest {

    private AnnotationConfigApplicationContext context;
    private DeviceController controller;

    @BeforeEach
    void setUp() {
        DeviceService deviceService = mock(DeviceService.class);
        when(deviceService.listDevices()).thenReturn(List.of());
        when(deviceService.listReadings(null, null, null, null, null, 100)).thenReturn(List.of());
        when(deviceService.listConfigs(any(UUID.class))).thenReturn(List.of());

        context = new AnnotationConfigApplicationContext();
        context.register(MethodSecurityConfiguration.class);
        context.registerBean(DeviceService.class, () -> deviceService);
        context.registerBean(DeviceController.class, () -> new DeviceController(deviceService));
        context.refresh();
        controller = context.getBean(DeviceController.class);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        context.close();
    }

    @Test
    void allowsApiKeyReadScopeForAllReadEndpoints() {
        authenticate("SCOPE_iot.read");

        assertDoesNotThrow(controller::listDevices);
        assertDoesNotThrow(() -> controller.listReadings(null, null, null, null, null, 100));
        assertDoesNotThrow(() -> controller.listConfigs(UUID.randomUUID()));
    }

    @Test
    void allowsUserPermission() {
        authenticate("iot.read");

        assertDoesNotThrow(controller::listDevices);
    }

    @Test
    void deniesOtherScopes() {
        authenticate("SCOPE_ml.inference");

        assertThrows(AccessDeniedException.class, controller::listDevices);
    }

    private void authenticate(String authority) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "test-principal", null, List.of(new SimpleGrantedAuthority(authority))));
    }

    @Configuration
    @EnableMethodSecurity
    static class MethodSecurityConfiguration {
    }
}
