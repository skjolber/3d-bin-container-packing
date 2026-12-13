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

// "face", not "side": "right side up" also means upright
const NAMES : { [side : string] : string } = {
    TOP: "top",
    BOTTOM: "bottom",
    FRONT: "front",
    REAR: "rear",
    LEFT: "left",
    RIGHT: "right",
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

/**
 * The sides which may be up, the opposites of those which may face down, with the side of getSideUp first and then in
 * the order of their opposites in SIDES. Empty when the file does not tell.
 */
export function getSidesUp(sidesDown : Array<string> | undefined) : Array<string> {
    if(!sidesDown) {
        return [];
    }
    return SIDES.filter(side => sidesDown.includes(side)).map(side => OPPOSITES[side]);
}

/**
 * The faces which may be up, for an instruction to a person: "top face up" when the file has one, and all of them when
 * it has several ("top or bottom face up", "top, front or right face up"), as the result holds them all and none was
 * chosen. The bottom alone is "bottom face up (upside down)". Undefined when the file does not tell.
 */
export function describeFacesUp(sidesDown : Array<string> | undefined) : string | undefined {
    const names = getSidesUp(sidesDown).map(side => NAMES[side]);
    if(names.length === 0) {
        return undefined;
    }
    if(names.length === 1) {
        return names[0] + " face up" + (names[0] === "bottom" ? " (upside down)" : "");
    }
    return names.slice(0, -1).join(", ") + " or " + names[names.length - 1] + " face up";
}

/** The axis of the box, as its size was given, which points up as it is placed: x, y or z. Undefined when the file does not tell. */
export function getUpAxis(sidesDown : Array<string> | undefined) : string | undefined {
    const side = getSideDown(sidesDown);
    return side === undefined ? undefined : UP_AXES[side];
}
