// One-click start: installs what's missing, builds once, starts the app and opens the browser when it's ready.
import { spawn, spawnSync } from "node:child_process";
import { existsSync, readdirSync, statSync } from "node:fs";
import path from "node:path";

const port = process.env.PORT ?? "3000";
const url = `http://localhost:${port}`;
const [major] = process.versions.node.split(".").map(Number);
const stop = (message) => { console.error(`\n${message}`); process.exit(1); };
if (major < 22 && major !== 20) stop(`PocketWallet needs Node.js 20 or 22 and newer. You have ${process.versions.node}. Get it from https://nodejs.org`);

const answers = async () => {
  try {
    const response = await fetch(`${url}/api/health`, { signal: AbortSignal.timeout(3000) });
    return (await response.json()).ok === true;
  } catch { return false; }
};
const openBrowser = () => {
  if (process.env.NO_BROWSER) return;
  const [command, args] = process.platform === "win32" ? ["cmd", ["/c", "start", "", url]] : [process.platform === "darwin" ? "open" : "xdg-open", [url]];
  spawn(command, args, { stdio: "ignore", detached: true }).on("error", () => {}).unref();
};
const run = (title, command) => {
  console.log(`\n${title}`);
  // One fixed command string and a shell, because npm is a .cmd file on Windows.
  if (spawnSync(command, { stdio: "inherit", shell: true }).status !== 0) stop(`That step failed: ${command}\nThe reason is in the messages above.`);
};
const newest = (target) => statSync(target).isDirectory()
  ? Math.max(0, ...readdirSync(target).map((name) => newest(path.join(target, name)))) : statSync(target).mtimeMs;

if (await answers()) {
  console.log(`PocketWallet is already running at ${url}`);
  openBrowser();
  process.exit(0);
}
if (!existsSync("node_modules/next")) run("Installing. This happens once and takes a few minutes.", "npm ci");
const built = ".next/BUILD_ID";
if (!existsSync(built) || statSync(built).mtimeMs < Math.max(...["src", "package.json", "next.config.ts"].map(newest))) run("Building. This takes about a minute.", "npm run build");

console.log("\nStarting PocketWallet. Keep this window open while you use it, and press Ctrl+C to stop.");
const server = spawn(process.execPath, ["node_modules/next/dist/bin/next", "start", "-p", port], { stdio: "inherit" });
server.on("exit", (code) => process.exit(code ?? 0));
for (const signal of ["SIGINT", "SIGTERM"]) process.on(signal, () => server.kill(signal));
for (let i = 0; i < 60; i++) {
  if (await answers()) { console.log(`\nReady: ${url}`); openBrowser(); break; }
  await new Promise((resolve) => setTimeout(resolve, 1000));
}
