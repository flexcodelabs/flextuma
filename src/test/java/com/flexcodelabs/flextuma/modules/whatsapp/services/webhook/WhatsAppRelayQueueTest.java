package com.flexcodelabs.flextuma.modules.whatsapp.services.webhook;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.flexcodelabs.flextuma.core.entities.whatsapp.WhatsAppForwardingTarget;
import com.flexcodelabs.flextuma.core.entities.whatsapp.WhatsAppMetaApp;
import com.flexcodelabs.flextuma.core.entities.whatsapp.WhatsAppRelayDelivery;
import com.flexcodelabs.flextuma.core.entities.whatsapp.WhatsAppWebhookConfig;
import com.flexcodelabs.flextuma.core.repositories.WhatsAppForwardingTargetRepository;
import com.flexcodelabs.flextuma.core.repositories.WhatsAppRelayDeliveryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WhatsAppRelayQueueTest {
    private static final Map<String, Object> PAYLOAD = Map.of("object", "whatsapp_business_account");

    @Mock private WhatsAppRelayDeliveryRepository deliveryRepository;
    @Mock private WhatsAppForwardingTargetRepository targetRepository;

    private WhatsAppRelayQueue queue;
    private WhatsAppWebhookConfig config;

    @BeforeEach
    void setUp() {
        queue = new WhatsAppRelayQueue(deliveryRepository, targetRepository, new ObjectMapper());
        config = new WhatsAppWebhookConfig();
        config.setId(UUID.randomUUID());
    }

    private static WhatsAppForwardingTarget target(String url) {
        WhatsAppForwardingTarget target = new WhatsAppForwardingTarget();
        target.setId(UUID.randomUUID());
        target.setUrl(url);
        return target;
    }

    private List<WhatsAppRelayDelivery> savedDeliveries(int count) {
        ArgumentCaptor<WhatsAppRelayDelivery> captor = ArgumentCaptor.forClass(WhatsAppRelayDelivery.class);
        verify(deliveryRepository, times(count)).save(captor.capture());
        return captor.getAllValues();
    }

    @Test
    void enqueue_shouldQueueNothing_whenNumberHasNoDestinations() {
        queue.enqueue(config, PAYLOAD);

        verify(deliveryRepository, never()).save(any());
    }

    @Test
    void enqueue_shouldFanOutToCallbackUrlNumberTargetsAndAppTargets() {
        config.setCallbackUrl("https://primary.example.com/hook");
        WhatsAppMetaApp app = new WhatsAppMetaApp();
        app.setId(UUID.randomUUID());
        config.setMetaApp(app);
        WhatsAppForwardingTarget numberTarget = target("https://crm.example.com/wa");
        WhatsAppForwardingTarget appTarget = target("https://analytics.example.com/wa");
        when(targetRepository.findActiveByConfigId(config.getId())).thenReturn(List.of(numberTarget));
        when(targetRepository.findActiveByMetaAppIdForConfig(app.getId(), config.getId())).thenReturn(List.of(appTarget));

        queue.enqueue(config, PAYLOAD);

        List<WhatsAppRelayDelivery> deliveries = savedDeliveries(3);
        assertEquals("https://primary.example.com/hook", deliveries.get(0).getUrl());
        assertNull(deliveries.get(0).getTarget());
        assertSame(numberTarget, deliveries.get(1).getTarget());
        assertSame(appTarget, deliveries.get(2).getTarget());
        deliveries.forEach(d -> assertSame(config, d.getConfig()));
    }

    @Test
    void enqueue_shouldRelayOnce_whenSameUrlIsListedTwice() {
        config.setCallbackUrl("https://primary.example.com/hook");
        when(targetRepository.findActiveByConfigId(config.getId()))
                .thenReturn(List.of(target("https://primary.example.com/hook"), target("https://crm.example.com/wa")));

        queue.enqueue(config, PAYLOAD);

        List<WhatsAppRelayDelivery> deliveries = savedDeliveries(2);
        assertNull(deliveries.get(0).getTarget());
        assertEquals("https://crm.example.com/wa", deliveries.get(1).getUrl());
    }
}
