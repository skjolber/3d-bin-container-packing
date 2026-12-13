// Packing instructions: the steps of a result, how difficult each is for a person, and how they go on panels and pages.
// Kept free of three.js imports, so that it can be unit tested.

import { Box, Container, Packaging, StackPlacement } from "./model";
import { describeFacesUp, getSidesUp } from "./orientation";

/** How much help a person needs with a step. */
export enum Difficulty {
    /** The box goes where a person would put it: seeing the result is enough. */
    EASY = 0,
    /** A line of text is enough, for example which face to place up. */
    NOTE = 1,
    /** The step needs a picture of its own. */
    PICTURE = 2,
}

export enum ReasonCode {
    /** Another face up than the box of this product before it in the container, or the first of them and not upright. */
    FACE_UP = "face up",
    /** The same face up as the box of this product before it in the container, and turned otherwise (a quarter turn). */
    TURNED = "turned",
    /** The first box in the container of a product which is about the size of another product. */
    LOOK_ALIKE = "look alike",
    /** Part of the bottom rests on nothing. */
    PARTLY_SUPPORTED = "partly supported",
    /** No wall or box to push it against in a direction: the distance must be measured. */
    MEASURE = "measure",
    /** A box which is already there is above it. */
    UNDER = "under",
}

/** Why a step is not easy. */
export interface Reason {
    code : ReasonCode;
    difficulty : Difficulty;
    /** For the person who packs, about the box of the step: read after its step and product (see getNotes). */
    text : string;
    /** MEASURE: the direction without a wall or box, x or y. */
    axis? : string;
    /** MEASURE: the distance from the wall at 0 in that direction. */
    distance? : number;
}

/** The boxes of one box item: the same product. */
export interface Product {
    /** Number in the order in which the products are first placed, from 0. */
    index : number;
    /** A short code to tell the product by: A, B, .. Z, AA, AB, .. */
    code : string;
    id? : string;
    name? : string;
    /** Address of a picture of the product, of the first of its boxes which has one. */
    image? : string;
    /** Who makes or sells the product, of the first of its boxes which tells. */
    vendor? : string;
    /** The size, the longest side first (the same for every rotation). */
    size : Array<number>;
    /** Boxes of the product in the result. */
    count : number;
}

/** One box to place. */
export interface InstructionStep {
    /** Index of the container in the result. */
    containerIndex : number;
    /** Number of the step within its container, from 1. */
    number : number;
    placement : StackPlacement;
    product : Product;
    /** Which box of its product this is, in the result, from 1. */
    productNumber : number;
    /** Which box of its product this is, in its container, from 1. */
    productNumberInContainer : number;
    /** Why the step is not easy; empty if it is. */
    reasons : Array<Reason>;
    /** The most of the reasons. */
    difficulty : Difficulty;
}

export interface ContainerInstructions {
    containerIndex : number;
    container : Container;
    steps : Array<InstructionStep>;
}

export interface Instructions {
    /** In the order in which they are first placed. */
    products : Array<Product>;
    containers : Array<ContainerInstructions>;
    /**
     * False when the placements are not known to be in an order in which the boxes can be loaded: the steps may then
     * not be possible in this order.
     */
    loadable : boolean;
}

/** Two products are about the same size when each of their sides, longest first, differs by at most this part. */
export const LOOK_ALIKE_TOLERANCE = 0.1;

/** A short code for the product with an index (from 0): A to Z, then AA, AB and so on. */
export function getProductCode(index : number) : string {
    var code = "";
    var i = index;
    do {
        code = String.fromCharCode(65 + (i % 26)) + code;
        i = Math.floor(i / 26) - 1;
    } while(i >= 0);
    return code;
}

function getSize(placement : StackPlacement) : Array<number> {
    const s = placement.stackable;
    return [s.dx, s.dy, s.dz].sort((a, b) => b - a);
}

/** What tells the product of a box: its box item, or for a file without one its id, name and size. */
function getProductKey(placement : StackPlacement) : string {
    const box = placement.stackable as Box;
    if(box.boxItemKey != null) {
        return "#" + box.boxItemKey;
    }
    return JSON.stringify([box.id ?? null, box.name ?? null, getSize(placement)]);
}

/** Whether two products are about the same size (see LOOK_ALIKE_TOLERANCE), so that a person could take one for the other. */
export function isLookAlike(first : Product, second : Product) : boolean {
    for(var i = 0; i < 3; i++) {
        const a = first.size[i];
        const b = second.size[i];
        if(Math.abs(a - b) > LOOK_ALIKE_TOLERANCE * Math.max(a, b)) {
            return false;
        }
    }
    return true;
}

