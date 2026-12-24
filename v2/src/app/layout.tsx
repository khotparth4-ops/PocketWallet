import type { Metadata, Viewport } from "next";
import { cookies } from "next/headers";
import "@fontsource-variable/eczar/wght.css";
import "@fontsource/hind/400.css";
import "@fontsource/hind/500.css";
import "@fontsource/hind/600.css";
import "@fontsource-variable/jetbrains-mono/wght.css";
import "./globals.css";
import { Toaster } from "@/components/toaster";

export const metadata: Metadata = {
  metadataBase: new URL("https://pocketwallet-vault.vercel.app"),
  title: { default: "PocketWallet: pocket money that knows when to stop", template: "%s | PocketWallet" },
  description: "Parents add money and set monthly limits. Students pay from their own card, and a payment over the limit does not go through. A practice app: no real money moves.",
};
// "resizes-content" keeps a sheet's buttons above the phone's keyboard.
export const viewport: Viewport = { themeColor: "#090a0d", interactiveWidget: "resizes-content" };

export default async function RootLayout({ children }: { children: React.ReactNode }) {
  const theme = (await cookies()).get("theme")?.value ?? "dark";
  return (
    <html lang="en-IN" data-theme={theme}>
      <body>
        <a className="skip" href="#main">Skip to content</a>
        <Toaster>{children}</Toaster>
      </body>
    </html>
  );
}
