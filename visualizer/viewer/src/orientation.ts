// Which side of a box faces down. Kept free of three.js imports, so that it can be unit tested.

/**
 * The sides of a box as its size was given (dx, dy, dz): bottom and top are across z, front and rear across y, left and
 * right across x.
 */
export const SIDES : Array<string> = ["BOTTOM", "TOP", "FRONT", "REAR", "LEFT", "RIGHT"];

const DESCRIPTIONS : { [side : string] : string } = {
    BOTTOM: "upright",
    TOP: "upside down",
    FRONT: "on its front",
    REAR: "on its rear",
    LEFT: "on its left side",
    RIGHT: "on its right side",
};

const UP_AXES : { [side : string] : string } = {
    BOTTOM: "z",
    TOP: "z",
    FRONT: "y",
    REAR: "y",
    LEFT: "x",
    RIGHT: "x",
};

/**
 * The side to put down, of those which may face down (the box's sidesDown): the bottom if it is one of them, so that a
 * box stays upright when it can, then the first in the order of SIDES. Undefined when the file does not tell.
 */
export function getSideDown(sidesDown : Array<string> | undefined) : string | undefined {
    if(!sidesDown) {
        return undefined;
    }
    return SIDES.find(side => sidesDown.includes(side));
}

/** Whether the box stands as its size was given, with its bottom down. Undefined when the file does not tell. */
export function isUpright(sidesDown : Array<string> | undefined) : boolean | undefined {
    const side = getSideDown(sidesDown);
    return side === undefined ? undefined : side === "BOTTOM";
}

/** How the box is placed, for example "on its left side". Undefined when the file does not tell. */
export function describeSideDown(sidesDown : Array<string> | undefined) : string | undefined {
    const side = getSideDown(sidesDown);
    return side === undefined ? undefined : DESCRIPTIONS[side];
}

/** The axis of the box, as its size was given, which points up as it is placed: x, y or z. Undefined when the file does not tell. */
export function getUpAxis(sidesDown : Array<string> | undefined) : string | undefined {
    const side = getSideDown(sidesDown);
    return side === undefined ? undefined : UP_AXES[side];
}