interface Cuboid {
    x : number;
    y : number;
    z : number;
    dx : number;
    dy : number;
    dz : number;
}

function toCuboid(placement : StackPlacement) : Cuboid {
    const s = placement.stackable;
    return { x: placement.x, y: placement.y, z: placement.z, dx: s.dx, dy: s.dy, dz: s.dz };
}

function overlaps(aStart : number, aSize : number, bStart : number, bSize : number) : boolean {
    return aStart < bStart + bSize && bStart < aStart + aSize;
}

/** Whether the other is above the box, over some of its top. */
function isAbove(other : Cuboid, box : Cuboid) : boolean {
    return other.z >= box.z + box.dz && overlaps(box.x, box.dx, other.x, other.dx) && overlaps(box.y, box.dy, other.y, other.dy);
}

/**
 * What holds the box in place across x and y: walls of the container, the boxes and obstacles which are there beside
 * it, and the edges of those it rests on.
 * With nothing at either end in a direction the box can be anywhere along it. (Something at both ends, in both
 * directions, is not a difficulty: the box fits in one place only, and in a dense load that is most boxes.)
 */
function getContacts(box : Cuboid, container : Container, there : Array<Cuboid>) {
    var x0 = box.x === 0;
    var x1 = box.x + box.dx === container.loadDx;
    var y0 = box.y === 0;
    var y1 = box.y + box.dy === container.loadDy;
    for(const other of there) {
        if(overlaps(box.y, box.dy, other.y, other.dy) && overlaps(box.z, box.dz, other.z, other.dz)) {
            x0 = x0 || box.x === other.x + other.dx;
            x1 = x1 || box.x + box.dx === other.x;
        }
        if(overlaps(box.x, box.dx, other.x, other.dx) && overlaps(box.z, box.dz, other.z, other.dz)) {
            y0 = y0 || box.y === other.y + other.dy;
            y1 = y1 || box.y + box.dy === other.y;
        }
        // on a box, with an edge even with an edge of it: as good as a wall to push against
        if(box.z === other.z + other.dz && overlaps(box.x, box.dx, other.x, other.dx) && overlaps(box.y, box.dy, other.y, other.dy)) {
            x0 = x0 || box.x === other.x;
            x1 = x1 || box.x + box.dx === other.x + other.dx;
            y0 = y0 || box.y === other.y;
            y1 = y1 || box.y + box.dy === other.y + other.dy;
        }
    }
    return { x0, x1, y0, y1 };
}

/** The product for a person: its code in the instructions, and what it is known by outside of them. */
export function getProductLabel(product : Product) : string {
    const known = product.name ?? product.id;
    return known ? product.code + " (" + known + ")" : product.code;
}

/**
 * Why placing a box is not easy, given the boxes and obstacles which are there.
 *
 * @param previous the box of the same product before it in the container, if any
 * @param lookAlikes the products of about the same size, if this is the first box of its product in the container, else none
 */
