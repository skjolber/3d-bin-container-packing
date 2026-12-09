import React, { useEffect, useRef } from 'react';
import { isSameBoxItem } from './utils';
import { getSupportedFraction } from './colorModes';

const MAX_DIM = 640;
const CANVAS_PADDING = 24;

/**
 * Compute canvas pixel dimensions that preserve the container's X-Y aspect ratio
 * while fitting within MAX_DIM.
 *
 * Container Y dimension → canvas width axis
 * Container X dimension → canvas height axis
 */
function canvasDimensions(container) {
    const totalY = (container.loadDy > 0 ? container.loadDy : container.dy) || 1;
    const totalX = (container.loadDx > 0 ? container.loadDx : container.dx) || 1;
    const aspect = totalY / totalX; // width-to-height
    const W = aspect >= 1 ? MAX_DIM : Math.round(MAX_DIM * aspect);
    const H = aspect >= 1 ? Math.round(MAX_DIM / aspect) : MAX_DIM;
    return { W, H, totalX, totalY };
}

/**
 * Return all placements from allBoxPlacements whose top face (placement.z + stackable.dz)
 * is flush with the hovered box's bottom face (hoveredZ) and whose X-Y footprint
 * overlaps with the hovered box's footprint.
 */
function findSupportingBoxes(hoveredSource, allBoxPlacements) {
    const hoveredZ = hoveredSource.z;
    const hoveredX = hoveredSource.x;
    const hoveredY = hoveredSource.y;
    const hoveredDx = hoveredSource.stackable.dx;
    const hoveredDy = hoveredSource.stackable.dy;
    const results = [];
    for (const bp of allBoxPlacements) {
        if (bp.isHovered) continue;
        const { placement, stackable } = bp;
        // Top face must touch the hovered box's bottom
        if (Math.abs(placement.z + stackable.dz - hoveredZ) > 0.5) continue;
        // X-axis footprint overlap
        if (placement.x + stackable.dx <= hoveredX || placement.x >= hoveredX + hoveredDx) continue;
        // Y-axis footprint overlap
        if (placement.y + stackable.dy <= hoveredY || placement.y >= hoveredY + hoveredDy) continue;
        results.push(bp);
    }
    return results;
}

/**
 * Return boxes whose bottom face rests directly on the hovered box. These are
 * the boxes contributing the first level of load to it.
 */
function findLoadedBoxes(hoveredSource, allBoxPlacements) {
    const hoveredTopZ = hoveredSource.z + hoveredSource.stackable.dz;
    const hoveredX = hoveredSource.x;
    const hoveredY = hoveredSource.y;
    const hoveredDx = hoveredSource.stackable.dx;
    const hoveredDy = hoveredSource.stackable.dy;
    const results = [];
    for (const bp of allBoxPlacements) {
        if (bp.isHovered) continue;
        const { placement, stackable } = bp;
        if (Math.abs(placement.z - hoveredTopZ) > 0.5) continue;
        if (placement.x + stackable.dx <= hoveredX || placement.x >= hoveredX + hoveredDx) continue;
        if (placement.y + stackable.dy <= hoveredY || placement.y >= hoveredY + hoveredDy) continue;
        results.push(bp);
    }
    return results;
}

/**
 * Draw a 2D top-down (looking down the algorithm Z / height axis) view onto a
 * canvas element.
 *
 * Canvas X-axis  = algorithm Y axis  (container width)
 * Canvas Y-axis  = algorithm X axis  (container depth)
 *
 * Only the hovered box and the boxes directly supporting it (one level down,
 * touching in the XY plane) are drawn. All other boxes are omitted.
 *
 * Each entry in allBoxPlacements has { placement, stackable, color, isHovered }.
 * color is the sRGB hex string matching the 3D view.
 */
/**
 * Compute a font size (px) so that the rendered label text fills roughly
 * `targetFraction` of the given pixel width, while also staying within
 * 50% of the pixel height.  Clamps between minSize and maxSize.
 */
