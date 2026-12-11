package com.flexcodelabs.flextuma.modules.whatsapp.services;

import com.flexcodelabs.flextuma.core.entities.auth.User;
import com.flexcodelabs.flextuma.core.entities.sms.SmsConnector;
import com.flexcodelabs.flextuma.core.entities.whatsapp.WhatsAppInboxMessage;
import com.flexcodelabs.flextuma.core.entities.whatsapp.WhatsAppRelayDelivery;
import com.flexcodelabs.flextuma.core.entities.whatsapp.WhatsAppMetaApp;
import com.flexcodelabs.flextuma.core.entities.whatsapp.WhatsAppWebhookConfig;
import com.flexcodelabs.flextuma.core.enums.WhatsAppRelayStatus;
import com.flexcodelabs.flextuma.core.helpers.CurrentUserResolver;
import com.flexcodelabs.flextuma.core.helpers.HttpsUrlValidator;
import com.flexcodelabs.flextuma.core.repositories.SmsConnectorRepository;
import com.flexcodelabs.flextuma.core.repositories.WhatsAppForwardingTargetRepository;
import com.flexcodelabs.flextuma.core.repositories.WhatsAppInboxMessageRepository;
import com.flexcodelabs.flextuma.core.repositories.WhatsAppMetaAppRepository;
import com.flexcodelabs.flextuma.core.repositories.WhatsAppRelayDeliveryRepository;
import com.flexcodelabs.flextuma.core.repositories.WhatsAppWebhookConfigRepository;
import com.flexcodelabs.flextuma.core.services.BaseService;
import com.flexcodelabs.flextuma.modules.whatsapp.dtos.WhatsAppActivityItemDTO;
import com.flexcodelabs.flextuma.modules.whatsapp.dtos.WhatsAppWebhookOverviewDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import com.flexcodelabs.flextuma.core.helpers.TokenGenerator;

@Service @RequiredArgsConstructor
public class WhatsAppWebhookConfigService extends BaseService<WhatsAppWebhookConfig> {
    private static final String WHATSAPP_PROVIDER = "WHATSAPP";

    private final WhatsAppWebhookConfigRepository repository;
    private final WhatsAppInboxMessageService inboxMessageService;
    private final WhatsAppRelayDeliveryService relayDeliveryService;
    private final SmsConnectorRepository smsConnectorRepository;
    private final WhatsAppMetaAppRepository metaAppRepository;
    private final WhatsAppInboxMessageRepository inboxMessageRepository;
    private final WhatsAppRelayDeliveryRepository relayDeliveryRepository;
    private final CurrentUserResolver currentUserResolver;
    private final WhatsAppEventRetentionPolicy eventRetentionPolicy;
    private final WhatsAppForwardingTargetRepository forwardingTargetRepository;
    @Value("${flextuma.public-base-url:}") private String publicBaseUrl;
    protected JpaRepository<WhatsAppWebhookConfig, UUID> getRepository() { return repository; }
    protected JpaSpecificationExecutor<WhatsAppWebhookConfig> getRepositoryAsExecutor() { return repository; }
    // Each configuration is tenant-scoped by BaseService, so every signed-in
    // user can manage only their own WhatsApp webhook configurations.
    protected String getReadPermission() { return "ALL"; }
    protected String getAddPermission() { return "ALL"; }
    protected String getUpdatePermission() { return "ALL"; }
    protected String getDeletePermission() { return "ALL"; }
    public String getEntityPlural() { return WhatsAppWebhookConfig.NAME_PLURAL; }
    protected String getEntitySingular() { return WhatsAppWebhookConfig.NAME_SINGULAR; }
    public String getPropertyName() { return WhatsAppWebhookConfig.PLURAL; }
    protected String getTableName() { return "whatsapp_webhook_config"; }

