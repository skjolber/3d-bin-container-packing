// Colour modes for the boxes. Kept free of three.js imports, so that it can be unit tested.

import { Box, StackPlacement } from "./model";

export enum ColorMode {
    /** A colour per box item (the default). */
    BOX_ITEM = "box item",
    /** A colour per box item group; grey without a group. */
    GROUP = "group",
    /** Red (unsupported) to green (fully supported, or on the floor). */
    SUPPORT = "support",
    /** Green (no load) to red (at or over the max load weight); grey without a max load weight. */
    LOAD = "load",
    /** A colour per extraction order (for example a delivery stop); grey without one. */
    EXTRACTION = "extraction",
    /** By container priority: red (1, the most urgent), yellow (2), green (3), and on to blue; grey without one. */
    PRIORITY = "priority",
}

export const COLOR_MODES : Array<ColorMode> = [ColorMode.BOX_ITEM, ColorMode.GROUP, ColorMode.SUPPORT, ColorMode.LOAD, ColorMode.EXTRACTION, ColorMode.PRIORITY];

/** The colour mode with a name, or undefined if there is none. */
export function findColorMode(name : string | undefined) : ColorMode | undefined {
    return COLOR_MODES.find(mode => mode === name);
}

export const NO_VALUE_COLOR = "#808080";

/** The part of the box's bottom which rests on supporters or the floor, from 0 to 1. */
export function getSupportedFraction(placement : StackPlacement) : number {
    if(placement.z === 0) {
        return 1;
    }
    const area = placement.stackable.dx * placement.stackable.dy;
    return area > 0 ? Math.min(1, placement.supportedArea / area) : 1;
}

/** The load weight relative to the max load weight, or undefined if the box has none. */
export function getLoadFraction(placement : StackPlacement) : number | undefined {
    const box = placement.stackable as Box;
    if(box.maxLoadWeight == null) {
        return undefined;
    }
    if(box.maxLoadWeight === 0) {
        return placement.loadWeight > 0 ? Infinity : 0;
    }
    return placement.loadWeight / box.maxLoadWeight;
}

/** A distinct colour per extraction order: hues a golden angle apart, starting at red. */
export function getExtractionColor(extractionOrder : number) : string {
    const hue = ((extractionOrder - 1) * 137.508) % 360;
    return `hsl(${Math.round((hue + 360) % 360)}, 75%, 50%)`;
}

/**
 * A colour for the group seen as number index (from 0): hues a golden angle apart, so that the first groups differ clearly.
 */
export function getGroupColor(index : number) : string {
    const hue = Math.round((index * 137.508) % 360);
    return `hsl(${hue}, 70%, 50%)`;
}

/**
 * By container priority, from red (1, the most urgent) via yellow (2) and green (3) to blue (5 or more). The JSON has no
 * priority for boxes with the default, 0: they are grey (see getColor).
 */
export function getPriorityColor(containerPriority : number) : string {
    const hue = Math.max(0, Math.min(240, (containerPriority - 1) * 60));
    return `hsl(${hue}, 75%, 50%)`;
}

/** From green (0) via yellow to red (1 or more), as a CSS colour. */
export function greenToRed(fraction : number) : string {
    const f = Math.max(0, Math.min(1, fraction));
    const hue = 120 * (1 - f);
    return `hsl(${Math.round(hue)}, 80%, 50%)`;
}

/**
 * @param groupColors colours by group id, filled on demand from newColor (see getGroupColor)
 * @return the CSS colour of the box in the mode, or undefined to keep its own (box item) colour
 */
export function getColor(mode : ColorMode, placement : StackPlacement, groupColors : Map<string, string>, newColor : () => string) : string | undefined {
    switch (mode) {
        case ColorMode.GROUP: {
            const groupId = (placement.stackable as Box).groupId;
            if(groupId == null) {
                return NO_VALUE_COLOR;
            }
            var color = groupColors.get(groupId);
            if(!color) {
                color = newColor();
                groupColors.set(groupId, color);
            }
            return color;
        }
        case ColorMode.SUPPORT:
            return greenToRed(1 - getSupportedFraction(placement));
        case ColorMode.LOAD: {
            const fraction = getLoadFraction(placement);
            return fraction === undefined ? NO_VALUE_COLOR : greenToRed(fraction);
        }
        case ColorMode.EXTRACTION: {
            const extractionOrder = (placement.stackable as Box).extractionOrder;
            return extractionOrder == null ? NO_VALUE_COLOR : getExtractionColor(extractionOrder);
        }
        case ColorMode.PRIORITY: {
            const containerPriority = (placement.stackable as Box).containerPriority;
            return containerPriority == null ? NO_VALUE_COLOR : getPriorityColor(containerPriority);
        }
        default:
            return undefined;
    }
}