function fitFontSize(ctx, label, pixelWidth, pixelHeight, targetFraction, minSize, maxSize) {
    ctx.font = `bold ${maxSize}px monospace`;
    const measured = ctx.measureText(label).width;
    if (measured <= 0) return minSize;
    const sizeByWidth = Math.floor(maxSize * (pixelWidth * targetFraction) / measured);
    // Cap at 50 % of the available height (font size ≈ cap height)
    const sizeByHeight = Math.floor(pixelHeight * 0.5);
    const size = Math.min(sizeByWidth, sizeByHeight);
    return Math.max(minSize, Math.min(maxSize, size));
}

/**
 * Given a box rectangle and an overlapping rectangle (both in canvas px coords),
 * return the largest axis-aligned sub-rectangle of the box that lies fully
 * outside the overlap.  Returns the full box rect when there is no overlap.
 */
function visibleSubRect(box, overlap) {
    const bx2 = box.cx + box.w;
    const by2 = box.cy + box.h;
    const ix1 = Math.max(box.cx, overlap.cx);
    const iy1 = Math.max(box.cy, overlap.cy);
    const ix2 = Math.min(bx2, overlap.cx + overlap.w);
    const iy2 = Math.min(by2, overlap.cy + overlap.h);

    if (ix2 <= ix1 || iy2 <= iy1) {
        // No real overlap – use the whole box
        return { cx: box.cx, cy: box.cy, w: box.w, h: box.h };
    }

    // Up to four axis-aligned strips remain visible; pick the largest by area.
    const candidates = [
        { cx: box.cx, cy: box.cy,  w: box.w,      h: iy1 - box.cy }, // top
        { cx: box.cx, cy: iy2,     w: box.w,      h: by2 - iy2    }, // bottom
        { cx: box.cx, cy: box.cy,  w: ix1 - box.cx, h: box.h      }, // left
        { cx: ix2,    cy: box.cy,  w: bx2 - ix2,    h: box.h      }, // right
    ].filter(s => s.w > 0 && s.h > 0);

    if (candidates.length === 0) {
        // Fully covered – fall back to the whole box (its label goes beside the hovered box's, see placeLabel)
        return { cx: box.cx, cy: box.cy, w: box.w, h: box.h };
    }

    return candidates.reduce((best, s) => (s.w * s.h > best.w * best.h ? s : best));
}

/**
 * Draw a label at the given font size, centred in the given rectangle (canvas px), with a dark outline so that it is
 * legible against any fill colour; vertical: reading upwards.
 */
function drawLabel(ctx, label, fontSize, rect, vertical) {
    ctx.save();
    ctx.font = `bold ${fontSize}px monospace`;
    ctx.textAlign = 'center';
    ctx.textBaseline = 'middle';
    ctx.translate(rect.cx + rect.w / 2, rect.cy + rect.h / 2);
    if (vertical) ctx.rotate(-Math.PI / 2);
    // Dark outline for contrast against any background
    ctx.globalAlpha = 1;
    ctx.strokeStyle = 'rgba(0,0,0,0.85)';
    ctx.lineWidth = labelOutline(fontSize);
    ctx.lineJoin = 'round';
    ctx.strokeText(label, 0, 0);
    ctx.fillStyle = '#ffffff';
    ctx.fillText(label, 0, 0);
    ctx.restore();
}

// smaller labels are not legible: they are left out (the boxes are listed below the view)
const MIN_LABEL_FONT = 9;
// where in a region a label goes, as fractions of the room left around it: the centre first, then nearer a side
const LABEL_POSITIONS_Y = [0.5, 0, 1, 0.25, 0.75];
const LABEL_POSITIONS_X = [0.5, 0, 1];

// the next size to try: about 15 % smaller, but the minimum size is always tried
function smallerLabelFont(size) {
    const next = Math.min(size - 1, Math.floor(size * 0.85));
    return size > MIN_LABEL_FONT ? Math.max(MIN_LABEL_FONT, next) : next;
}

function labelOutline(fontSize) {
    return Math.max(2, fontSize * 0.18);
}

function intersects(a, b) {
    return a.cx < b.cx + b.w && b.cx < a.cx + a.w && a.cy < b.cy + b.h && b.cy < a.cy + a.h;
}

