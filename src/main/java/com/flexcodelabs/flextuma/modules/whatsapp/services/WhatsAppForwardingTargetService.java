package com.flexcodelabs.flextuma.modules.whatsapp.services;

import com.flexcodelabs.flextuma.core.entities.auth.User;
import com.flexcodelabs.flextuma.core.entities.whatsapp.WhatsAppForwardingTarget;
import com.flexcodelabs.flextuma.core.entities.whatsapp.WhatsAppMetaApp;
import com.flexcodelabs.flextuma.core.entities.whatsapp.WhatsAppWebhookConfig;
import com.flexcodelabs.flextuma.core.helpers.CurrentUserResolver;
import com.flexcodelabs.flextuma.core.helpers.HttpsUrlValidator;
import com.flexcodelabs.flextuma.core.repositories.WhatsAppForwardingTargetRepository;
import com.flexcodelabs.flextuma.core.repositories.WhatsAppMetaAppRepository;
import com.flexcodelabs.flextuma.core.repositories.WhatsAppRelayDeliveryRepository;
import com.flexcodelabs.flextuma.core.repositories.WhatsAppWebhookConfigRepository;
import com.flexcodelabs.flextuma.core.services.BaseService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.UUID;

/**
 * Extra receiving systems for WhatsApp events, attached either to one number (config) or to a
 * shared Meta app. Tenant-scoped by BaseService; the parent must belong to the current user and
 * cannot be changed after creation.
 */
@Service
@RequiredArgsConstructor
public class WhatsAppForwardingTargetService extends BaseService<WhatsAppForwardingTarget> {
    private static final String ALL = "ALL";
    private static final String MASK = "****";

    private final WhatsAppForwardingTargetRepository repository;
    private final WhatsAppWebhookConfigRepository configRepository;
    private final WhatsAppMetaAppRepository metaAppRepository;
    private final WhatsAppRelayDeliveryRepository relayDeliveryRepository;
    private final CurrentUserResolver currentUserResolver;

    @Override protected JpaRepository<WhatsAppForwardingTarget, UUID> getRepository() { return repository; }
    @Override protected JpaSpecificationExecutor<WhatsAppForwardingTarget> getRepositoryAsExecutor() { return repository; }
    @Override protected String getReadPermission() { return ALL; }
    @Override protected String getAddPermission() { return ALL; }
    @Override protected String getUpdatePermission() { return ALL; }
    @Override protected String getDeletePermission() { return ALL; }
    @Override public String getEntityPlural() { return WhatsAppForwardingTarget.NAME_PLURAL; }
    @Override protected String getEntitySingular() { return WhatsAppForwardingTarget.NAME_SINGULAR; }
    @Override public String getPropertyName() { return WhatsAppForwardingTarget.PLURAL; }
    @Override protected String getTableName() { return "whatsapp_forwarding_target"; }

    @Override
    protected void onPreSave(WhatsAppForwardingTarget entity) {
        HttpsUrlValidator.requireHttpsIfPresent(entity.getUrl(), "url");
        boolean hasConfig = hasId(entity.getConfig());
        boolean hasApp = entity.getMetaApp() != null && entity.getMetaApp().getId() != null;
        if (hasConfig == hasApp) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Set exactly one of config or metaApp");
        }
        if (hasConfig) {
            entity.setConfig(ownedConfig(entity.getConfig().getId()));
        } else {
            entity.setMetaApp(ownedMetaApp(entity.getMetaApp().getId()));
        }
    }

    /** The parent is fixed at creation; submitting back the masked secret keeps the stored one. */
    @Override
    protected WhatsAppForwardingTarget onPreUpdate(WhatsAppForwardingTarget entity, WhatsAppForwardingTarget old) {
        HttpsUrlValidator.requireHttpsIfPresent(entity.getUrl(), "url");
        entity.setConfig(old.getConfig());
        entity.setMetaApp(old.getMetaApp());
        // Exclusions change only through setExcluded; a plain update (e.g. pause) must keep them.
        entity.setExcludedConfigIds(old.getExcludedConfigIds());
        if (entity.getSigningSecret() != null && entity.getSigningSecret().contains(MASK)) {
            entity.setSigningSecret(old.getSigningSecret());
        }
        return super.onPreUpdate(entity, old);
    }

    /** Deliveries still queued for a removed destination are cancelled; past ones keep their URL. */
    @Override
    @Transactional
    public Map<String, String> delete(UUID id) {
        checkPermission(getDeletePermission());
        WhatsAppForwardingTarget target = findAccessibleById(id);
        relayDeliveryRepository.cancelPendingForTarget(target.getId());
        relayDeliveryRepository.detachTarget(target.getId());
        repository.deleteExclusionsByTargetId(target.getId());
        return super.delete(id);
    }

    /** Switches an app-level target off (excluded = true) or back on for one of the app's numbers;
     * the rest of the app's numbers keep relaying to it. */
    @Transactional
    public WhatsAppForwardingTarget setExcluded(UUID targetId, UUID configId, boolean excluded) {
        checkPermission(getUpdatePermission());
        WhatsAppForwardingTarget target = findAccessibleById(targetId);
        if (target.getMetaApp() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Only app-wide destinations can be switched off for a single number");
        }
        WhatsAppWebhookConfig config = ownedConfig(configId);
        if (config.getMetaApp() == null || !config.getMetaApp().getId().equals(target.getMetaApp().getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This number is not in the destination's Meta app");
        }
        if (excluded) {
            target.getExcludedConfigIds().add(configId);
        } else {
            target.getExcludedConfigIds().remove(configId);
        }
        WhatsAppForwardingTarget saved = repository.save(target);
        initializeAssociationsForResponse(saved);
        return saved;
    }

    private WhatsAppWebhookConfig ownedConfig(UUID id) {
        WhatsAppWebhookConfig config = configRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "WhatsApp number not found"));
        requireOwned(config.getCreatedBy(), "You can only forward your own WhatsApp numbers");
        return config;
    }

    private WhatsAppMetaApp ownedMetaApp(UUID id) {
        WhatsAppMetaApp app = metaAppRepository.findByIdAndActiveTrue(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Meta app not found or inactive"));
        requireOwned(app.getCreatedBy(), "You can only forward your own Meta app");
        return app;
    }

    private void requireOwned(User owner, String message) {
        User currentUser = currentUserResolver.getCurrentUser()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not authenticated"));
        if (owner == null || !owner.getId().equals(currentUser.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, message);
        }
    }

    private static boolean hasId(WhatsAppWebhookConfig config) {
        return config != null && config.getId() != null;
    }
}
