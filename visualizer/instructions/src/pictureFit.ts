// Where a figure goes in a picture which has text in a corner: as large as fits beside the text. Kept free of three.js
// imports, so that it can be unit tested.

export interface Rectangle {
    left : number;
    top : number;
    right : number;
    bottom : number;
}

/** Where to draw a figure: a point p of it goes to (x, y) + scale * (p - (fromX, fromY)). */
export interface PictureFit {
    scale : number;
    /** The middle of the figure in the picture. */
    x : number;
    y : number;
    /** The middle of the figure as it was given. */
    fromX : number;
    fromY : number;
}

type Point = [number, number];

/** The convex hull of points, counter-clockwise (y up), without the points on its sides. */
export function convexHull(points : Array<Point>) : Array<Point> {
    const sorted = points.slice().sort((a, b) => a[0] - b[0] || a[1] - b[1]);
    if(sorted.length < 3) {
        return sorted;
    }
    const cross = (o : Point, a : Point, b : Point) => (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0]);
    const lower : Array<Point> = [];
    for(const p of sorted) {
        while(lower.length >= 2 && cross(lower[lower.length - 2], lower[lower.length - 1], p) <= 0) {
            lower.pop();
        }
        lower.push(p);
    }
    const upper : Array<Point> = [];
    for(var i = sorted.length - 1; i >= 0; i--) {
        const p = sorted[i];
        while(upper.length >= 2 && cross(upper[upper.length - 2], upper[upper.length - 1], p) <= 0) {
            upper.pop();
        }
        upper.push(p);
    }
    lower.pop();
    upper.pop();
    return lower.concat(upper);
}

/** Whether a convex polygon and a rectangle have area in common. */
export function intersects(polygon : Array<Point>, rectangle : Rectangle) : boolean {
    var minX = Infinity, maxX = -Infinity, minY = Infinity, maxY = -Infinity;
    for(const p of polygon) {
        minX = Math.min(minX, p[0]);
        maxX = Math.max(maxX, p[0]);
        minY = Math.min(minY, p[1]);
        maxY = Math.max(maxY, p[1]);
    }
    if(maxX <= rectangle.left || minX >= rectangle.right || maxY <= rectangle.top || minY >= rectangle.bottom) {
        return false;
    }
    // apart along the normal of a side of the polygon?
    const corners : Array<Point> = [[rectangle.left, rectangle.top], [rectangle.right, rectangle.top], [rectangle.right, rectangle.bottom], [rectangle.left, rectangle.bottom]];
    for(var i = 0; i < polygon.length; i++) {
        const a = polygon[i];
        const b = polygon[(i + 1) % polygon.length];
        const nx = b[1] - a[1];
        const ny = a[0] - b[0];
        var polygonMin = Infinity, polygonMax = -Infinity, rectangleMin = Infinity, rectangleMax = -Infinity;
        for(const p of polygon) {
            const d = p[0] * nx + p[1] * ny;
            polygonMin = Math.min(polygonMin, d);
            polygonMax = Math.max(polygonMax, d);
        }
        for(const p of corners) {
            const d = p[0] * nx + p[1] * ny;
            rectangleMin = Math.min(rectangleMin, d);
            rectangleMax = Math.max(rectangleMax, d);
        }
        if(polygonMax <= rectangleMin || rectangleMax <= polygonMin) {
            return false;
        }
    }
    return true;
}

/**
 * Fit a figure, given by points of its outline, in a picture of a width and a height: as large as it can be within a
 * margin of the edges without covering a rectangle of the picture (its text), wherever in the picture that is.
 *
 * @param margin the part of the smaller of the width and the height to keep free along the edges
 */
export function fitPicture(points : Array<Point>, width : number, height : number, avoid : Rectangle | undefined, margin = 0.04) : PictureFit | undefined {
    const hull = convexHull(points);
    var minX = Infinity, maxX = -Infinity, minY = Infinity, maxY = -Infinity;
    for(const p of hull) {
        minX = Math.min(minX, p[0]);
        maxX = Math.max(maxX, p[0]);
        minY = Math.min(minY, p[1]);
        maxY = Math.max(maxY, p[1]);
    }
    const halfWidth = (maxX - minX) / 2;
    const halfHeight = (maxY - minY) / 2;
    if(!(halfWidth > 0 && halfHeight > 0 && width > 0 && height > 0)) {
        return undefined;
    }
    const fromX = (minX + maxX) / 2;
    const fromY = (minY + maxY) / 2;
    const edge = margin * Math.min(width, height);
    const covers = (scale : number, x : number, y : number) => avoid !== undefined
        && intersects(hull.map(p => [x + scale * (p[0] - fromX), y + scale * (p[1] - fromY)] as Point), avoid);

    var best : PictureFit | undefined = undefined;
    var bestDistance = Infinity;
    const steps = 12;
    for(var i = 1; i < steps; i++) {
        for(var j = 1; j < steps; j++) {
            const x = width * i / steps;
            const y = height * j / steps;
            var scale = Math.min((x - edge) / halfWidth, (width - edge - x) / halfWidth, (y - edge) / halfHeight, (height - edge - y) / halfHeight);
            if(scale <= 0) {
                continue;
            }
            if(covers(scale, x, y)) {
                // the largest which does not: a larger figure about the same middle covers what a smaller one does
                var low = 0;
                var high = scale;
                for(var k = 0; k < 16; k++) {
                    const middle = (low + high) / 2;
                    if(covers(middle, x, y)) {
                        high = middle;
                    } else {
                        low = middle;
                    }
                }
                scale = low;
            }
            // of the same size, the one nearest the middle of the picture
            const distance = Math.abs(x - width / 2) + Math.abs(y - height / 2);
            if(!best || scale > best.scale * 1.001 || (scale > best.scale * 0.999 && distance < bestDistance)) {
                best = { scale, x, y, fromX, fromY };
                bestDistance = distance;
            }
        }
    }
    return best;
}