/**
 * Draw a label in the first of the regions (canvas px rectangles, in order of preference) where it fits without
 * overlapping the labels placed before it: as large as fits (up to half the region's width), at the centre of the
 * region if there is room, else nearer one of its sides, else smaller, and in a tall region which it does not fit
 * across, reading upwards. There may be no room at a legible size: then the label is not drawn.
 *
 * regions – { cx, cy, w, h, maxSize }: maxSize is the largest font size there
 * placed – the rectangles of the labels drawn so far; the new label's is added
 * Returns the font size of the label, or 0 when it was not drawn.
 */
function placeLabel(ctx, label, regions, placed) {
    for (const region of regions) {
        for (const vertical of [false, true]) {
            if (vertical && region.h <= region.w) continue;
            const along = vertical ? region.h : region.w;
            const across = vertical ? region.w : region.h;
            let size = fitFontSize(ctx, label, along, across, 0.5, MIN_LABEL_FONT, region.maxSize);
            for (; size >= MIN_LABEL_FONT; size = smallerLabelFont(size)) {
                ctx.font = `bold ${size}px monospace`;
                // the outline and a small gap around the text
                const pad = labelOutline(size) / 2 + 1;
                const length = ctx.measureText(label).width + 2 * pad;
                const height = size * 1.1 + 2 * pad;
                const w = vertical ? height : length;
                const h = vertical ? length : height;
                if (w > region.w || h > region.h) continue;
                for (const fy of LABEL_POSITIONS_Y) {
                    for (const fx of LABEL_POSITIONS_X) {
                        const rect = { cx: region.cx + fx * (region.w - w), cy: region.cy + fy * (region.h - h), w, h };
                        if (placed.some(p => intersects(p, rect))) continue;
                        placed.push(rect);
                        drawLabel(ctx, label, size, rect, vertical);
                        return size;
                    }
                }
            }
        }
    }
    return 0;
}