export function getReasons(placement : StackPlacement, product : Product, container : Container, there : Array<StackPlacement>,
        previous : StackPlacement | undefined, lookAlikes : Array<Product>) : Array<Reason> {
    const reasons : Array<Reason> = [];
    const box = toCuboid(placement);
    const cuboids : Array<Cuboid> = there.map(toCuboid);
    for(const obstacle of container.obstacles) {
        cuboids.push(obstacle);
    }

    // which face is up: told when a face which could be up for the box before it (for the first box: the top, as the
    // product stands) cannot be up for this one, so also when several faces could be up and fewer can now: the person
    // may have chosen one which no longer does. With the same faces, a box can still be turned a quarter about the
    // vertical: told against the box before, as the file does not tell the size of the product as given
    const sidesDown = (placement.stackable as Box).sidesDown;
    const sidesUp = getSidesUp(sidesDown);
    var sidesUpBefore = previous ? getSidesUp((previous.stackable as Box).sidesDown) : [];
    if(sidesUpBefore.length === 0) {
        sidesUpBefore = ["TOP"];
    }
    const before = previous ? toCuboid(previous) : undefined;
    if(sidesUp.length > 0 && sidesUpBefore.some(side => !sidesUp.includes(side))) {
        reasons.push({ code: ReasonCode.FACE_UP, difficulty: Difficulty.NOTE, text: describeFacesUp(sidesDown)! });
    } else if(before && (before.dx !== box.dx || before.dy !== box.dy || before.dz !== box.dz)) {
        const quarter = before.dz === box.dz;
        reasons.push({ code: ReasonCode.TURNED, difficulty: Difficulty.NOTE,
            text: (quarter ? "a quarter turn from" : "turned another way than") + " the " + product.code + " before it" });
    }

    if(lookAlikes.length > 0) {
        reasons.push({ code: ReasonCode.LOOK_ALIKE, difficulty: Difficulty.NOTE,
            text: "about the size of " + lookAlikes.map(getProductLabel).join(", ") + ": do not take one for the other" });
    }

    if(box.z > 0) {
        const area = box.dx * box.dy;
        if(placement.supportedArea < area) {
            reasons.push({ code: ReasonCode.PARTLY_SUPPORTED, difficulty: Difficulty.NOTE,
                text: "rests on " + Math.floor(100 * placement.supportedArea / area) + " % of its bottom" });
        }
    }

    const contacts = getContacts(box, container, cuboids);
    if(!contacts.x0 && !contacts.x1) {
        reasons.push({ code: ReasonCode.MEASURE, difficulty: Difficulty.PICTURE, axis: "x", distance: box.x,
            text: "not against a wall or box along x: " + box.x + " from the wall" });
    }
    if(!contacts.y0 && !contacts.y1) {
        reasons.push({ code: ReasonCode.MEASURE, difficulty: Difficulty.PICTURE, axis: "y", distance: box.y,
            text: "not against a wall or box along y: " + box.y + " from the wall" });
    }

    if(cuboids.some(other => isAbove(other, box))) {
        reasons.push({ code: ReasonCode.UNDER, difficulty: Difficulty.PICTURE, text: "goes under a box which is already there" });
    }
    return reasons;
}

/** The steps of a result, one per box in the order of the placements, with its product and how difficult it is. */
export function getInstructions(packaging : Packaging) : Instructions {
    const products : Array<Product> = [];
    const byKey = new Map<string, Product>();
    // the first box of each product, to know all products before the look-alikes are told
    for(const container of packaging.containers) {
        for(const placement of container.stack.placements) {
            const key = getProductKey(placement);
            const box = placement.stackable as Box;
            var product = byKey.get(key);
            if(!product) {
                product = { index: products.length, code: getProductCode(products.length), id: box.id || undefined, name: box.name || undefined, size: getSize(placement), count: 0 };
                byKey.set(key, product);
                products.push(product);
            }
            product.image = product.image ?? box.image;
            product.vendor = product.vendor ?? box.vendor;
            product.count++;
        }
    }

    const placed = new Map<Product, number>();
    const containers : Array<ContainerInstructions> = [];
    for(var containerIndex = 0; containerIndex < packaging.containers.length; containerIndex++) {
        const container = packaging.containers[containerIndex];
        const placements = container.stack.placements;
        const steps : Array<InstructionStep> = [];
        // a container is packed on its own: what was told for another does not count
        const placedInContainer = new Map<Product, number>();
        const previous = new Map<Product, StackPlacement>();
        for(var i = 0; i < placements.length; i++) {
            const placement = placements[i];
            const product = byKey.get(getProductKey(placement))!;
            const productNumber = (placed.get(product) ?? 0) + 1;
            placed.set(product, productNumber);
            const productNumberInContainer = (placedInContainer.get(product) ?? 0) + 1;
            placedInContainer.set(product, productNumberInContainer);

            const lookAlikes = productNumberInContainer === 1 ? products.filter(other => other !== product && isLookAlike(product, other)) : [];
            const reasons = getReasons(placement, product, container, placements.slice(0, i), previous.get(product), lookAlikes);
            previous.set(product, placement);

            var difficulty = Difficulty.EASY;
            for(const reason of reasons) {
                difficulty = Math.max(difficulty, reason.difficulty);
            }
            steps.push({ containerIndex, number: i + 1, placement, product, productNumber, productNumberInContainer, reasons, difficulty });
        }
        containers.push({ containerIndex, container, steps });
    }
    return { products, containers, loadable: packaging.insertionOrder !== false };
}

/** Which steps get a picture of their own. */
export enum Detail {
    /** Every step. */
    EVERY_STEP = "every step",
    /** The steps which need a picture; the others are shown together, with their notes. */
    NOTES_AND_PICTURES = "notes and pictures",
    /** As NOTES_AND_PICTURES, without the notes. */
    PICTURES_ONLY = "pictures only",
}

export const DETAILS : Array<Detail> = [Detail.EVERY_STEP, Detail.NOTES_AND_PICTURES, Detail.PICTURES_ONLY];

