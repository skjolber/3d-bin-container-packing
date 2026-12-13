import React from "react";
import { createRoot } from 'react-dom/client';
import ThreeScene from "./ThreeScene";
import InstructionsView from "./InstructionsView";
import "./styles.css";

// ?view=instructions: the packing instructions, instead of the viewer
const instructions = new URLSearchParams(window.location.search).get("view") === "instructions";

function App() {
  return (
    <div className="App">
      {instructions ? <InstructionsView /> : <ThreeScene />}
    </div>
  );
}

const container = document.getElementById("root");
const root = createRoot(container);
root.render(<App tab="home" />);
