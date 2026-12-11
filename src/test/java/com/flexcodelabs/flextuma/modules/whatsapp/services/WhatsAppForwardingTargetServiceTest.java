package com.flexcodelabs.flextuma.modules.whatsapp.services;

import com.flexcodelabs.flextuma.core.entities.auth.User;
import com.flexcodelabs.flextuma.core.entities.whatsapp.WhatsAppForwardingTarget;
import com.flexcodelabs.flextuma.core.entities.whatsapp.WhatsAppMetaApp;
import com.flexcodelabs.flextuma.core.entities.whatsapp.WhatsAppWebhookConfig;
import com.flexcodelabs.flextuma.core.helpers.CurrentUserResolver;
import com.flexcodelabs.flextuma.core.repositories.WhatsAppForwardingTargetRepository;
import com.flexcodelabs.flextuma.core.repositories.WhatsAppMetaAppRepository;
import com.flexcodelabs.flextuma.core.repositories.WhatsAppRelayDeliveryRepository;
import com.flexcodelabs.flextuma.core.repositories.WhatsAppWebhookConfigRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WhatsAppForwardingTargetServiceTest {
    @Mock private WhatsAppForwardingTargetRepository repository;
    @Mock private WhatsAppWebhookConfigRepository configRepository;
    @Mock private WhatsAppMetaAppRepository metaAppRepository;
    @Mock private WhatsAppRelayDeliveryRepository relayDeliveryRepository;
    @Mock private CurrentUserResolver currentUserResolver;
    @Mock private ApplicationEventPublisher eventPublisher;

    @InjectMocks private WhatsAppForwardingTargetService service;

    private final User owner = new User();
    private final WhatsAppMetaApp app = new WhatsAppMetaApp();
    private final WhatsAppForwardingTarget target = new WhatsAppForwardingTarget();
    private final WhatsAppWebhookConfig config = new WhatsAppWebhookConfig();

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        ReflectionTestUtils.setField(service, "eventPublisher", eventPublisher);
        owner.setId(UUID.randomUUID());
        app.setId(UUID.randomUUID());
        target.setId(UUID.randomUUID());
        target.setMetaApp(app);
        config.setId(UUID.randomUUID());
        config.setCreatedBy(owner);
        config.setMetaApp(app);
        when(repository.findOne(any(Specification.class))).thenReturn(Optional.of(target));
        lenient().when(currentUserResolver.getCurrentUser()).thenReturn(Optional.of(owner));
        lenient().when(configRepository.findById(config.getId())).thenReturn(Optional.of(config));
        lenient().when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void setExcluded_shouldSwitchAnAppDestinationOffAndBackOnForOneNumber() {
        assertSame(target, service.setExcluded(target.getId(), config.getId(), true));
        assertTrue(target.getExcludedConfigIds().contains(config.getId()));

        service.setExcluded(target.getId(), config.getId(), false);
        assertFalse(target.getExcludedConfigIds().contains(config.getId()));
    }

    @Test
    void setExcluded_shouldReject_whenNumberIsNotInTheDestinationsApp() {
        WhatsAppMetaApp other = new WhatsAppMetaApp();
        other.setId(UUID.randomUUID());
        config.setMetaApp(other);

        assertThrows(ResponseStatusException.class, () -> service.setExcluded(target.getId(), config.getId(), true));
    }

    @Test
    void setExcluded_shouldReject_whenDestinationBelongsToANumber() {
        target.setMetaApp(null);
        target.setConfig(config);

        assertThrows(ResponseStatusException.class, () -> service.setExcluded(target.getId(), config.getId(), true));
    }

    @Test
    void update_shouldKeepExclusions_whenAPlainUpdateArrives() {
        target.getExcludedConfigIds().add(config.getId());
        WhatsAppForwardingTarget incoming = new WhatsAppForwardingTarget();
        incoming.setActive(false);

        service.update(target.getId(), incoming);

        assertTrue(target.getExcludedConfigIds().contains(config.getId()));
        assertFalse(target.getActive());
    }
}