/** What to tell of a step, a line for each of its reasons: its number, its product and the reason. */
export function getNotes(step : InstructionStep) : Array<string> {
    return step.reasons.map(reason => "Step " + step.number + ", " + step.product.code + ": " + reason.text);
}

/** One picture: a step of its own, or steps which are shown together, as they are after the last of them. */
export interface InstructionBlock {
    containerIndex : number;
    /** In their order; one for a step of its own. */
    steps : Array<InstructionStep>;
    /** Whether this is a step which needs its own picture (or every step does). */
    single : boolean;
    /** The products of the steps and how many of each, in the order in which they are placed. */
    counts : Array<{ product : Product, count : number }>;
    /** What to tell with the picture, a line each. */
    notes : Array<string>;
}

export interface BlockOptions {
    /** The most steps which are shown together; 12 by default. */
    maxSteps? : number;
    /** The most products which are shown together; 3 by default. */
    maxProducts? : number;
}

function newBlock(steps : Array<InstructionStep>, single : boolean, detail : Detail) : InstructionBlock {
    const counts : Array<{ product : Product, count : number }> = [];
    const notes : Array<string> = [];
    for(const step of steps) {
        var entry = counts.find(c => c.product === step.product);
        if(!entry) {
            entry = { product: step.product, count: 0 };
            counts.push(entry);
        }
        entry.count++;
        if(single || detail !== Detail.PICTURES_ONLY) {
            notes.push(...getNotes(step));
        }
    }
    return { containerIndex: steps[0].containerIndex, steps, single, counts, notes };
}

/** Whether the box of the step rests on the box of the other, over some area. */
function restsOn(step : InstructionStep, other : InstructionStep) : boolean {
    const box = toCuboid(step.placement);
    const below = toCuboid(other.placement);
    return box.z === below.z + below.dz && overlaps(box.x, box.dx, below.x, below.dx) && overlaps(box.y, box.dy, below.y, below.dy);
}

/**
 * The pictures of a container's steps: the steps which need one get their own, and the steps between them are shown
 * together, up to a number of steps and of products per picture. A box which rests on a box of another product starts
 * a new picture, as it covers what the picture before it must show; a stack of one product is shown together.
 */
export function getBlocks(steps : Array<InstructionStep>, detail : Detail, options : BlockOptions = {}) : Array<InstructionBlock> {
    const maxSteps = Math.max(1, options.maxSteps ?? 12);
    const maxProducts = Math.max(1, options.maxProducts ?? 3);
    const blocks : Array<InstructionBlock> = [];
    var run : Array<InstructionStep> = [];
    var runProducts = new Set<Product>();
    const flush = () => {
        if(run.length > 0) {
            blocks.push(newBlock(run, false, detail));
            run = [];
            runProducts = new Set<Product>();
        }
    };
    for(const step of steps) {
        if(detail === Detail.EVERY_STEP || step.difficulty === Difficulty.PICTURE) {
            flush();
            blocks.push(newBlock([step], true, detail));
            continue;
        }
        if(run.length >= maxSteps || (!runProducts.has(step.product) && runProducts.size >= maxProducts)
                || run.some(other => other.product !== step.product && restsOn(step, other))) {
            flush();
        }
        run.push(step);
        runProducts.add(step.product);
    }
    flush();
    return blocks;
}

/** The items of each page, for a number of panels per page. */
export function getPages<T>(items : Array<T>, panels : number) : Array<Array<T>> {
    const size = Math.max(1, Math.floor(panels));
    const pages : Array<Array<T>> = [];
    for(var i = 0; i < items.length; i += size) {
        pages.push(items.slice(i, i + size));
    }
    return pages;
}

/** The shape which a panel should have, width by height, when there is a choice. */
export const PANEL_ASPECT = 4 / 3;

/**
 * Columns and rows for a number of panels on a page with an aspect (width by height): the grid whose panels are closest
 * to PANEL_ASPECT, and of those the one with the fewest empty panels.
 */
export function getGrid(panels : number, aspect : number) : { columns : number, rows : number } {
    const n = Math.max(1, Math.floor(panels));
    var best = { columns: 1, rows: n };
    var bestScore = Infinity;
    for(var columns = 1; columns <= n; columns++) {
        const rows = Math.ceil(n / columns);
        const panelAspect = aspect * rows / columns;
        // an empty panel counts as much as a panel twice as wide or high as wanted
        const score = Math.abs(Math.log(panelAspect / PANEL_ASPECT)) + Math.log(2) * (columns * rows - n);
        if(score < bestScore - 1e-9) {
            bestScore = score;
            best = { columns, rows };
        }
    }
    return best;
}
