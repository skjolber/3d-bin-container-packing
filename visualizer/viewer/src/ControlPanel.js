import React, { useRef, useState } from 'react';

const REPOSITORY = 'https://github.com/skjolber/3d-bin-container-packing';

const KEYS = [
    ['A / D', 'next / previous packing step'],
    ['P', 'show / hide the free points after the step'],
    ['W / S', 'next / previous free point'],
    ['C', 'next colour mode'],
    ['R', 'next result (or click a row in the table)'],
    ['Space', 'fit the camera to the containers'],
    ['1 / 2', 'rotate'],
    ['Left drag', 'rotate the view'],
    ['Right drag', 'move the view'],
    ['Wheel', 'zoom'],
    ['Hover', 'a box: its load and the boxes which support it'],
    ['Click', 'a box: its details'],
];

const panel = {
    position: 'absolute',
    zIndex: 2,
    bottom: '8px',
    left: '50%',
    transform: 'translateX(-50%)',
    width: 'max-content',
    maxWidth: 'min(760px, calc(100vw - 16px))',
    boxSizing: 'border-box',
    padding: '8px',
    background: 'rgba(0, 0, 0, 0.75)',
    color: '#fff',
    fontFamily: 'monospace',
    fontSize: '12px',
    textAlign: 'left',
};

const row = { display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: '6px' };

const button = {
    font: 'inherit',
    color: '#fff',
    background: '#37474f',
    border: '1px solid #546e7a',
    borderRadius: '3px',
    padding: '3px 8px',
    cursor: 'pointer',
};

const pressed = { ...button, background: '#1e88e5', borderColor: '#42a5f5' };

// keep the keyboard focus on the page, so that the keys still work (and space does not press the button again)
const keepFocus = event => event.preventDefault();

function Button({ title, active, onClick, children }) {
    return (
        <button type="button" title={title} style={active ? pressed : button} onMouseDown={keepFocus} onClick={onClick}>
            {children}
        </button>
    );
}

/**
 * Panel at the bottom: the scenario of the online demo (or the file being followed), opening a file, and buttons for the
 * keyboard controls.
 *
 * Props:
 *   demo – whether this is the online demo, with scenarios
 *   scenarios, scenarioIndex, onSelectScenario – the demo's scenarios, the shown one (-1 for none) and a callback to show another
 *   showInfo, onToggleInfo – whether the bubble which explains the scenario is shown, and a callback to show or hide it
 *   fileName, onOpenFile – the name of a file the user opened (or null), and a callback with a File to open
 *   message, formatWarning – an error, and a warning about the shown file's format version (or undefined)
 *   step, maxStep, points, playing, resultCount – the packing step, whether the free points are shown, whether the steps play, and the number of results
 *   actions – callbacks: togglePlay, previousStep, nextStep, allSteps, togglePoints, nextColorMode, nextResult, fitCamera
 */
function ControlPanel({ demo, scenarios, scenarioIndex, onSelectScenario, showInfo, onToggleInfo, fileName, onOpenFile, message, formatWarning, step, maxStep, points, playing, resultCount, actions }) {
    const [showKeys, setShowKeys] = useState(false);
    const fileInput = useRef(null);

    const scenario = scenarioIndex >= 0 ? scenarios[scenarioIndex] : null;

    const openFile = event => {
        const file = event.target.files && event.target.files[0];
        event.target.value = ''; // so that the same file can be opened again
        if (file) onOpenFile(file);
    };

    return (
        <div style={panel}>
            <div style={row}>
                {demo && scenarios.length > 0 && (
                    <>
                        <Button title="Previous scenario" onClick={() => onSelectScenario((Math.max(scenarioIndex, 0) + scenarios.length - 1) % scenarios.length)}>◀</Button>
                        <select
                            aria-label="Scenario"
                            value={scenarioIndex}
                            onChange={event => {
                                // give the keys back to the page, so that the keys of the hints work at once
                                event.target.blur();
                                onSelectScenario(Number(event.target.value));
                            }}
                            style={{ ...button, maxWidth: '260px' }}
                        >
                            {scenarioIndex < 0 && <option value={-1}>{fileName || 'Choose a scenario'}</option>}
                            {scenarios.map((s, i) => <option key={s.id} value={i}>{(i + 1) + '. ' + s.title}</option>)}
                        </select>
                        <Button title="Next scenario" onClick={() => onSelectScenario((scenarioIndex + 1) % scenarios.length)}>▶</Button>
                    </>
                )}
                {!demo && <span style={{ color: '#aaa' }}>{fileName ? 'File ' + fileName + ' (reload the page to follow containers.json again)' : 'Following assets/containers.json'}</span>}
                <Button title="Open a containers.json written by DefaultPackagingResultVisualizerFactory (or drop it on the page)" onClick={() => fileInput.current.click()}>Open file…</Button>
                <input ref={fileInput} type="file" accept=".json,application/json" style={{ display: 'none' }} onChange={openFile} />
                {scenario && <Button title="What the example shows" active={showInfo} onClick={onToggleInfo}>info</Button>}
                {demo && <a href={REPOSITORY} target="_blank" rel="noopener noreferrer" style={{ color: '#90caf9' }}>About</a>}
            </div>
            {demo && fileName && <div style={{ marginTop: '6px' }}>Your file: {fileName}</div>}
            {formatWarning && <div style={{ marginTop: '6px', color: '#ffb74d' }}>{formatWarning}</div>}
            {message && <div style={{ marginTop: '6px', color: '#ef5350' }}>{message}</div>}
            <div style={{ ...row, marginTop: '6px' }}>
                <Button title="Load the boxes one by one" active={playing} onClick={actions.togglePlay}>{playing ? '❚❚ pause' : '▶ play'}</Button>
                <Button title="Previous packing step (D)" onClick={actions.previousStep}>◀ step</Button>
                <span style={{ minWidth: '84px', textAlign: 'center' }}>{step >= maxStep ? 'all steps' : 'step ' + step + ' / ' + maxStep}</span>
                <Button title="Next packing step (A)" onClick={actions.nextStep}>step ▶</Button>
                <Button title="Show all boxes" onClick={actions.allSteps}>all</Button>
                <Button title="Free points after the step (P)" active={points} onClick={actions.togglePoints}>points</Button>
                <Button title="Next colour mode (C)" onClick={actions.nextColorMode}>colours</Button>
                {resultCount > 1 && <Button title="Next result (R)" onClick={actions.nextResult}>result ▶</Button>}
                <Button title="Fit the camera to the containers (space)" onClick={actions.fitCamera}>fit</Button>
                <Button title="Keyboard and mouse" active={showKeys} onClick={() => setShowKeys(!showKeys)}>keys</Button>
            </div>
            {showKeys && (
                <table style={{ marginTop: '6px', borderCollapse: 'collapse' }}>
                    <tbody>
                        {KEYS.map(([key, action]) => (
                            <tr key={key}>
                                <td style={{ padding: '1px 8px 1px 0', color: '#90caf9', whiteSpace: 'nowrap' }}>{key}</td>
                                <td style={{ padding: '1px 0' }}>{action}</td>
                            </tr>
                        ))}
                    </tbody>
                </table>
            )}
        </div>
    );
}

export default ControlPanel;
