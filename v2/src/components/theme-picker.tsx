"use client";

import { useState } from "react";
import { setTheme } from "@/app/actions";

const THEMES = [["system", "Same as device"], ["light", "Light"], ["dark", "Dark"]] as const;

export function ThemePicker({ current }: { current: string }) {
  const [theme, set] = useState(current);
  return (
    <fieldset className="tabs">
      <legend>Appearance</legend>
      {THEMES.map(([value, label]) => (
        <label key={value}><input type="radio" name="theme" checked={theme === value} onChange={() => {
          set(value);
          if (value === "system") delete document.documentElement.dataset.theme;
          else document.documentElement.dataset.theme = value;
          void setTheme(value);
        }} /><span>{label}</span></label>
      ))}
    </fieldset>
  );
}
