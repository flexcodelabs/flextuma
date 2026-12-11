package com.flexcodelabs.flextuma.modules.whatsapp.controllers;

import com.flexcodelabs.flextuma.core.controllers.BaseController;
import com.flexcodelabs.flextuma.core.entities.whatsapp.WhatsAppForwardingTarget;
import com.flexcodelabs.flextuma.modules.whatsapp.services.WhatsAppForwardingTargetService;
import com.flexcodelabs.flextuma.modules.whatsapp.dtos.ForwardingExclusionRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/" + WhatsAppForwardingTarget.PLURAL)
public class WhatsAppForwardingTargetController
        extends BaseController<WhatsAppForwardingTarget, WhatsAppForwardingTargetService> {

    public WhatsAppForwardingTargetController(WhatsAppForwardingTargetService service) {
        super(service);
    }

    @PostMapping("/{id}/exclusions")
    public ResponseEntity<WhatsAppForwardingTarget> setExcluded(@PathVariable UUID id,
            @Valid @RequestBody ForwardingExclusionRequest request) {
        return ResponseEntity.ok(service.setExcluded(id, request.configId(), request.excluded()));
    }
}