    @Override protected void onPreSave(WhatsAppWebhookConfig entity) { provisionMetaCallback(entity); validate(entity); }
    @Override protected WhatsAppWebhookConfig onPreUpdate(WhatsAppWebhookConfig entity, WhatsAppWebhookConfig old) {
        // Meta-facing values other than verifyToken are owned by Flextuma, rather than being
        // supplied or overwritten by a client update. verifyToken is a shared secret the caller
        // also configures on Meta's side, so -- like appSecret/signingSecret -- it can be rotated
        // by submitting a new value; submitting back the masked "****" placeholder is a no-op.
        entity.setCallbackToken(old.getCallbackToken());
        entity.setMetaCallbackUrl(old.getMetaCallbackUrl());
        entity.setLastVerifiedAt(old.getLastVerifiedAt());
        entity.setLastEventAt(old.getLastEventAt());
        if (entity.getVerifyToken() != null && entity.getVerifyToken().contains("****")) entity.setVerifyToken(old.getVerifyToken());
        if (entity.getSigningSecret() != null && entity.getSigningSecret().contains("****")) entity.setSigningSecret(old.getSigningSecret());
        if (entity.getAppSecret() != null && entity.getAppSecret().contains("****")) entity.setAppSecret(old.getAppSecret());
        WhatsAppWebhookConfig merged = super.onPreUpdate(entity, old); validate(merged); return merged;
    }
    // Inbox messages and relay deliveries reference their config without a cascade, so deleting
    // a number that has history would fail on the foreign key with an unhelpful database error.
    @Override
    protected void validateDelete(WhatsAppWebhookConfig entity) {
        if (inboxMessageRepository.existsByConfigId(entity.getId()) || relayDeliveryRepository.existsByConfigId(entity.getId())) {
            throw new IllegalStateException("This number has message history, so it can't be removed. Pause it instead.");
        }
        // A number without relay history has no deliveries pointing at its forwarding targets.
        forwardingTargetRepository.deleteByConfigId(entity.getId());
    }

    private void provisionMetaCallback(WhatsAppWebhookConfig entity) {
        if (publicBaseUrl == null || publicBaseUrl.isBlank()) throw new IllegalStateException("FLEXTUMA_PUBLIC_BASE_URL must be configured before WhatsApp webhooks can be created");
        // A caller may supply their own verifyToken (so they know the value to paste into Meta);
        // otherwise Flextuma generates one, which is only ever readable in full via a future rotation.
        if (entity.getVerifyToken() == null || entity.getVerifyToken().isBlank()) {
            entity.setVerifyToken(TokenGenerator.generateSecureToken(32));
        }
        entity.setCallbackToken(UUID.randomUUID().toString().replace("-", ""));
        entity.setMetaCallbackUrl(publicBaseUrl.replaceAll("/+$", "") + "/api/webhooks/whatsapp/" + entity.getCallbackToken());
    }
    private void validate(WhatsAppWebhookConfig entity) {
        validateCallbackUrl(entity);
        validateConnector(entity);
        validateMetaApp(entity);
        eventRetentionPolicy.validateOverride(entity.getEventRetentionDays());
    }

    private void validateCallbackUrl(WhatsAppWebhookConfig entity) {
        HttpsUrlValidator.requireHttpsIfPresent(entity.getCallbackUrl(), "callbackUrl");
    }

