package com.flexcodelabs.flextuma.core.entities.whatsapp;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.flexcodelabs.flextuma.core.entities.base.Owner;
import com.flexcodelabs.flextuma.core.enums.WhatsAppRelayStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "whatsapp_relay_delivery")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class WhatsAppRelayDelivery extends Owner {
    public static final String PLURAL = "whatsAppRelayDeliveries";
    public static final String NAME_PLURAL = "WhatsApp Relay Deliveries";
    public static final String NAME_SINGULAR = "WhatsApp Relay Delivery";
    public static final String READ = "READ_WHATSAPP_RELAY_DELIVERIES";
    public static final String ADD = "ADD_WHATSAPP_RELAY_DELIVERIES";
    public static final String DELETE = "DELETE_WHATSAPP_RELAY_DELIVERIES";
    public static final String UPDATE = "UPDATE_WHATSAPP_RELAY_DELIVERIES";

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "config", nullable = false)
    private WhatsAppWebhookConfig config;

    /** The extra destination this delivery goes to; null for the number's own callback URL
     * (or once the destination has been removed). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "target")
    @JsonIgnoreProperties({ "createdBy", "updatedBy", "config", "metaApp" })
    private WhatsAppForwardingTarget target;

    /** Endpoint captured when the delivery was queued; null on rows queued before fan-out existed,
     * which fall back to the config's current callback URL. */
    @Column(name = "url", columnDefinition = "TEXT")
    private String url;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String payload;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private WhatsAppRelayStatus status = WhatsAppRelayStatus.PENDING;

    @Column(nullable = false)
    private int retries = 0;

    /** When the next automatic retry is due; null when none is scheduled. */
    @Column(name = "next_retry_at")
    private LocalDateTime nextRetryAt;

    @Column(name = "last_attempt_at")
    private LocalDateTime lastAttemptAt;

    @Column(name = "latency_ms")
    private Long latencyMs;

    @Column(name = "last_error", columnDefinition = "TEXT")
    private String lastError;
}
