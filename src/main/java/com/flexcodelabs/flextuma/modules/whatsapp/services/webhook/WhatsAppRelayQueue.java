package com.flexcodelabs.flextuma.modules.whatsapp.services.webhook;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flexcodelabs.flextuma.core.entities.whatsapp.WhatsAppForwardingTarget;
import com.flexcodelabs.flextuma.core.entities.whatsapp.WhatsAppMetaApp;
import com.flexcodelabs.flextuma.core.entities.whatsapp.WhatsAppRelayDelivery;
import com.flexcodelabs.flextuma.core.entities.whatsapp.WhatsAppWebhookConfig;
import com.flexcodelabs.flextuma.core.repositories.WhatsAppForwardingTargetRepository;
import com.flexcodelabs.flextuma.core.repositories.WhatsAppRelayDeliveryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Fans one routed WhatsApp payload out to every receiving system of its number: the config's own
 * callback URL, the number's extra forwarding targets, then the targets of its shared Meta app
 * (minus any switched off for this number).
 * Each gets its own relay delivery (and retries); a URL listed twice is only relayed once.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WhatsAppRelayQueue {
    private final WhatsAppRelayDeliveryRepository relayDeliveryRepository;
    private final WhatsAppForwardingTargetRepository targetRepository;
    private final ObjectMapper objectMapper;

    public void enqueue(WhatsAppWebhookConfig config, Map<String, Object> payload) {
        List<Destination> destinations = destinationsOf(config);
        if (destinations.isEmpty()) {
            return;
        }
        String body;
        try {
            body = objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            log.warn("Unable to serialise WhatsApp relay for config [{}]: {}", config.getId(), e.getMessage());
            return;
        }
        destinations.forEach(destination -> save(config, destination, body));
    }

    private List<Destination> destinationsOf(WhatsAppWebhookConfig config) {
        List<Destination> destinations = new ArrayList<>();
        Set<String> seenUrls = new HashSet<>();
        addIfNew(destinations, seenUrls, config.getCallbackUrl(), null);
        targetRepository.findActiveByConfigId(config.getId())
                .forEach(target -> addIfNew(destinations, seenUrls, target.getUrl(), target));
        WhatsAppMetaApp app = config.getMetaApp();
        if (app != null && app.getId() != null) {
            targetRepository.findActiveByMetaAppIdForConfig(app.getId(), config.getId())
                    .forEach(target -> addIfNew(destinations, seenUrls, target.getUrl(), target));
        }
        return destinations;
    }

    private static void addIfNew(List<Destination> destinations, Set<String> seenUrls, String url, WhatsAppForwardingTarget target) {
        if (url == null || url.isBlank() || !seenUrls.add(url.trim())) {
            return;
        }
        destinations.add(new Destination(url.trim(), target));
    }

    private void save(WhatsAppWebhookConfig config, Destination destination, String body) {
        try {
            WhatsAppRelayDelivery delivery = new WhatsAppRelayDelivery();
            delivery.setConfig(config);
            delivery.setTarget(destination.target());
            delivery.setUrl(destination.url());
            delivery.setCreatedBy(config.getCreatedBy());
            delivery.setPayload(body);
            relayDeliveryRepository.save(delivery);
        } catch (RuntimeException e) {
            log.warn("Unable to queue WhatsApp relay for config [{}] to [{}]: {}", config.getId(), destination.url(), e.getMessage());
        }
    }

    private record Destination(String url, WhatsAppForwardingTarget target) {
    }
}
