package com.flexcodelabs.flextuma.core.entities.whatsapp;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.flexcodelabs.flextuma.core.entities.base.Owner;
import com.flexcodelabs.flextuma.core.helpers.MaskingUtil;
import com.flexcodelabs.flextuma.core.security.EncryptedStringConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * An extra receiving system that WhatsApp events are relayed to, on top of a number's own
 * {@link WhatsAppWebhookConfig#getCallbackUrl()}. Exactly one of {@link #config} or {@link #metaApp}
 * is set: a config-level target receives only that phone number's events (per-number routing on a
 * shared Meta callback URL), an app-level target receives the events of every number linked to the
 * app. Every target gets its own relay delivery with independent retries.
 */
@Entity
@Table(name = "whatsapp_forwarding_target")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class WhatsAppForwardingTarget extends Owner {
    public static final String PLURAL = "whatsappForwardingTargets";
    public static final String NAME_PLURAL = "WhatsApp Forwarding Targets";
    public static final String NAME_SINGULAR = "WhatsApp Forwarding Target";

    /** Optional human label, e.g. "CRM" or "Analytics". */
    @Column(name = "label")
    private String label;

    @NotBlank
    @Column(name = "url", nullable = false, columnDefinition = "TEXT")
    private String url;

    /** Signs forwarded bodies as X-Flextuma-Signature-256 for this receiver only. */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @Column(name = "signing_secret")
    @Convert(converter = EncryptedStringConverter.class)
    private String signingSecret;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "config")
    @JsonIgnoreProperties({ "createdBy", "updatedBy", "connector", "metaApp" })
    private WhatsAppWebhookConfig config;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "meta_app")
    @JsonIgnoreProperties({ "createdBy", "updatedBy" })
    private WhatsAppMetaApp metaApp;

    @JsonProperty("signingSecret") public String getMaskedSigningSecret() { return MaskingUtil.mask(signingSecret); }
}
