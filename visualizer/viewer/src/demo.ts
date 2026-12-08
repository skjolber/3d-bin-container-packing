// The online demo, and the files the viewer is given: the scenarios written by DemoScenariosExport (visualizer/packaging),
// and checks of a file before it is shown. Kept free of three.js and React imports, so that it can be unit tested.

import { FORMAT_VERSION } from "./model";

/**
 * Whether this is a build of the online demo (REACT_APP_DEMO=true), which shows the scenarios in scenarios/index.json,
 * instead of following assets/containers.json.
 */
export const DEMO = process.env.REACT_APP_DEMO === "true";

/** A scenario of the online demo. */
export interface Scenario {
    /** Identifier, for links: ?scenario=id */
    id : string;
    title : string;
    /** What it shows, and what the feature does. */
    text : string;
    /** What to look at, or try. */
    hints : Array<string>;
    /** The colour mode to start in (see colorModes.ts), or undefined for the default. */
    colorMode? : string;
    /** The scenario's JSON file, relative to scenarios/index.json. */
    file : string;
}

/**
 * Parse scenarios/index.json, as written by DemoScenariosExport.
 */
export function parseScenarios(json : any) : Array<Scenario> {
    var scenarios = new Array<Scenario>();
    for (const scenario of json.scenarios ?? []) {
        scenarios.push({ id: scenario.id, title: scenario.title, text: scenario.text ?? "", hints: scenario.hints ?? [], colorMode: scenario.colorMode ?? undefined, file: scenario.file });
    }
    return scenarios;
}

/**
 * The index of the scenario with an id, or 0 (the first scenario) if there is none.
 */
export function findScenario(scenarios : Array<Scenario>, id : string | null) : number {
    var index = scenarios.findIndex(scenario => scenario.id === id);
    return index >= 0 ? index : 0;
}

/**
 * Check that JSON is results written by DefaultPackagingResultVisualizerFactory.
 *
 * @return why it is not, or undefined if it is
 */
export function getFileError(json : any) : string | undefined {
    if (json == null || typeof json !== "object" || !Array.isArray(json.results)) {
        return "this is not a file written by DefaultPackagingResultVisualizerFactory (no results)";
    }
    return undefined;
}

/**
 * A warning when the file's format version differs from the viewer's, as the file may then not show correctly.
 *
 * @return the warning, or undefined if the versions are the same
 */
export function getFormatWarning(json : any) : string | undefined {
    var version = json.formatVersion;
    if (version === FORMAT_VERSION) {
        return undefined;
    }
    if (version == null || version < FORMAT_VERSION) {
        return "Written by an older version of the library: it may not show correctly. The viewer of the same version shows it as intended.";
    }
    return "Written by a newer version of the library: it may not show correctly. The viewer of the same version shows it as intended.";
}
