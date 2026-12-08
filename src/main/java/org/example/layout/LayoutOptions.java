package org.example.layout;

import org.example.constants.Anchor;

/**
 * Настройки раскладки.
 *
 * @param variant номер варианта: 0 — лучшая по оценке раскладка, больше — другая (хуже по оценке)
 * @param anchor  точка холста, к которой притягиваются блоки
 */
public record LayoutOptions(int variant, Anchor anchor) {
    public LayoutOptions {
        variant = Math.max(0, variant);
        anchor = anchor == null ? Anchor.MIDDLE : anchor;
    }

    public static LayoutOptions defaults() {
        return new LayoutOptions(0, Anchor.MIDDLE);
    }
}