function drawTopDown(canvas, container, allBoxPlacements, hoveredSource) {
    const ctx = canvas.getContext('2d');
    const W = canvas.width;
    const H = canvas.height;
    ctx.clearRect(0, 0, W, H);

    // Background
    ctx.fillStyle = '#1a2632';
    ctx.fillRect(0, 0, W, H);

    const pad = CANVAS_PADDING;
    const drawW = W - 2 * pad;
    const drawH = H - 2 * pad;

    // Container dimensions (same logic as canvasDimensions, but read from canvas size)
    const totalY = (container.loadDy > 0 ? container.loadDy : container.dy) || 1;
    const totalX = (container.loadDx > 0 ? container.loadDx : container.dx) || 1;

    // algorithm Y → canvas X,  algorithm X → canvas Y
    const scaleX = drawW / totalY;
    const scaleY = drawH / totalX;

    const toCanvas = (algX, algY) => ({
        cx: pad + algY * scaleX,
        cy: pad + algX * scaleY,
    });

    // Container outline
    ctx.strokeStyle = '#42a5f5';
    ctx.lineWidth = 1;
    ctx.strokeRect(pad, pad, totalY * scaleX, totalX * scaleY);

    const supporting = hoveredSource ? findSupportingBoxes(hoveredSource, allBoxPlacements) : [];
    const supportingSet = new Set(supporting);

    // Collect box geometry for the two-pass render (fills → labels)
    const boxes = [];

    for (const bp of supportingSet) {
        const { placement, stackable } = bp;
        const { cx, cy } = toCanvas(placement.x, placement.y);
        const w = Math.max(1, stackable.dy * scaleX);
        const h = Math.max(1, stackable.dx * scaleY);
        boxes.push({ cx, cy, w, h, color: bp.color, lineWidth: 2, label: stackable.name || stackable.id || null, alpha: 0.85, isHovered: false });
    }

    let hoveredRect = null;
    if (hoveredSource) {
        const { cx, cy } = toCanvas(hoveredSource.x, hoveredSource.y);
        const w = Math.max(1, hoveredSource.stackable.dy * scaleX);
        const h = Math.max(1, hoveredSource.stackable.dx * scaleY);
        const hoverBp = allBoxPlacements.find(bp => bp.isHovered);
        const hoverColor = hoverBp ? hoverBp.color : '#FFC864';
        hoveredRect = { cx, cy, w, h };
        boxes.push({ cx, cy, w, h, color: hoverColor, lineWidth: 2.5, label: hoveredSource.stackable.name || hoveredSource.stackable.id || null, alpha: 0.9, isHovered: true });
    }

    // Pass 1 – fills and borders
    for (const b of boxes) {
        ctx.globalAlpha = b.alpha;
        ctx.fillStyle = b.color;
        ctx.fillRect(b.cx, b.cy, b.w, b.h);
        ctx.globalAlpha = 1;
        ctx.strokeStyle = '#ffffff';
        ctx.lineWidth = b.lineWidth;
        ctx.strokeRect(b.cx, b.cy, b.w, b.h);
    }

    // Pass 2 – labels drawn last so they are never obscured by another box's fill, and placed so that they do not
    // overlap: first the hovered box's, then the supporting boxes', in the part of the box which the hovered box does
    // not cover, else in the whole box beside the labels already there and no larger than the hovered box's label, so
    // that the hovered box's stands out.
    const placed = [];
    const hovered = boxes.find(b => b.isHovered && b.label);
    const hoveredSize = hovered ? placeLabel(ctx, hovered.label, [{ cx: hovered.cx, cy: hovered.cy, w: hovered.w, h: hovered.h, maxSize: 128 }], placed) : 0;
    const supportingLabels = [];
    for (const b of boxes) {
        if (b.isHovered || !b.label) continue;
        const rect = { cx: b.cx, cy: b.cy, w: b.w, h: b.h };
        const visible = hoveredRect ? visibleSubRect(rect, hoveredRect) : rect;
        const regions = [visible, rect].map(r => ({ ...r, maxSize: hoveredRect && intersects(r, hoveredRect) && hoveredSize > 0 ? hoveredSize : 128 }));
        supportingLabels.push({ label: b.label, regions, area: visible.w * visible.h });
    }
    // the largest first
    supportingLabels.sort((a, b) => b.area - a.area);
    for (const l of supportingLabels) {
        placeLabel(ctx, l.label, l.regions, placed);
    }

    // Axis labels
    ctx.globalAlpha = 1;
    ctx.fillStyle = '#888888';
    ctx.font = '14px monospace';
    ctx.fillText('Y →', W - pad - 22, pad - 6);
    ctx.save();
    ctx.translate(pad - 6, H - pad);
    ctx.rotate(-Math.PI / 2);
    ctx.fillText('X →', 0, 0);
    ctx.restore();
}

/**
 * Floating popup fixed to the lower-right corner showing which boxes directly
 * support the currently hovered box (i.e. boxes whose top face touches the
 * hovered box's bottom face and whose footprint overlaps).
 *
 * The canvas aspect ratio matches the container's X-Y footprint.
 *
 * Props:
 *   hoveredData  – { source: StackPlacement, container: Container,
 *                    allBoxPlacements: [{placement, stackable, color, isHovered}],
 *                    loadInfos: LoadInfo[],
 *                    currentStep: number }
 */
