// Reading the file with the results. Kept free of three.js imports, so that it can be unit tested.

import { FORMAT_VERSION } from "./model";

/** Fetch an address as JSON. */
export async function http(request : RequestInfo) : Promise<any> {
    const response = await fetch(request);
    if(!response.ok) {
        throw new Error(`HTTP error: ${response.status}`);
    }
    const contentType = response.headers.get("content-type");
    if(!contentType || !contentType.includes("application/json")) {
        throw new Error(`Expected JSON but received: ${contentType}`);
    }
    return await response.json();
}

/**
 * Check that JSON is results written by DefaultPackagingResultVisualizerFactory.
 *
 * @return why it is not, or undefined if it is
 */
export function getFileError(json : any) : string | undefined {
    if(json == null || typeof json !== "object" || !Array.isArray(json.results)) {
        return "this is not a file written by DefaultPackagingResultVisualizerFactory (no results)";
    }
    return undefined;
}

/**
 * How the packing went, when it did not give a whole result: it ran out of time, or it did not succeed.
 *
 * @return what to tell, or undefined for a result which succeeded (or a file which does not tell)
 */
export function getOutcomeWarning(packaging : { success? : boolean, timeout? : boolean }) : string | undefined {
    if(packaging.timeout) {
        return "The packing ran out of time: this is not a whole result.";
    }
    if(packaging.success === false) {
        return "The packing did not succeed: the boxes did not all get a place.";
    }
    return undefined;
}

/**
 * A warning when the file's format version differs from the one this was written for, as the file may then not show
 * correctly.
 *
 * @return the warning, or undefined if the versions are the same
 */
export function getFormatWarning(json : any) : string | undefined {
    const version = json.formatVersion;
    if(version === FORMAT_VERSION) {
        return undefined;
    }
    if(version == null || version < FORMAT_VERSION) {
        return "Written by an older version of the library: it may not show correctly.";
    }
    return "Written by a newer version of the library: it may not show correctly.";
}
