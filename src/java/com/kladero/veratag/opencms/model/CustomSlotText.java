package com.kladero.veratag.opencms.model;

import java.util.Objects;

public record CustomSlotText(String custom) implements SlotValue {
    public CustomSlotText {
        Objects.requireNonNull(custom);
    }
}