    // The linked connector supplies the Meta access token WhatsAppMediaService uses to download
    // inbound media, so it must actually be a WhatsApp connector owned by the current user --
    // EntityAssociationReferenceResolver only resolves the id to a proxy, it never checks either.
    private void validateConnector(WhatsAppWebhookConfig entity) {
        if (entity.getConnector() == null || entity.getConnector().getId() == null) {
            return;
        }
        SmsConnector connector = smsConnectorRepository.findByIdAndActiveTrue(entity.getConnector().getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Connector not found or inactive"));
        if (!WHATSAPP_PROVIDER.equals(connector.getProvider())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Connector must be a WhatsApp connector");
        }
        User currentUser = currentUserResolver.getCurrentUser()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not authenticated"));
        if (connector.getCreatedBy() == null || !connector.getCreatedBy().getId().equals(currentUser.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only link your own WhatsApp connector");
        }
        entity.setConnector(connector);
    }

    // A shared Meta app's secret validates every event routed to this config, so -- like the
    // connector -- it must belong to the current user.
    private void validateMetaApp(WhatsAppWebhookConfig entity) {
        if (entity.getMetaApp() == null || entity.getMetaApp().getId() == null) {
            return;
        }
        WhatsAppMetaApp app = metaAppRepository.findByIdAndActiveTrue(entity.getMetaApp().getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Meta app not found or inactive"));
        if (!isOwnedByCurrentUser(app.getCreatedBy())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only link your own Meta app");
        }
        entity.setMetaApp(app);
    }

    private boolean isOwnedByCurrentUser(User owner) {
        User currentUser = currentUserResolver.getCurrentUser()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not authenticated"));
        return owner != null && owner.getId().equals(currentUser.getId());
    }

    private static final int OVERVIEW_SCAN_LIMIT = 5000;

    // findAllPaginated below is called on `this`, which bypasses the Spring proxy that backs
    // BaseService's own @Transactional -- without a transaction open here, EntityResponseInitializer
    // hits a LazyInitializationException initializing WhatsAppWebhookConfig.createdBy.
    @Transactional(readOnly = true)
    public WhatsAppWebhookOverviewDTO getOverview() {
        LocalDateTime now = LocalDateTime.now();

        List<WhatsAppInboxMessage> recentMessages = inboxMessageService.findAllPaginated(
                PageRequest.of(0, OVERVIEW_SCAN_LIMIT, Sort.by(Sort.Direction.DESC, "receivedAt")),
                List.of(), null, "AND").getData();

        List<WhatsAppRelayDelivery> recentDeliveries = relayDeliveryService.findAllPaginated(
                PageRequest.of(0, OVERVIEW_SCAN_LIMIT, Sort.by(Sort.Direction.DESC, "created")),
                List.of(), null, "AND").getData();

        List<WhatsAppWebhookConfig> configs = findAllPaginated(
                PageRequest.of(0, 200, Sort.by(Sort.Direction.DESC, "created")), List.of(), null, "AND").getData();

        return WhatsAppWebhookOverviewDTO.builder()
                .eventsLast24h(countSince(recentMessages, now.minusHours(24)))
                .eventsPrevious24h(countBetween(recentMessages, now.minusHours(48), now.minusHours(24)))
                .eventsHourly(hourlyBuckets(recentMessages, now))
                .deliverySuccessRate(deliverySuccessRate(recentDeliveries))
                .retriesLastHour(retriesSince(recentDeliveries, now.minusHours(1)))
                .p95LatencyMs(p95Latency(recentDeliveries))
                .configHealth(configHealth(configs, recentDeliveries, now))
                .activity(activity(recentMessages, recentDeliveries))
                .build();
    }

    private long countSince(List<WhatsAppInboxMessage> messages, LocalDateTime since) {
        return messages.stream().filter(m -> m.getReceivedAt().isAfter(since)).count();
    }

    private long countBetween(List<WhatsAppInboxMessage> messages, LocalDateTime start, LocalDateTime end) {
        return messages.stream()
                .filter(m -> m.getReceivedAt().isAfter(start) && !m.getReceivedAt().isAfter(end))
                .count();
    }

    private List<Long> hourlyBuckets(List<WhatsAppInboxMessage> messages, LocalDateTime now) {
        List<Long> buckets = new ArrayList<>();
        for (int hoursAgo = 23; hoursAgo >= 0; hoursAgo--) {
            LocalDateTime bucketStart = now.minusHours(hoursAgo + 1);
            LocalDateTime bucketEnd = now.minusHours(hoursAgo);
            long count = messages.stream()
                    .filter(m -> !m.getReceivedAt().isBefore(bucketStart) && m.getReceivedAt().isBefore(bucketEnd))
                    .count();
            buckets.add(count);
        }
        return buckets;
    }

    private Double deliverySuccessRate(List<WhatsAppRelayDelivery> deliveries) {
        long succeeded = deliveries.stream().filter(d -> d.getStatus() == WhatsAppRelayStatus.SUCCEEDED).count();
        long failed = deliveries.stream().filter(d -> d.getStatus() == WhatsAppRelayStatus.FAILED).count();
        long total = succeeded + failed;
        return total == 0 ? null : (double) succeeded / total * 100;
    }

    private long retriesSince(List<WhatsAppRelayDelivery> deliveries, LocalDateTime since) {
        return deliveries.stream()
                .filter(d -> d.getRetries() > 0 && d.getLastAttemptAt() != null && d.getLastAttemptAt().isAfter(since))
                .count();
    }

    private Long p95Latency(List<WhatsAppRelayDelivery> deliveries) {
        List<Long> latencies = deliveries.stream()
                .filter(d -> d.getStatus() == WhatsAppRelayStatus.SUCCEEDED && d.getLatencyMs() != null)
                .map(WhatsAppRelayDelivery::getLatencyMs)
                .sorted()
                .toList();
        if (latencies.isEmpty()) return null;
        int index = (int) Math.ceil(latencies.size() * 0.95) - 1;
        return latencies.get(Math.max(0, index));
    }

    private Map<UUID, String> configHealth(List<WhatsAppWebhookConfig> configs, List<WhatsAppRelayDelivery> deliveries, LocalDateTime now) {
        Map<UUID, List<WhatsAppRelayDelivery>> deliveriesByConfig = deliveries.stream()
                .collect(Collectors.groupingBy(d -> d.getConfig().getId()));

        Map<UUID, String> health = new LinkedHashMap<>();
        for (WhatsAppWebhookConfig config : configs) {
            if (!Boolean.TRUE.equals(config.getActive())) {
                health.put(config.getId(), "PAUSED");
                continue;
            }
            // A connector is optional (only needed to download inbound media), so its absence
            // isn't a problem -- but a linked connector that's been deactivated will silently
            // fail every media download, and nothing else here would ever surface that.
            SmsConnector connector = config.getConnector();
            if (connector != null && !Boolean.TRUE.equals(connector.getActive())) {
                health.put(config.getId(), "DISCONNECTED");
                continue;
            }
            List<WhatsAppRelayDelivery> configDeliveries = deliveriesByConfig.getOrDefault(config.getId(), List.of());
            boolean retrying = configDeliveries.stream().anyMatch(d ->
                    d.getStatus() == WhatsAppRelayStatus.PENDING || d.getStatus() == WhatsAppRelayStatus.PROCESSING
                            || (d.getStatus() == WhatsAppRelayStatus.FAILED && d.getRetries() > 0
                                    && d.getLastAttemptAt() != null && d.getLastAttemptAt().isAfter(now.minusHours(1))));
            health.put(config.getId(), retrying ? "RETRYING" : "LIVE");
        }
        return health;
    }

    private List<WhatsAppActivityItemDTO> activity(List<WhatsAppInboxMessage> messages, List<WhatsAppRelayDelivery> deliveries) {
        List<WhatsAppActivityItemDTO> items = new ArrayList<>();
        messages.stream().limit(50).forEach(m -> items.add(WhatsAppActivityItemDTO.builder()
                .type("messages.received")
                .summary("From " + maskPhone(m.getFromNumber()))
                .at(m.getReceivedAt())
                .build()));
        deliveries.stream()
                .filter(d -> d.getRetries() > 0 && d.getLastAttemptAt() != null)
                .forEach(d -> items.add(WhatsAppActivityItemDTO.builder()
                        .type(d.getStatus() == WhatsAppRelayStatus.FAILED ? "delivery.failed" : "delivery.retry")
                        .summary((d.getStatus() == WhatsAppRelayStatus.FAILED ? "Failed: " : "Retrying: ")
                                + (d.getLastError() != null ? d.getLastError() : "delivery error"))
                        .at(d.getLastAttemptAt())
                        .build()));
        return items.stream()
                .sorted(Comparator.comparing(WhatsAppActivityItemDTO::at).reversed())
                .limit(20)
                .toList();
    }

    private String maskPhone(String phoneNumber) {
        if (phoneNumber == null || phoneNumber.length() <= 4) return phoneNumber;
        return "•••• " + phoneNumber.substring(phoneNumber.length() - 4);
    }
}
