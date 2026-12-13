import React, { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { DETAILS, Detail, getBlocks, getGrid, getInstructions, getNotes, getPages, getProductLabel } from "./instructions";
import { InstructionsScene, getProductColor, isPictureAddress } from "./instructionsScene";
import { parsePackagings } from "./model";
import { getFileError, getFormatWarning, getOutcomeWarning, http } from "./file";

const CONTAINERS = process.env.PUBLIC_URL + "/assets/containers.json";
// the examples of the demo: beside the page, or where REACT_APP_SCENARIOS tells (the demo has them with its viewer)
const SCENARIOS = process.env.REACT_APP_SCENARIOS || process.env.PUBLIC_URL + "/scenarios/";

const PANELS = [1, 2, 4, 6, 8, 12];

// the buttons to the next and the previous page: large, and the one to go on filled
const navigation = { font: "inherit", fontSize: "17px", fontWeight: "bold", padding: "9px 22px", minWidth: "170px", border: "2px solid #1565c0", borderRadius: "6px", background: "#fff", color: "#1565c0", cursor: "pointer" };
const navigationNext = { ...navigation, background: "#1565c0", color: "#fff" };
const navigationOff = { ...navigation, border: "2px solid #ccc", background: "#f3f3f3", color: "#aaa", cursor: "default" };
// one per page, to go straight to it
const chip = { font: "inherit", minWidth: "34px", padding: "6px 8px", border: "1px solid #999", borderRadius: "17px", background: "#fff", cursor: "pointer" };
const chipCurrent = { ...chip, border: "1px solid #1565c0", background: "#1565c0", color: "#fff", fontWeight: "bold" };
/** With more pages than this there is a number, not a button per page. */
const MAX_CHIPS = 20;

const button = { font: "inherit", padding: "3px 8px", border: "1px solid #999", borderRadius: "3px", background: "#fff", cursor: "pointer" };
const isPicture = isPictureAddress;
const picture = size => ({ width: size, height: size, objectFit: "contain", border: "1px solid #ccc", background: "#fff", verticalAlign: "middle" });
const swatch = color => ({ display: "inline-block", width: "0.9em", height: "0.9em", background: color, border: "1px solid #333", marginRight: "4px", verticalAlign: "-0.1em" });

/** The steps of a page, as "steps 1–6". */
function getPageTitle(blocks) {
    if(blocks.length === 0) {
        return "";
    }
    const first = blocks[0].steps[0].number;
    const lastBlock = blocks[blocks.length - 1];
    const last = lastBlock.steps[lastBlock.steps.length - 1].number;
    return first === last ? "step " + first : "steps " + first + "–" + last;
}

function getTitle(block) {
    const first = block.steps[0].number;
    const last = block.steps[block.steps.length - 1].number;
    return first === last ? "Step " + first : "Steps " + first + "–" + last;
}

/**
 * Packing instructions: the steps of a container as pictures, a number of them on the page at a time. The steps which
 * are difficult for a person get a picture of their own; the others are shown together (see instructions.ts).
 *
 * Address: &scenario=id for a scenario of the demo (scenarios/id.json) instead of
 * assets/containers.json, &panels=n for the pictures per page, and &step=n for a step of the first container alone.
 */
function InstructionsView() {
    const params = useMemo(() => new URLSearchParams(window.location.search), []);
    const [packagings, setPackagings] = useState([]);
    const [message, setMessage] = useState(null);
    const [formatWarning, setFormatWarning] = useState(undefined);
    const [fileName, setFileName] = useState(null);
    const [resultIndex, setResultIndex] = useState(0);
    const [containerIndex, setContainerIndex] = useState(0);
    const [panels, setPanels] = useState(() => {
        const n = Number(params.get("panels"));
        return PANELS.includes(n) ? n : 4;
    });
    const [detail, setDetail] = useState(Detail.NOTES_AND_PICTURES);
    const [page, setPage] = useState(0);
    const [aspect, setAspect] = useState(16 / 9);
    // the step (its number) which is shown alone, with the boxes around its box moved away; null for the pages
    const [focus, setFocus] = useState(null);
    // &step=n in the address: start at that step of the first container, alone
    const startStep = useRef(Number(params.get("step")) || null);

    const main = useRef(null);
    const canvas = useRef(null);
    const scene = useRef(null);
    const views = useRef([]);
    const texts = useRef([]);
    const fileInput = useRef(null);
    // the number of the last file asked for: an answer for an earlier one, which comes late, is dropped
    const loads = useRef(0);

    const show = (json, name) => {
        const error = getFileError(json);
        if(error) {
            setMessage((name ? name + ": " : "") + error);
            return false;
        }
        setMessage(null);
        setFormatWarning(getFormatWarning(json));
        setPackagings(parsePackagings(json));
        setResultIndex(0);
        setContainerIndex(0);
        setPage(0);
        setFocus(null);
        return true;
    };

    // the file: a scenario of the demo, or the file which the viewer follows (read once)
    useEffect(() => {
        const scenario = params.get("scenario");
        const address = scenario && /^[\w-]+$/.test(scenario) ? SCENARIOS + scenario + ".json" : CONTAINERS;
        const load = ++loads.current;
        http(address).then(json => {
            if(load === loads.current && show(json, null)) {
                setFileName(null);
            }
        }).catch(error => {
            if(load === loads.current) {
                setMessage("Cannot read " + address + ": " + error.message);
            }
        });
    }, [params]);

    const instructions = useMemo(() => packagings[resultIndex] ? getInstructions(packagings[resultIndex]) : null, [packagings, resultIndex]);
    const container = instructions ? instructions.containers[containerIndex] : undefined;
    const blocks = useMemo(() => container ? getBlocks(container.steps, detail) : [], [container, detail]);
    const pages = useMemo(() => getPages(blocks, panels), [blocks, panels]);
    const pageIndex = Math.min(page, Math.max(0, pages.length - 1));
    const focusStep = container && focus != null ? container.steps.find(step => step.number === focus) : undefined;
    // one step alone: as a picture of its own, which fills the page
    const pageBlocks = focusStep
        ? [{ containerIndex: focusStep.containerIndex, steps: [focusStep], single: true, counts: [{ product: focusStep.product, count: 1 }], notes: getNotes(focusStep) }]
        : pages[pageIndex] ?? [];
    const grid = focusStep ? { columns: 1, rows: 1 } : getGrid(panels, aspect);

    // the scene
    useEffect(() => {
        scene.current = new InstructionsScene(canvas.current);
        const observer = new ResizeObserver(() => {
            const element = main.current;
            if(element && element.clientHeight > 0) {
                setAspect(element.clientWidth / element.clientHeight);
            }
            scene.current.requestRender();
        });
        observer.observe(main.current);
        return () => {
            observer.disconnect();
            scene.current.dispose();
            scene.current = null;
        };
    }, []);

    useEffect(() => {
        scene.current.setContainer(container);
        scene.current.resetView();
        setFocus(container ? startStep.current : null);
        if(container) {
            startStep.current = null;
        }
    }, [container]);

    // a double click on a box shows its step alone; on the box of that step, or beside the boxes, the pages again
    useEffect(() => {
        const element = canvas.current;
        const onDoubleClick = event => {
            const number = scene.current.pick(event.clientX, event.clientY);
            setFocus(current => number === undefined || number === current ? null : number);
            scene.current.requestRender();
        };
        element.addEventListener("dblclick", onDoubleClick);
        return () => element.removeEventListener("dblclick", onDoubleClick);
    }, []);

    // after every layout: which part of the canvas is which picture
    useEffect(() => {
        const shown = [];
        pageBlocks.forEach((block, i) => {
            const element = views.current[i];
            if(element) {
                shown.push({ element, text: texts.current[i], firstStep: block.steps[0].number, lastStep: block.steps[block.steps.length - 1].number, explode: focusStep != null });
            }
        });
        scene.current.setPanels(shown);
    });

    const pageCount = pages.length;
    const stepCount = container ? container.steps.length : 0;
    const focusIndex = focusStep ? container.steps.indexOf(focusStep) : -1;
    // forwards and backwards: a page, or with one step alone, a step
    const position = focusStep ? focusIndex : pageIndex;
    const positions = focusStep ? stepCount : pageCount;
    const go = useCallback(to => {
        const index = Math.max(0, Math.min(positions - 1, to));
        if(focusStep) {
            setFocus(container.steps[index].number);
        } else {
            setPage(index);
        }
    }, [positions, focusStep, container]);

    // the pages follow the step which is shown alone: leaving it shows the page of that step
    useEffect(() => {
        if(focus == null) {
            return;
        }
        const index = pages.findIndex(blocks => blocks.some(block => block.steps.some(step => step.number === focus)));
        if(index >= 0) {
            setPage(index);
        }
    }, [focus, pages]);

    // A and D, as for the steps of the viewer, the arrows, page up and down, space, home and end
    useEffect(() => {
        const onKey = event => {
            const target = event.target;
            if(target && (target.tagName === "SELECT" || target.tagName === "INPUT")) {
                return;
            }
            // on a button (the one last clicked), space and enter are a click on it
            if(target && target.tagName === "BUTTON" && (event.key === " " || event.key === "Enter")) {
                return;
            }
            if(event.ctrlKey || event.metaKey || event.altKey) {
                return;
            }
            if(event.key === "Escape") {
                setFocus(null);
            } else if(event.key === "a" || event.key === "A" || event.key === "ArrowLeft" || event.key === "PageUp") {
                go(position - 1);
            } else if(event.key === "d" || event.key === "D" || event.key === "ArrowRight" || event.key === "PageDown" || event.key === " ") {
                go(position + 1);
            } else if(event.key === "Home") {
                go(0);
            } else if(event.key === "End") {
                go(positions - 1);
            } else {
                return;
            }
            event.preventDefault();
        };
        document.addEventListener("keydown", onKey);
        return () => document.removeEventListener("keydown", onKey);
    }, [go, position, positions]);

    const openFile = event => {
        const file = event.target.files && event.target.files[0];
        event.target.value = "";
        if(!file) {
            return;
        }
        const load = ++loads.current;
        file.text().then(text => {
            if(load === loads.current) {
                // the name with its file: not for a file which is refused, as the one before it is still shown
                if(show(JSON.parse(text), file.name)) {
                    setFileName(file.name);
                }
            }
        }).catch(error => {
            if(load === loads.current) {
                setMessage(file.name + ": " + error.message);
            }
        });
    };

    // go to the page where a product is placed: the next such page after this one, and round to the first again
    const showProduct = product => {
        const placedOn = [];
        pages.forEach((blocksOfPage, index) => {
            if(blocksOfPage.some(block => block.counts.some(count => count.product === product))) {
                placedOn.push(index);
            }
        });
        if(placedOn.length > 0) {
            const next = placedOn.find(index => index > pageIndex);
            setPage(next ?? placedOn[0]);
            setFocus(null);
        }
    };

    const containerCount = instructions ? instructions.containers.length : 0;
    const packaging = packagings[resultIndex];
    // a packing which timed out or failed: told above the pictures, and so before "No boxes to place."
    const outcome = packaging ? getOutcomeWarning(packaging) : undefined;
    // the products of this page, to mark them in the list
    const onPage = new Set();
    pageBlocks.forEach(block => block.counts.forEach(count => onPage.add(count.product)));
    const inContainer = new Map();
    if(container) {
        container.steps.forEach(step => inContainer.set(step.product, (inContainer.get(step.product) ?? 0) + 1));
    }

    return (
        <div style={{ position: "fixed", inset: 0, display: "flex", flexDirection: "column", background: "#fff", color: "#111", fontFamily: "sans-serif", fontSize: "14px", textAlign: "left" }}>
            <div style={{ display: "flex", flexWrap: "wrap", gap: "8px", alignItems: "center", padding: "6px 10px", borderBottom: "1px solid #ccc" }}>
                <b>Packing instructions</b>
                {packagings.length > 1 && (
                    <select aria-label="Result" value={resultIndex} style={button} onChange={event => { setResultIndex(Number(event.target.value)); setContainerIndex(0); setPage(0); event.target.blur(); }}>
                        {packagings.map((p, i) => <option key={i} value={i}>{p.name || "result " + (i + 1)}</option>)}
                    </select>
                )}
                {containerCount > 1 && (
                    <span>
                        <button style={button} title="Previous container" onClick={() => { setContainerIndex(Math.max(0, containerIndex - 1)); setPage(0); }}>◀</button>
                        {" "}container {containerIndex + 1} / {containerCount}{" "}
                        <button style={button} title="Next container" onClick={() => { setContainerIndex(Math.min(containerCount - 1, containerIndex + 1)); setPage(0); }}>▶</button>
                    </span>
                )}
                <label>pictures per page{" "}
                    <select value={panels} style={button} onChange={event => { setPanels(Number(event.target.value)); setPage(0); event.target.blur(); }}>
                        {PANELS.map(n => <option key={n} value={n}>{n}</option>)}
                    </select>
                </label>
                <label>show{" "}
                    <select value={detail} style={button} onChange={event => { setDetail(event.target.value); setPage(0); event.target.blur(); }}>
                        {DETAILS.map(d => <option key={d} value={d}>{d}</option>)}
                    </select>
                </label>
                <button style={button} title="The view from where it starts" onClick={() => scene.current.resetView()}>reset view</button>
                <button style={button} title="Open a containers.json written by DefaultPackagingResultVisualizerFactory" onClick={() => fileInput.current.click()}>Open file…</button>
                <input ref={fileInput} type="file" accept=".json,application/json" style={{ display: "none" }} onChange={openFile} />
                {fileName && <span>{fileName}</span>}
            </div>
            {message && <div style={{ padding: "4px 10px", color: "#c62828" }}>{message}</div>}
            {formatWarning && <div style={{ padding: "4px 10px", color: "#b26a00" }}>{formatWarning}</div>}
            {instructions && !instructions.loadable && (
                <div style={{ padding: "4px 10px", color: "#b26a00" }}>The boxes of this result are not known to be in an order in which they can be loaded: a step may not be possible after the steps before it.</div>
            )}
            {outcome && <div style={{ padding: "4px 10px", color: "#c62828" }}>{outcome}</div>}
            {packaging && packaging.valid === false && <div style={{ padding: "4px 10px", color: "#c62828" }}>This result is not valid (the viewer shows why).</div>}
            <div style={{ flex: 1, display: "flex", minHeight: 0 }}>
                <div style={{ width: "230px", flexShrink: 0, overflowY: "auto", borderRight: "1px solid #ccc", padding: "8px 10px" }}>
                    <b>Products</b>
                    {container && <div style={{ color: "#555", margin: "2px 0 6px" }}>{container.container.name || container.container.id || "container"}: {container.steps.length} boxes</div>}
                    <table style={{ borderCollapse: "collapse", width: "100%" }}>
                        <tbody>
                            {instructions && instructions.products.filter(product => inContainer.has(product)).map(product => (
                                <tr key={product.index} title="Go to the page where it is placed" onClick={() => showProduct(product)}
                                    style={{ background: onPage.has(product) ? "#fff3c4" : undefined, cursor: "pointer" }}>
                                    <td style={{ padding: "3px 4px", whiteSpace: "nowrap", verticalAlign: "top" }}><span style={swatch(getProductColor(product))} /><b>{product.code}</b></td>
                                    <td style={{ padding: "3px 4px" }}>
                                        {isPicture(product.image) && <img src={product.image} alt="" loading="lazy" referrerPolicy="no-referrer" style={{ ...picture("44px"), float: "right", marginLeft: "4px" }} />}
                                        {product.name || product.id || ""}
                                        {product.vendor && <div style={{ color: "#555" }}>{product.vendor}</div>}
                                        <div style={{ color: "#555" }}>{product.size.join(" × ")}</div>
                                    </td>
                                    <td style={{ padding: "3px 4px", textAlign: "right", whiteSpace: "nowrap", verticalAlign: "top" }}>{inContainer.get(product)} ×</td>
                                </tr>
                            ))}
                        </tbody>
                    </table>
                </div>
                <div style={{ flex: 1, display: "flex", flexDirection: "column", minWidth: 0 }}>
                <div ref={main} style={{ flex: 1, position: "relative", minWidth: 0, minHeight: 0 }}>
                    <canvas ref={canvas} style={{ position: "absolute", inset: 0, width: "100%", height: "100%" }} />
                    <div style={{ position: "absolute", inset: 0, display: "grid", gridTemplateColumns: `repeat(${grid.columns}, 1fr)`, gridTemplateRows: `repeat(${grid.rows}, 1fr)`, pointerEvents: "none" }}>
                        {pageBlocks.map((block, i) => (
                            <div key={i} ref={element => { views.current[i] = element; }} style={{ position: "relative", border: "1px solid #ddd", minWidth: 0, minHeight: 0, overflow: "hidden" }}>
                                {/* the text is as wide as its lines only: the figure is drawn in the rest of the picture, beside it */}
                                <div ref={element => { texts.current[i] = element; }} style={{ position: "absolute", left: 0, top: 0, width: "fit-content", maxWidth: "42%", padding: "5px 8px", background: "rgba(255, 255, 255, 0.85)" }}>
                                    <b>{getTitle(block)}</b>
                                    {block.counts.map(count => (
                                        <span key={count.product.index} style={{ marginLeft: "12px", whiteSpace: "nowrap" }} title={getProductLabel(count.product)}>
                                            <span style={swatch(getProductColor(count.product))} />{count.count} × {count.product.code}
                                            {isPicture(count.product.image) && <img src={count.product.image} alt="" referrerPolicy="no-referrer" style={{ ...picture("30px"), marginLeft: "4px" }} />}
                                        </span>
                                    ))}
                                    {block.notes.map((note, n) => <div key={n} style={{ color: "#333", marginTop: "2px" }}>{note}</div>)}
                                </div>
                            </div>
                        ))}
                    </div>
                    {packagings.length > 0 && pageBlocks.length === 0 && <div style={{ position: "absolute", inset: 0, padding: "20px" }}>No boxes to place.</div>}
                </div>
                {positions > 0 && (
                    <div style={{ display: "flex", alignItems: "center", justifyContent: "center", gap: "14px", padding: "8px 12px", borderTop: "1px solid #ccc", background: "#fafafa" }}>
                        {focusStep && <button style={{ ...button, marginRight: "auto" }} title="Back to the pages (Esc, or double click the box)" onClick={() => setFocus(null)}>◀ back to the pages</button>}
                        <button style={position <= 0 ? navigationOff : navigation} title="A, the left arrow or page up" onClick={() => go(position - 1)} disabled={position <= 0}>◀ Previous {focusStep ? "step" : "page"}</button>
                        {!focusStep && pageCount <= MAX_CHIPS
                            ? <span style={{ display: "flex", gap: "5px", flexWrap: "wrap", justifyContent: "center" }}>
                                {pages.map((blocks, index) => (
                                    <button key={index} style={index === pageIndex ? chipCurrent : chip} title={"Page " + (index + 1) + ": " + getPageTitle(blocks)} aria-current={index === pageIndex ? "page" : undefined} onClick={() => go(index)}>{index + 1}</button>
                                ))}
                            </span>
                            : <b style={{ minWidth: "130px", textAlign: "center", fontSize: "16px" }}>{focusStep ? "Step" : "Page"} {position + 1} of {positions}</b>}
                        <button style={position >= positions - 1 ? navigationOff : navigationNext} title="D, the right arrow, page down or space" onClick={() => go(position + 1)} disabled={position >= positions - 1}>Next {focusStep ? "step" : "page"} ▶</button>
                        {!focusStep && pageCount <= MAX_CHIPS && <span style={{ color: "#555" }}>Page {pageIndex + 1} of {pageCount}</span>}
                        {focusStep && <span style={{ marginLeft: "auto", width: "150px" }} />}
                    </div>
                )}
                </div>
            </div>
        </div>
    );
}

export default InstructionsView;
