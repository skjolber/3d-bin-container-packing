import React from 'react';

const bubble = {
    position: 'absolute',
    zIndex: 3,
    top: '12px',
    // centred, but where there is room between the result summary (top left) and the hover popup (top right)
    left: 'clamp(50%, 800px, calc(100vw - 512px))',
    transform: 'translateX(-50%)',
    width: 'min(480px, calc(100vw - 24px))',
    boxSizing: 'border-box',
    padding: '12px 14px',
    borderRadius: '12px',
    background: '#fffdf5',
    color: '#263238',
    boxShadow: '0 4px 16px rgba(0, 0, 0, 0.45)',
    fontFamily: 'sans-serif',
    fontSize: '14px',
    lineHeight: 1.45,
    textAlign: 'left',
};

// the bubble's tail, pointing down at the scene
const tail = {
    position: 'absolute',
    left: 'calc(50% - 9px)',
    bottom: '-9px',
    width: '18px',
    height: '18px',
    background: '#fffdf5',
    transform: 'rotate(45deg)',
    boxShadow: '4px 4px 6px rgba(0, 0, 0, 0.2)',
};

const link = {
    font: 'inherit',
    fontSize: '13px',
    color: '#1565c0',
    background: 'none',
    border: 'none',
    padding: 0,
    cursor: 'pointer',
};

// keep the keyboard focus on the page, so that the keys still work
const keepFocus = event => event.preventDefault();

/**
 * Bubble at the top which explains a scenario of the online demo: what it shows, and what to try.
 *
 * Props:
 *   scenario – the scenario (see demo.ts)
 *   index, count – its number (from 0) and the number of scenarios
 *   onClose, onSelect – callbacks to close the bubble, and to show another scenario by index
 */
function ScenarioBubble({ scenario, index, count, onClose, onSelect }) {
    return (
        <div style={bubble} role="note" aria-label={scenario.title}>
            <div style={tail} />
            <div style={{ position: 'relative', display: 'flex', alignItems: 'baseline', gap: '8px' }}>
                <span style={{ color: '#78909c', fontSize: '12px', whiteSpace: 'nowrap' }}>Example {index + 1} of {count}</span>
                <span style={{ fontWeight: 'bold', fontSize: '16px', color: '#1565c0' }}>{scenario.title}</span>
                <button type="button" title="Close (info shows it again)" aria-label="Close" onMouseDown={keepFocus} onClick={onClose}
                    style={{ ...link, marginLeft: 'auto', fontSize: '18px', lineHeight: 1, color: '#78909c' }}>×</button>
            </div>
            <p style={{ position: 'relative', margin: '6px 0' }}>{scenario.text}</p>
            {scenario.hints.length > 0 && (
                <ul style={{ position: 'relative', margin: '6px 0', paddingLeft: '20px' }}>
                    {scenario.hints.map((hint, i) => <li key={i}>{hint}</li>)}
                </ul>
            )}
            <div style={{ position: 'relative', display: 'flex', justifyContent: 'space-between', marginTop: '8px' }}>
                {index > 0 ? <button type="button" style={link} onMouseDown={keepFocus} onClick={() => onSelect(index - 1)}>◀ previous example</button> : <span />}
                {index + 1 < count && <button type="button" style={link} onMouseDown={keepFocus} onClick={() => onSelect(index + 1)}>next example ▶</button>}
            </div>
        </div>
    );
}

export default ScenarioBubble;