function SupportingPlacementsView({ hoveredData }) {
    const canvasRef = useRef(null);

    useEffect(() => {
        if (!canvasRef.current || !hoveredData) return;
        const { source, container, allBoxPlacements } = hoveredData;
        if (!source || !container) return;

        drawTopDown(canvasRef.current, container, allBoxPlacements, source);
    }, [hoveredData]);

    if (!hoveredData) return null;

    const { source, container, allBoxPlacements, loadInfos } = hoveredData;
    if (!source || !container) return null;

    const { W: canvasW, H: canvasH } = canvasDimensions(container);

    // Find hovered box index and load info
    const hoveredIdx = allBoxPlacements.findIndex(bp => bp.isHovered);
    const hoveredBp = hoveredIdx >= 0 ? allBoxPlacements[hoveredIdx] : null;
    const hoveredLoadInfo = loadInfos && hoveredIdx >= 0 ? loadInfos[hoveredIdx] : null;
    const hoveredStackable = source.stackable;

    // Find supporting boxes (parallel to allBoxPlacements)
    const supporting = findSupportingBoxes(source, allBoxPlacements);
    const loadedBoxes = findLoadedBoxes(source, allBoxPlacements);

    const rowStyle = { display: 'flex', justifyContent: 'space-between', gap: '12px', fontSize: '12px', padding: '1px 0' };
    const labelStyle = { color: '#aaa' };
    const valueStyle = { color: '#fff', fontWeight: 'bold' };
    const sectionHeadStyle = { color: '#42a5f5', fontWeight: 'bold', marginTop: '6px', fontSize: '12px' };
    const dividerStyle = { borderTop: '1px solid #2a3a4a', margin: '4px 0' };

    function fmt(v) { return v != null ? (Number.isInteger(v) ? v : v.toFixed(1)) : '–'; }

    return (
        <div
            style={{
                position: 'fixed',
                bottom: '16px',
                right: '16px',
                width: canvasW + 8,
                background: 'rgba(18, 26, 36, 0.97)',
                border: '1px solid #42a5f5',
                borderRadius: '6px',
                padding: '4px',
                zIndex: 1000,
                pointerEvents: 'none',
                boxShadow: '0 4px 24px rgba(0,0,0,0.75)',
            }}
        >
            {/* 2D canvas — aspect ratio matches container */}
            <canvas
                ref={canvasRef}
                width={canvasW}
                height={canvasH}
                style={{ display: 'block' }}
            />

            {/* Load info text section */}
            <div style={{ padding: '4px 6px', color: '#ccc', fontFamily: 'monospace' }}>
                <div style={sectionHeadStyle}>
                    {hoveredStackable.id || hoveredStackable.name || 'Box'}
                </div>
                {hoveredStackable.name && hoveredStackable.id && (
                    <div style={{ ...rowStyle }}>
                        <span style={labelStyle}>Name</span>
                        <span style={valueStyle}>{hoveredStackable.name}</span>
                    </div>
                )}
                <div style={rowStyle}>
                    <span style={labelStyle}>Dimensions (dx×dy×dz)</span>
                    <span style={valueStyle}>{hoveredStackable.dx}×{hoveredStackable.dy}×{hoveredStackable.dz}</span>
                </div>
                {hoveredStackable.weight > 0 && (
                    <div style={rowStyle}>
                        <span style={labelStyle}>Weight</span>
                        <span style={valueStyle}>{fmt(hoveredStackable.weight)}</span>
                    </div>
                )}
                {hoveredStackable.maxLoadWeight != null && (
                    <div style={rowStyle}>
                        <span style={labelStyle}>Max load weight</span>
                        <span style={valueStyle}>{fmt(hoveredStackable.maxLoadWeight)}</span>
                    </div>
                )}
                {hoveredStackable.maxLoadPressure != null && (
                    <div style={rowStyle}>
                        <span style={labelStyle}>Max pressure</span>
                        <span style={valueStyle}>{fmt(hoveredStackable.maxLoadPressure)}</span>
                    </div>
                )}
                {hoveredStackable.maxLoadBoxCount != null && (
                    <div style={rowStyle}>
                        <span style={labelStyle}>Max stack count</span>
                        <span style={valueStyle}>{fmt(hoveredStackable.maxLoadBoxCount)}</span>
                    </div>
                )}
                {hoveredStackable.maxLoadIdenticalOnly === true && (
                    <div style={rowStyle}>
                        <span style={labelStyle}>Identical only</span>
                        <span style={valueStyle}>yes</span>
                    </div>
                )}
                {hoveredStackable.containerPriority != null && (
                    <div style={rowStyle}>
                        <span style={labelStyle}>Container priority</span>
                        <span style={valueStyle}>{hoveredStackable.containerPriority}</span>
                    </div>
                )}
                {hoveredStackable.extractionOrder != null && (
                    <div style={rowStyle}>
                        <span style={labelStyle}>Extraction order</span>
                        <span style={valueStyle}>{hoveredStackable.extractionOrder}</span>
                    </div>
                )}
                {hoveredLoadInfo && (
                    <>
                        <div style={dividerStyle} />
                        <div style={{ ...sectionHeadStyle, color: '#81c784' }}>Actual load (step {hoveredData.currentStep})</div>
                        <div style={rowStyle}>
                            <span style={labelStyle}>Load weight</span>
                            <span style={valueStyle}>{fmt(source.loadWeight ?? hoveredLoadInfo.loadWeight)}</span>
                        </div>
                        <div style={rowStyle}>
                            <span style={labelStyle}>Load pressure</span>
                            <span style={valueStyle}>{fmt(source.loadWeight != null ? source.loadWeight / (hoveredStackable.dx * hoveredStackable.dy) : hoveredLoadInfo.loadPressure)}</span>
                        </div>
                        <div style={rowStyle}>
                            <span style={labelStyle}>Supported</span>
                            <span style={valueStyle}>{Math.round(getSupportedFraction(source) * 100)} %</span>
                        </div>
                        <div style={rowStyle}>
                            <span style={labelStyle}>Direct boxes on top</span>
                            <span style={valueStyle}>{hoveredLoadInfo.directCount}</span>
                        </div>
                        <div style={rowStyle}>
                            <span style={labelStyle}>Stack depth above</span>
                            <span style={valueStyle}>{hoveredLoadInfo.stackDepth}</span>
                        </div>
                        <div style={rowStyle}>
                            <span style={labelStyle}>Load boxes</span>
                            <span style={valueStyle}>{hoveredLoadInfo.loadBoxCount}</span>
                        </div>
                        {hoveredLoadInfo.loadBoxCount > 0 && (
                            <div style={rowStyle}>
                                <span style={labelStyle}>Identical load boxes</span>
                                <span style={{ ...valueStyle, color: hoveredLoadInfo.nonIdenticalLoadBoxCount === 0 ? '#81c784' : '#ef5350' }}>
                                    {hoveredLoadInfo.identicalLoadBoxCount} / {hoveredLoadInfo.loadBoxCount}
                                </span>
                            </div>
                        )}
                    </>
                )}
                {loadedBoxes.length > 0 && (
                    <>
                        <div style={dividerStyle} />
                        <div style={{ ...sectionHeadStyle, color: '#81c784' }}>Direct load boxes ({loadedBoxes.length})</div>
                        {loadedBoxes.map((bp, i) => {
                            const s = bp.stackable;
                            const identical = hoveredBp ? isSameBoxItem(hoveredBp, bp) : false;
                            return (
                                <div key={i} style={{ ...rowStyle, marginBottom: '2px' }}>
                                    <span style={{ color: bp.color, fontWeight: 'bold' }}>
                                        {s.id || s.name || `Box ${i}`}
                                    </span>
                                    <span style={{ ...valueStyle, color: identical ? '#81c784' : '#ef5350' }}>
                                        {identical ? 'identical' : 'different'}
                                    </span>
                                </div>
                            );
                        })}
                    </>
                )}
                {supporting.length > 0 && (
                    <>
                        <div style={dividerStyle} />
                        <div style={sectionHeadStyle}>Supporters ({supporting.length})</div>
                        {supporting.map((bp, i) => {
                            const idx = allBoxPlacements.indexOf(bp);
                            const li = loadInfos && idx >= 0 ? loadInfos[idx] : null;
                            const s = bp.stackable;
                            return (
                                <div key={i} style={{ marginBottom: '3px' }}>
                                    <div style={{ color: bp.color, fontWeight: 'bold', fontSize: '12px' }}>
                                        {s.id || s.name || `Box ${i}`}
                                        {s.name && s.id ? ` – ${s.name}` : ''}
                                    </div>
                                    {s.weight > 0 && (
                                        <div style={rowStyle}>
                                            <span style={labelStyle}>Weight</span>
                                            <span style={valueStyle}>{fmt(s.weight)}</span>
                                        </div>
                                    )}
                                    {li && (
                                        <div style={rowStyle}>
                                            <span style={labelStyle}>Load weight / depth</span>
                                            <span style={valueStyle}>{fmt(li.loadWeight)} / {li.stackDepth}</span>
                                        </div>
                                    )}
                                </div>
                            );
                        })}
                    </>
                )}
            </div>
        </div>
    );
}

export default SupportingPlacementsView;
