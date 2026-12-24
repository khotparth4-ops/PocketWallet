"use client";

import { useState } from "react";
import { setTheme } from "@/app/actions";

const THEMES = [["dark", "Dark"], ["light", "Light"], ["system", "Same as device"]] as const;
function apply(theme: string) {
  document.documentElement.dataset.theme = theme;
  void setTheme(theme);
}

export function ThemePicker({ current }: { current: string }) {
  const [theme, set] = useState(current);
  return (
    <fieldset className="tabs">
      <legend>Appearance</legend>
      {THEMES.map(([value, label]) => (
        <label key={value}><input type="radio" name="theme" checked={theme === value} onChange={() => { set(value); apply(value); }} /><span>{label}</span></label>
      ))}
    </fieldset>
  );
}

export function ThemeToggle({ current }: { current: string }) {
  const [theme, set] = useState(current);
  const next = theme === "light" ? "dark" : "light";
  return <button type="button" className="link plain" onClick={() => { set(next); apply(next); }}>{next === "light" ? "Light" : "Dark"}<span className="sr"> theme</span></button>;
}
