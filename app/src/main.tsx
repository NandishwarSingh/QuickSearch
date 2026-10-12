import "@fontsource-variable/hanken-grotesk";
import "@fontsource-variable/jetbrains-mono";
import "./hosanna/styles/index.css";
import "./hosanna/styles/themes.css";
import "./app.css";
import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import App from "./App";
import { ToastProvider } from "./hosanna";
import { inDesktopApp } from "./lib/engine";

document.documentElement.dataset.shell = inDesktopApp ? "desktop" : "web";
document.documentElement.dataset.platform = /Mac/.test(navigator.userAgent) ? "mac" : "other";

createRoot(document.getElementById("root")!).render(
  <StrictMode>
    <ToastProvider>
      <App />
    </ToastProvider>
  </StrictMode>,
);
