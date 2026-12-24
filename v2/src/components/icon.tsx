const PATHS = {
  wallet: "M6 5h12a3 3 0 0 1 3 3v8a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3V8a3 3 0 0 1 3-3M16 12h5",
  pay: "M7 17 17 7M9 7h8v8",
  ask: "M17 7 7 17M15 17H7V9",
  add: "M12 5v14M5 12h14",
  family: "M9 11a3 3 0 1 0 0-6 3 3 0 0 0 0 6M3 19a6 6 0 0 1 12 0M17 11.500a2.500 2.500 0 1 0 0-5M17.500 14.600A5 5 0 0 1 21 19",
  jars: "M9 8h6a3 3 0 0 1 3 3v6a3 3 0 0 1-3 3H9a3 3 0 0 1-3-3v-6a3 3 0 0 1 3-3M9 4h6v4H9zM6 14h12",
  requests: "M21 15a2 2 0 0 1-2 2H8l-5 4V6a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2zM8 9h8M8 13h5",
  activity: "M4 6h16M4 12h16M4 18h10",
  reports: "M5 20v-9M12 20V4M19 20v-6",
  alerts: "M6 16v-5a6 6 0 0 1 12 0v5l2 2H4zM10 21h4",
  settings: "M4 7h9M17 7h3M4 17h3M11 17h9M15 4.500v5M9 14.500v5",
  receipt: "M6 3h12v18l-3-2-3 2-3-2-3 2zM9.500 8h5M9.500 12h5",
  lock: "M8 11h8a3 3 0 0 1 3 3v3a3 3 0 0 1-3 3H8a3 3 0 0 1-3-3v-3a3 3 0 0 1 3-3M8 11V8a4 4 0 0 1 8 0v3",
  shield: "M12 3l8 3.500v5.500c0 4.800-3.400 8.400-8 10-4.600-1.600-8-5.200-8-10V6.500zM8.500 12l2.500 2.500 4.500-5",
  calendar: "M6 5h12a3 3 0 0 1 3 3v8a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3V8a3 3 0 0 1 3-3M3 10h18",
  travel: "M6.500 6h11A2.500 2.500 0 0 1 20 8.500v6a2.500 2.500 0 0 1-2.500 2.500h-11A2.500 2.500 0 0 1 4 14.500v-6A2.500 2.500 0 0 1 6.500 6M8 17v2M16 17v2M4 12h16",
  food: "M6 4v7a3 3 0 0 0 6 0V4M9 4v16M18 4v16M18 4c-2 2-2 5-2 8h2",
  misc: "M5 4h5v6H4V5zM14 4h6v6h-6zM4 14h6v6H4zM14 14h6v6h-6z",
} as const;
export type IconName = keyof typeof PATHS;

export const Icon = ({ name }: { name: IconName }) => <svg className="icon" viewBox="0 0 24 24" aria-hidden="true"><path d={PATHS[name]} pathLength={1} /></svg>;
export const Badge = ({ name, tone = name }: { name: IconName; tone?: string }) => <span className={`badge ${tone}`}><Icon name={name} /></span>;
