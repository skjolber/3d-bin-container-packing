import React from "react";
import { createRoot } from "react-dom/client";
import InstructionsView from "./InstructionsView";
import "./styles.css";

const root = createRoot(document.getElementById("root"));
root.render(<InstructionsView />);
