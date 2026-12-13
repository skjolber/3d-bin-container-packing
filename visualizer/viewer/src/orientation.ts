// Which side of a box is up: the file tells the sides which may face down, a person is told the side which is up. Kept free of three.js imports, so that it can be unit tested.

/**
 * The sides of a box as its size was given (dx, dy, dz): bottom and top are across z, front and rear across y, left and
 * right across x.
 */
export const SIDES : Array<string> = ["BOTTOM", "TOP", "FRONT", "REAR", "LEFT", "RIGHT"];

const OPPOSITES : { [side : string] : string } = {
    BOTTOM: "TOP",
    TOP: "BOTTOM",
    FRONT: "REAR",
    REAR: "FRONT",
    LEFT: "RIGHT",
    RIGHT: "LEFT",
};

// by the side which is up, as that is the side which a person sees
const DESCRIPTIONS : { [side : string] : string } = {
    TOP: "top up",
    BOTTOM: "bottom up (upside down)",
    FRONT: "front up",
    REAR: "rear up",
    LEFT: "left side up",
    RIGHT: "right side up",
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

/**
 * The side which is up, which is what a person looks for: the opposite of the side to put down (see getSideDown), so the
 * top when the box can stay upright. Undefined when the file does not tell.
 */
export function getSideUp(sidesDown : Array<string> | undefined) : string | undefined {
    const side = getSideDown(sidesDown);
    return side === undefined ? undefined : OPPOSITES[side];
}

/** How the box is placed, by the side which is up, for example "left side up". Undefined when the file does not tell. */
export function describeSideUp(sidesDown : Array<string> | undefined) : string | undefined {
    const side = getSideUp(sidesDown);
    return side === undefined ? undefined : DESCRIPTIONS[side];
}

/** The axis of the box, as its size was given, which points up as it is placed: x, y or z. Undefined when the file does not tell. */
export function getUpAxis(sidesDown : Array<string> | undefined) : string | undefined {
    const side = getSideDown(sidesDown);
    return side === undefined ? undefined : UP_AXES[side];
}
