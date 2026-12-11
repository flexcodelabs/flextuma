package com.flexcodelabs.flextuma.modules.whatsapp.dtos;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/** Switches an app-wide forwarding target off ({@code excluded = true}) or on for one number. */
public record ForwardingExclusionRequest(@NotNull UUID configId, boolean excluded) {
}
