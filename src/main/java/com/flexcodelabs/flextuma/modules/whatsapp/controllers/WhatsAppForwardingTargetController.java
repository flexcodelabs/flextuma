package com.flexcodelabs.flextuma.modules.whatsapp.controllers;

import com.flexcodelabs.flextuma.core.controllers.BaseController;
import com.flexcodelabs.flextuma.core.entities.whatsapp.WhatsAppForwardingTarget;
import com.flexcodelabs.flextuma.modules.whatsapp.services.WhatsAppForwardingTargetService;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/" + WhatsAppForwardingTarget.PLURAL)
public class WhatsAppForwardingTargetController
        extends BaseController<WhatsAppForwardingTarget, WhatsAppForwardingTargetService> {

    public WhatsAppForwardingTargetController(WhatsAppForwardingTargetService service) {
        super(service);
    }
}
