package com.kladero.veratag.opencms.model;

public record TemplateSlotRef(String templateRef) implements SlotValue {
    public TemplateSlotRef {
        templateRef = Values.required(templateRef.trim(), "templateRef");
    }
}
